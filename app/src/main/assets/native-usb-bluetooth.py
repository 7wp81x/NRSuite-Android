"""Owned passive USB BLE discovery through Linux HCI or Nordic Sniffer UART."""
import base64
import ctypes
import errno
import fcntl
import hashlib
import json
import os
from pathlib import Path
import re
import select
import socket
import stat
import struct
import sys
import termios
import time
import uuid


class Stopped(Exception):
    pass


def clean(value, maximum=80):
    return "".join(c for c in value if c.isprintable()).strip()[:maximum]


def hci_controllers(sysfs=Path("/sys/class/bluetooth"), devices=Path("/sys/devices")):
    """Ignore UART/virtual/Android controllers; require an actual USB ancestor."""
    rows = []
    if not sysfs.is_dir():
        return rows
    devices = devices.resolve()
    for entry in sorted(sysfs.iterdir()):
        if not re.fullmatch(r"hci[0-9]{1,5}", entry.name):
            continue
        if int(entry.name[3:]) > 65534:
            continue
        try:
            node = entry.resolve(strict=True)
            if devices not in node.parents:
                continue
            for ancestor in node.parents:
                if ancestor == devices:
                    break
                if not (ancestor / "idVendor").is_file() or not (ancestor / "idProduct").is_file():
                    continue
                vendor = (ancestor / "idVendor").read_text().strip().lower()
                product_id = (ancestor / "idProduct").read_text().strip().lower()
                if not re.fullmatch(r"[0-9a-f]{4}", vendor) or not re.fullmatch(r"[0-9a-f]{4}", product_id):
                    break
                bus = int((ancestor / "busnum").read_text())
                address = int((ancestor / "devnum").read_text())
                if not 1 <= bus <= 65535 or not 1 <= address <= 127:
                    break
                def descriptor(name):
                    try:
                        return clean((ancestor / name).read_text(errors="replace"))
                    except OSError:
                        return ""
                maker, product = descriptor("manufacturer"), descriptor("product")
                title = product or maker or "USB Bluetooth adapter"
                if maker and product and not product.lower().startswith(maker.lower()):
                    title = maker + " " + product
                identity = [entry.name, str(node), node.stat().st_ino, str(ancestor),
                            ancestor.stat().st_ino, vendor, product_id, bus, address]
                token = hashlib.sha256(json.dumps(identity, separators=(",", ":")).encode()).hexdigest()
                rows.append({"backend": "hci", "interface": entry.name, "index": int(entry.name[3:]), "token": token,
                             "vendor": vendor, "product": product_id,
                             "description": clean(f"{title} · {vendor}:{product_id} · {entry.name}", 190)})
                break
        except (OSError, ValueError):
            continue
    return rows


def nordic_controllers(sysfs=Path("/sys/class/tty"), devices=Path("/sys/devices")):
    rows = []
    if not sysfs.is_dir():
        return rows
    devices = devices.resolve()
    for entry in sorted(sysfs.glob("ttyACM*")):
        if not re.fullmatch(r"ttyACM[0-9]{1,5}", entry.name):
            continue
        try:
            node = entry.resolve(strict=True)
            if devices not in node.parents:
                continue
            for ancestor in node.parents:
                if ancestor == devices:
                    break
                if not (ancestor / "idVendor").is_file():
                    continue
                vendor = (ancestor / "idVendor").read_text().strip().lower()
                product = (ancestor / "idProduct").read_text().strip().lower()
                # This identifies the observed Nordic Sniffer firmware, not every nRF52 board.
                if (vendor, product) != ("1915", "522a"):
                    break
                description = clean((ancestor / "product").read_text(errors="replace"))
                if "sniffer" not in description.lower():
                    break
                bus = int((ancestor / "busnum").read_text())
                address = int((ancestor / "devnum").read_text())
                identity = [entry.name, str(node), node.stat().st_ino, str(ancestor),
                            ancestor.stat().st_ino, vendor, product, bus, address]
                token = hashlib.sha256(json.dumps(identity, separators=(",", ":")).encode()).hexdigest()
                rows.append({"backend": "nordic_sniffer", "interface": entry.name, "token": token,
                             "vendor": vendor, "product": product,
                             "description": f"{description} · {vendor}:{product} · {entry.name}"})
                break
        except (OSError, ValueError):
            continue
    return rows


def controllers():
    return hci_controllers() + nordic_controllers()


def select_controller(rows):
    if not rows:
        raise RuntimeError("No supported USB Bluetooth adapter found. Connect a kernel HCI adapter or Nordic Sniffer 1915:522a.")
    if len(rows) != 1:
        raise RuntimeError("Multiple USB Bluetooth controllers found. Leave only the intended adapter connected.")
    return rows[0]


def verify_controller(selected, discover=None):
    discover = discover or controllers
    actual = next((row for row in discover() if row["interface"] == selected["interface"] and row["backend"] == selected["backend"]), None)
    if actual is None or actual["token"] != selected["token"]:
        raise RuntimeError("The selected USB Bluetooth adapter was removed or replaced. Reconnect phone mode.")


def owner_alive(pid, start, proc=Path("/proc")):
    try:
        fields = (proc / str(pid) / "stat").read_text().rsplit(") ", 1)[1].split()
        return fields[0] != "Z" and fields[19] == start
    except (OSError, IndexError):
        return False


def advertising_data(data):
    result = {"name": "", "services": [], "manufacturer_data": "", "raw_payload": data.hex()}
    offset = 0
    while offset < len(data):
        length = data[offset]
        if length == 0:
            break
        if length < 1 or offset + 1 + length > len(data):
            break
        kind = data[offset + 1]
        value = data[offset + 2:offset + 1 + length]
        if kind in (8, 9) and (kind == 9 or not result["name"]):
            result["name"] = clean(value.decode("utf-8", errors="replace"), 128)
        elif kind == 255:
            result["manufacturer_data"] = value.hex()
        elif kind == 10 and len(value) == 1:
            result["tx_power"] = struct.unpack("b", value)[0]
        elif kind == 25 and len(value) == 2:
            result["appearance"] = struct.unpack("<H", value)[0]
        elif kind in (2, 3, 4, 5, 6, 7):
            width = 2 if kind in (2, 3) else 4 if kind in (4, 5) else 16
            if len(value) % width == 0:
                for index in range(0, len(value), width):
                    chunk = value[index:index + width]
                    item = str(uuid.UUID(bytes=chunk[::-1])) if width == 16 else f"{int.from_bytes(chunk, 'little'):08x}-0000-1000-8000-00805f9b34fb"
                    if item not in result["services"] and len(result["services"]) < 16:
                        result["services"].append(item)
        offset += length + 1
    return result


def parse_advertising(packet):
    if len(packet) < 5 or packet[:2] != b"\x04\x3e" or len(packet) != 3 + packet[2] or packet[3] != 2:
        return []
    offset = 5
    rows = []
    for _ in range(packet[4]):
        if offset + 10 > len(packet):
            return []
        kind, address_type = packet[offset:offset + 2]
        length = packet[offset + 8]
        if kind > 4 or address_type > 3 or length > 31 or offset + 10 + length > len(packet):
            return []
        address = ":".join(f"{byte:02X}" for byte in packet[offset + 2:offset + 8][::-1])
        data = packet[offset + 9:offset + 9 + length]
        rssi = struct.unpack("b", packet[offset + 9 + length:offset + 10 + length])[0]
        rows.append({"type": "ble_device", "address": address, "address_type": address_type,
                     "connectable": kind in (0, 1), "rssi": -127 if rssi == 127 else rssi,
                     **advertising_data(data)})
        offset += 10 + length
    return rows if offset == len(packet) else []


def acquire_lock(hci, directory=Path("/tmp")):
    if not re.fullmatch(r"(?:hci|ttyACM)[0-9]{1,5}", hci):
        raise ValueError("Invalid USB Bluetooth controller name")
    fd = os.open(directory / f"nrsuite-usb-bluetooth-{hci}.lock",
                 os.O_RDWR | os.O_CREAT | os.O_NOFOLLOW | os.O_CLOEXEC, 0o600)
    try:
        info = os.fstat(fd)
        if not stat.S_ISREG(info.st_mode) or info.st_uid != os.geteuid() or info.st_nlink != 1:
            raise RuntimeError("USB Bluetooth ownership file is not trusted")
        fcntl.flock(fd, fcntl.LOCK_EX | fcntl.LOCK_NB)
        return fd
    except BaseException:
        os.close(fd)
        raise


def slip_encode(packet):
    data = bytearray([0xab])
    for byte in packet:
        data.extend((0xcd, byte + 1) if byte in (0xab, 0xbc, 0xcd) else (byte,))
    data.append(0xbc)
    return bytes(data)


class Slip:
    def __init__(self):
        self.data = None
        self.escape = False

    def feed(self, data):
        packets = []
        for byte in data:
            if byte == 0xab:
                self.data = bytearray()
                self.escape = False
            elif self.data is None:
                continue
            elif self.escape:
                if byte not in (0xac, 0xbd, 0xce):
                    self.data = None
                else:
                    self.data.append(byte - 1)
                self.escape = False
            elif byte == 0xcd:
                self.escape = True
            elif byte == 0xbc:
                packets.append(bytes(self.data))
                self.data = None
            else:
                self.data.append(byte)
            if self.data is not None and len(self.data) > 1024:
                self.data = None
        return packets


def nordic_packet(packet):
    if len(packet) < 6 or packet[2] not in (1, 2, 3):
        return None
    if packet[2] == 1 and packet[0] != 6:
        return None
    length = packet[1] if packet[2] == 1 else int.from_bytes(packet[:2], "little")
    return (packet[5], packet[6:]) if length == len(packet) - 6 else None


def parse_nordic_advertising(packet):
    message = nordic_packet(packet)
    if message is None or message[0] not in (2, 6):
        return []
    payload = message[1]
    if len(payload) < 26 or payload[0] != 10 or not payload[1] & 1:
        return []
    flags, channel = payload[1], payload[2]
    if flags & 4 and not flags & 8 or ((flags >> 4) & 7) != 0 or channel not in (37, 38, 39):
        return []
    radio = payload[10:]
    if radio[:4] != b"\xd6\xbe\x89\x8e" or len(radio) < 16:
        return []
    kind = radio[4] & 15
    length = radio[5] & 63
    # Nordic UART inserts one padding byte after the advertising PDU header.
    body = radio[7:]
    if kind not in (0, 1, 2, 4, 6) or length < 6 or len(body) != length + 3:
        return []
    if kind == 1 and length != 12:
        return []
    data = b"" if kind == 1 else body[6:length]
    if len(data) > 31:
        return []
    return [{"type": "ble_device", "address": ":".join(f"{byte:02X}" for byte in body[:6][::-1]),
             "address_type": (radio[4] >> 6) & 1, "connectable": kind in (0, 1),
             "rssi": -int(payload[3]), **advertising_data(data)}]


class Nordic:
    def __init__(self, interface):
        if not re.fullmatch(r"ttyACM[0-9]{1,5}", interface):
            raise ValueError("Invalid Nordic serial interface")
        self.fd = os.open("/dev/" + interface, os.O_RDWR | os.O_NOCTTY | os.O_NONBLOCK | os.O_NOFOLLOW)
        self.original = None
        self.decoder = Slip()
        self.counter = 0
        try:
            if not stat.S_ISCHR(os.fstat(self.fd).st_mode):
                raise RuntimeError("Nordic USB interface is not a character device")
            fcntl.flock(self.fd, fcntl.LOCK_EX | fcntl.LOCK_NB)
            fcntl.ioctl(self.fd, termios.TIOCEXCL)
            self.original = termios.tcgetattr(self.fd)
        except BaseException:
            os.close(self.fd)
            raise

    def speed(self, rate):
        settings = termios.tcgetattr(self.fd)
        settings[0] = settings[1] = settings[3] = 0
        settings[2] = termios.CS8 | termios.CREAD | termios.CLOCAL | termios.CRTSCTS
        settings[4] = settings[5] = getattr(termios, "B" + str(rate))
        settings[6][termios.VMIN] = 0
        settings[6][termios.VTIME] = 0
        termios.tcsetattr(self.fd, termios.TCSANOW, settings)

    def send(self, kind, data=b""):
        packet = bytes((6, len(data), 1)) + struct.pack("<H", self.counter) + bytes((kind,)) + data
        self.counter = (self.counter + 1) & 65535
        pending = slip_encode(packet)
        deadline = time.monotonic() + 1
        while pending:
            if time.monotonic() >= deadline:
                raise RuntimeError("Nordic USB control write timed out")
            if select.select([], [self.fd], [], 0.1)[1]:
                try:
                    pending = pending[os.write(self.fd, pending):]
                except BlockingIOError:
                    pass

    def read(self, timeout=0.2):
        if not select.select([self.fd], [], [], timeout)[0]:
            return []
        try:
            data = os.read(self.fd, 4096)
        except BlockingIOError:
            return []
        if not data:
            raise RuntimeError("Nordic USB serial device disconnected")
        return self.decoder.feed(data)

    def version(self, cancelled):
        for rate in (1000000, 460800):
            self.speed(rate)
            self.send(0x1b)
            deadline = time.monotonic() + 1.2
            while time.monotonic() < deadline:
                if cancelled():
                    raise Stopped()
                for packet in self.read():
                    result = nordic_packet(packet)
                    if result and result[0] == 0x1c:
                        return clean(result[1].decode("utf-8", errors="replace"), 100)
        raise RuntimeError("Nordic Sniffer firmware did not answer its version request")

    def close(self):
        try:
            self.send(0xfe)
        finally:
            if self.original is not None:
                try:
                    termios.tcsetattr(self.fd, termios.TCSANOW, self.original)
                except OSError:
                    pass
            os.close(self.fd)


def passive_nordic(selected, cancelled, emit, serial_factory=Nordic, discover=None, lock_directory=Path("/tmp")):
    discover = discover or controllers
    lock = acquire_lock(selected["interface"], lock_directory)
    serial = None
    try:
        verify_controller(selected, discover)
        if cancelled():
            raise Stopped()
        serial = serial_factory(selected["interface"])
        verify_controller(selected, discover)
        version = serial.version(cancelled)
        if cancelled():
            raise Stopped()
        serial.send(7, b"\x00")
        emit({"type": "usb_bluetooth_ready", "description": selected["description"], "firmware": version})
        last = {}
        while not cancelled():
            verify_controller(selected, discover)
            for packet in serial.read():
                for row in parse_nordic_advertising(packet):
                    key = (row["address"], row["address_type"])
                    now = time.monotonic()
                    if now - last.get(key, -1) < 1:
                        continue
                    if len(last) >= 1024 and key not in last:
                        last.clear()
                    last[key] = now
                    emit(row)
    finally:
        try:
            if serial is not None:
                serial.close()
        finally:
            os.close(lock)


class Hci:
    """Linux USER channel gives exclusive access and brings the controller down on close."""
    def __init__(self, index):
        self.socket = socket.socket(socket.AF_BLUETOOTH, socket.SOCK_RAW, socket.BTPROTO_HCI)
        class Address(ctypes.Structure):
            _fields_ = [("family", ctypes.c_ushort), ("index", ctypes.c_ushort), ("channel", ctypes.c_ushort)]
        address = Address(socket.AF_BLUETOOTH, index, 1)
        libc = ctypes.CDLL(None, use_errno=True)
        if libc.bind(self.socket.fileno(), ctypes.byref(address), ctypes.sizeof(address)) != 0:
            code = ctypes.get_errno()
            self.socket.close()
            if code in (errno.EBUSY, errno.EUSERS):
                raise RuntimeError("USB Bluetooth adapter is busy or powered by another tool. Stop that tool first; NRSuite does not take over a running controller.")
            raise OSError(code, "Cannot acquire the USB Bluetooth controller")
        self.socket.setblocking(False)

    def close(self):
        self.socket.close()

    def command(self, opcode, data=b"", cancelled=lambda: False, timeout=1.5):
        if cancelled():
            raise Stopped()
        self.socket.send(struct.pack("<BHB", 1, opcode, len(data)) + data)
        deadline = time.monotonic() + timeout
        while time.monotonic() < deadline:
            if cancelled():
                raise Stopped()
            if not select.select([self.socket], [], [], 0.1)[0]:
                continue
            packet = self.socket.recv(4096)
            if len(packet) < 3 or packet[0] != 4 or len(packet) != packet[2] + 3:
                continue
            if packet[1] == 14 and len(packet) >= 7 and struct.unpack_from("<H", packet, 4)[0] == opcode:
                if packet[6]:
                    raise RuntimeError(f"USB controller rejected BLE command 0x{opcode:04x}, status 0x{packet[6]:02x}")
                return packet[7:]
            if packet[1] == 15 and len(packet) >= 7 and struct.unpack_from("<H", packet, 5)[0] == opcode and packet[3]:
                raise RuntimeError(f"USB controller rejected BLE command 0x{opcode:04x}, status 0x{packet[3]:02x}")
        raise RuntimeError(f"USB Bluetooth command 0x{opcode:04x} timed out")


def passive_scan(selected, cancelled, emit, hci_factory=Hci, discover=None, lock_directory=Path("/tmp")):
    discover = discover or controllers
    lock = acquire_lock(selected["interface"], lock_directory)
    hci = None
    try:
        verify_controller(selected, discover)
        if cancelled():
            raise Stopped()
        hci = hci_factory(selected["index"])
        # No radio command is sent to a controller whose slot was reused during bind.
        verify_controller(selected, discover)
        for opcode, data in ((0x0c03, b""), (0x2003, b""),
                             (0x0c01, struct.pack("<Q", 1 << 61)),
                             (0x2001, struct.pack("<Q", 2)),
                             (0x200b, struct.pack("<BHHBB", 0, 160, 144, 0, 0)),
                             (0x200c, b"\x01\x00")):
            hci.command(opcode, data, cancelled)
        emit({"type": "usb_bluetooth_ready", "description": selected["description"]})
        last = {}
        while not cancelled():
            verify_controller(selected, discover)
            if not select.select([hci.socket], [], [], 0.2)[0]:
                continue
            for row in parse_advertising(hci.socket.recv(4096)):
                now = time.monotonic()
                key = (row["address"], row["address_type"])
                if now - last.get(key, -1) < 1:
                    continue
                if len(last) >= 1024 and key not in last:
                    last.clear()
                last[key] = now
                emit(row)
    finally:
        try:
            if hci is not None:
                # Closing USER channel is the kernel's cleanup even after failure, unplug or SIGKILL.
                hci.close()
        finally:
            os.close(lock)


def main():
    def emit(value):
        print(json.dumps(value, separators=(",", ":")), flush=True)
    if len(sys.argv) == 2 and sys.argv[1] == "inventory":
        emit({"ok": True, "controllers": controllers()})
        return
    if len(sys.argv) != 3 or sys.argv[1] != "scan" or len(sys.argv[2]) > 8192:
        raise ValueError("Expected USB Bluetooth inventory or scan configuration")
    config = json.loads(base64.b64decode(sys.argv[2], validate=True))
    selected = config["controller"]
    if not re.fullmatch(r"(?:hci|ttyACM)[0-9]{1,5}", selected["interface"]) or not re.fullmatch(r"[0-9a-f]{64}", selected["token"]):
        raise ValueError("Invalid USB Bluetooth identity")
    if selected["backend"] == "hci":
        if selected["index"] != int(selected["interface"][3:]) or not 0 <= selected["index"] <= 65534:
            raise ValueError("Invalid USB Bluetooth index")
    elif selected["backend"] != "nordic_sniffer" or not re.fullmatch(r"ttyACM[0-9]{1,5}", selected["interface"]):
        raise ValueError("Unsupported USB Bluetooth firmware")
    pid, start = int(config["pid"]), str(config["start"])
    if pid <= 1 or not re.fullmatch(r"[0-9]{1,24}", start):
        raise ValueError("Invalid USB Bluetooth owner")
    duration = int(config.get("duration_seconds", 300))
    if not 1 <= duration <= 300:
        raise ValueError("USB Bluetooth scans are limited to five minutes")
    deadline = time.monotonic() + duration
    def cancelled():
        if time.monotonic() >= deadline or not owner_alive(pid, start):
            return True
        if select.select([sys.stdin], [], [], 0)[0]:
            # Stop or EOF closes the owned session, including loss of the app's pipe.
            os.read(sys.stdin.fileno(), 4096)
            return True
        return False
    try:
        if selected["backend"] == "hci":
            passive_scan(selected, cancelled, emit)
        else:
            passive_nordic(selected, cancelled, emit)
    except Stopped:
        pass
    finally:
        emit({"type": "ble_scan_stopped", "msg": "USB Bluetooth scan stopped; the exclusive controller handle was closed."})


if __name__ == "__main__":
    try:
        main()
    except Exception as error:
        print(json.dumps({"ok": False, "type": "usb_bluetooth_error", "msg": clean(str(error), 240)}), flush=True)
        sys.exit(1)
