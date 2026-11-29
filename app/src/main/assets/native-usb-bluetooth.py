"""Owned USB BLE discovery and capability-gated WHAD packet injection."""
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
import signal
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
                description = clean((ancestor / "product").read_text(errors="replace"))
                if (vendor, product) == ("1915", "522a") and "sniffer" in description.lower():
                    backend = "nordic_sniffer"
                elif ((vendor, product) == ("c0ff", "eeee") and description == "ButteRFly dongle"
                      and (ancestor / "manufacturer").read_text().strip() == "WHAD"):
                    backend = "whad"
                else:
                    break
                bus = int((ancestor / "busnum").read_text())
                address = int((ancestor / "devnum").read_text())
                identity = [entry.name, str(node), node.stat().st_ino, str(ancestor),
                            ancestor.stat().st_ino, vendor, product, bus, address]
                token = hashlib.sha256(json.dumps(identity, separators=(",", ":")).encode()).hexdigest()
                rows.append({"backend": backend, "interface": entry.name, "token": token,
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
        raise RuntimeError("No supported USB Bluetooth adapter found. Connect USB HCI, Nordic Sniffer or WHAD ButteRFly firmware.")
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


WHAD_BLE = 0x03000000


def pb_varint(value):
    if not isinstance(value, int) or not 0 <= value < 1 << 64:
        raise ValueError("Invalid WHAD integer")
    result = bytearray()
    while value > 127:
        result.append((value & 127) | 128)
        value >>= 7
    return bytes(result) + bytes((value,))


def pb_read_varint(data, offset):
    value = 0
    for index in range(10):
        if offset >= len(data):
            raise ValueError("Truncated WHAD integer")
        byte = data[offset]
        offset += 1
        if index == 9 and byte > 1:
            raise ValueError("Oversized WHAD integer")
        value |= (byte & 127) << (index * 7)
        if not byte & 128:
            return value, offset
    raise ValueError("Invalid WHAD integer")


def pb_int(field, value):
    return pb_varint(field << 3) + pb_varint(value)


def pb_bytes(field, value):
    return pb_varint((field << 3) | 2) + pb_varint(len(value)) + value


def pb_fields(data):
    if len(data) > 4096:
        raise ValueError("WHAD message exceeds its bound")
    result = {}
    offset = count = 0
    while offset < len(data):
        tag, offset = pb_read_varint(data, offset)
        field, wire = tag >> 3, tag & 7
        count += 1
        if not field or count > 128:
            raise ValueError("Invalid WHAD fields")
        if wire == 0:
            value, offset = pb_read_varint(data, offset)
        elif wire in (1, 2, 5):
            if wire == 2:
                size, offset = pb_read_varint(data, offset)
            else:
                size = 8 if wire == 1 else 4
            if size > 4096 or offset + size > len(data):
                raise ValueError("Truncated WHAD field")
            value = data[offset:offset + size]
            offset += size
        else:
            raise ValueError("Unsupported WHAD wire type")
        result.setdefault(field, []).append(value)
    return result


def pb_value(fields, field, default=0):
    values = fields.get(field, [])
    if len(values) > 1:
        raise ValueError("Duplicate WHAD scalar")
    value = values[0] if values else default
    if not isinstance(value, type(default)):
        raise ValueError("Unexpected WHAD field type")
    return value


def whad_message(domain, kind, payload=b""):
    return pb_bytes(domain, pb_bytes(kind, payload))


def whad_decode(packet):
    outer = pb_fields(packet)
    if len(outer) != 1:
        raise ValueError("Invalid WHAD envelope")
    domain = next(iter(outer))
    inner = pb_fields(pb_value(outer, domain, b""))
    if len(inner) != 1:
        raise ValueError("Invalid WHAD message envelope")
    kind = next(iter(inner))
    return domain, kind, pb_value(inner, kind, b"")


class WhadFrames:
    def __init__(self):
        self.buffer = bytearray()

    def feed(self, data):
        self.buffer.extend(data)
        if len(self.buffer) > 8192:
            self.buffer = self.buffer[-8192:]
        result = []
        while len(self.buffer) >= 4:
            if self.buffer[:2] != b"\xac\xbe":
                del self.buffer[0]
                continue
            size = int.from_bytes(self.buffer[2:4], "little")
            if not 1 <= size <= 4096:
                del self.buffer[0]
                continue
            if len(self.buffer) < size + 4:
                break
            result.append(bytes(self.buffer[4:size + 4]))
            del self.buffer[:size + 4]
        return result


class Whad(Nordic):
    """Small WHAD v1 UART client. No reset, speed change or firmware update command."""
    def __init__(self, interface):
        super().__init__(interface)
        self.decoder = WhadFrames()
        self.pending = []
        self.guard = lambda: None
        self.radio_owned = False
        self.cleanup_confirmed = True
        try:
            self.speed(115200)
            settings = termios.tcgetattr(self.fd)
            settings[2] &= ~termios.CRTSCTS
            termios.tcsetattr(self.fd, termios.TCSANOW, settings)
            termios.tcflush(self.fd, termios.TCIFLUSH)
        except BaseException:
            self.close()
            raise

    def send_message(self, domain, kind, payload=b"", cancelled=lambda: False):
        self.guard()
        if cancelled():
            raise Stopped()
        message = whad_message(domain, kind, payload)
        pending = b"\xac\xbe" + struct.pack("<H", len(message)) + message
        deadline = time.monotonic() + 1
        while pending:
            if cancelled():
                raise Stopped()
            if time.monotonic() >= deadline:
                raise RuntimeError("WHAD USB write timed out")
            if select.select([], [self.fd], [], 0.1)[1]:
                try:
                    pending = pending[os.write(self.fd, pending):]
                except BlockingIOError:
                    pass

    def messages(self):
        result = []
        for packet in self.read(0.1):
            try:
                result.append(whad_decode(packet))
            except ValueError:
                continue
        return result

    def query(self, domain, kind, payload=b"", expected=(1, 2), cancelled=lambda: False, timeout=1.5):
        self.send_message(domain, kind, payload, cancelled)
        deadline = time.monotonic() + timeout
        while time.monotonic() < deadline:
            self.guard()
            if cancelled():
                raise Stopped()
            answer = None
            for message in self.messages():
                if message[:2] == expected and answer is None:
                    answer = message[2]
                elif message[0] == 1:
                    fields = pb_fields(message[2])
                    code = pb_value(fields, 1) if message[1] == 2 else None
                    if code not in (None, 0):
                        raise RuntimeError(f"WHAD rejected command {domain}:{kind}, status {code}")
                elif message[0] == 3 and message[1] in (27, 30, 31, 32):
                    self.pending.append(message)
                    self.pending = self.pending[-64:]
            if answer is not None:
                return answer
        raise RuntimeError(f"WHAD command {domain}:{kind} timed out")

    def command(self, kind, payload=b"", cancelled=lambda: False):
        response = self.query(3, kind, payload, cancelled=cancelled)
        code = pb_value(pb_fields(response), 1)
        if code:
            raise RuntimeError(f"WHAD rejected BLE command {kind}, status {code}")

    def capabilities(self, cancelled=lambda: False):
        info = pb_fields(self.query(2, 3, pb_int(1, 0x0100), (2, 4), cancelled))
        if pb_value(info, 1) != 1 or pb_value(info, 3) > 0x0100:
            raise RuntimeError("Unsupported WHAD device or protocol version")
        domains = []
        for value in info.get(10, []):
            if isinstance(value, int):
                domains.append(value)
            else:
                offset = 0
                while offset < len(value):
                    item, offset = pb_read_varint(value, offset)
                    domains.append(item)
        capability = next((v & 0xffffff for v in domains if v & 0xff000000 == WHAD_BLE), 0)
        if not capability:
            raise RuntimeError("WHAD firmware does not expose Bluetooth LE")
        response = pb_fields(self.query(2, 5, pb_int(1, WHAD_BLE), (2, 6), cancelled))
        if pb_value(response, 1) != WHAD_BLE:
            raise RuntimeError("WHAD returned a different radio domain")
        commands = pb_value(response, 2)
        common = (1 << 18) | (1 << 19)
        inject = bool(capability & 4 and not capability & 128 and commands & (common | (1 << 14)) == common | (1 << 14))
        return {"ok": True, "firmware": ".".join(str(pb_value(info, field)) for field in (7, 8, 9)),
                "can_scan": bool(capability & 2 and commands & (common | 2) == common | 2),
                "can_inject": inject, "can_inject_connection": inject and bool(commands & (1 << 7))}

    def stop_owned(self):
        self.cleanup_confirmed = False
        self.command(19)
        self.cleanup_confirmed = True

    def close(self):
        if self.fd < 0:
            return
        try:
            if self.radio_owned:
                self.stop_owned()
        finally:
            if self.original is not None:
                try:
                    termios.tcsetattr(self.fd, termios.TCSANOW, self.original)
                except OSError:
                    pass
            os.close(self.fd)
            self.fd = -1


def injection_request(request):
    mode = request.get("mode", "advertising")
    if mode not in ("advertising", "peripheral", "central"):
        raise ValueError("Choose advertising or a selected connection direction")
    text = re.sub(r"\s", "", str(request.get("pdu", "")))
    if not re.fullmatch(r"[0-9a-fA-F]{4,78}", text) or len(text) % 2:
        raise ValueError("Supply a complete legacy BLE PDU as hexadecimal bytes")
    pdu = bytes.fromhex(text)
    if pdu[1] != len(pdu) - 2:
        raise ValueError("The PDU length byte must match its payload")
    count, interval = request.get("count", 1), request.get("interval_ms", 1000)
    if type(count) is not int or type(interval) is not int or not 1 <= count <= 20 or not 100 <= interval <= 1000:
        raise ValueError("Injection is limited to 1-20 packets, spaced 100-1000 ms apart")
    result = {"mode": mode, "pdu": pdu, "count": count, "interval_ms": interval}
    if mode == "advertising":
        channel = request.get("channel", 37)
        if type(channel) is not int or channel not in (37, 38, 39):
            raise ValueError("Legacy advertisements use channel 37, 38 or 39")
        kind = pdu[0] & 15
        if kind not in (0, 1, 2, 4, 6) or not 6 <= pdu[1] <= 37 or kind == 1 and pdu[1] != 12:
            raise ValueError("Supply a legacy advertising PDU with its advertiser address")
        result.update(channel=channel, access_address=0x8e89bed6, direction=0)
    else:
        if len(pdu) > 29 or pdu[0] & 3 == 0 or pdu[0] & 0xe0:
            raise ValueError("Connection injection accepts a legacy data/control PDU up to 27 payload bytes")
        for field, length in (("access_address", 8), ("crc_init", 6), ("channel_map", 10)):
            value = str(request.get(field, ""))
            if not re.fullmatch(r"[0-9a-fA-F]{" + str(length) + "}", value):
                raise ValueError("Supply the selected test connection's " + field.replace("_", " "))
            result[field] = int(value, 16)
        if result["access_address"] in (0, 0xffffffff, 0x8e89bed6):
            raise ValueError("Supply a data connection access address")
        channel_map = result["channel_map"]
        if channel_map >> 37 or bin(channel_map).count("1") < 2:
            raise ValueError("The channel map must contain at least two of the 37 data channels")
        hop, interval_units = request.get("hop_increment"), request.get("hop_interval")
        if type(hop) is not int or type(interval_units) is not int or not 5 <= hop <= 16 or not 6 <= interval_units <= 3200:
            raise ValueError("Connection hop increment is 5-16; interval is 6-3200 units of 1.25 ms")
        result.update(hop_increment=hop, hop_interval=interval_units,
                      direction=3 if mode == "peripheral" else 4, channel=0)
    return result


def whad_wait(serial, kind, access_address, cancelled, timeout):
    deadline = time.monotonic() + timeout
    while time.monotonic() < deadline:
        serial.guard()
        if cancelled():
            raise Stopped()
        messages = serial.pending
        serial.pending = []
        messages += serial.messages()
        for domain, actual, payload in messages:
            if domain != 3:
                continue
            fields = pb_fields(payload)
            if actual == 32 and pb_value(fields, 1) == access_address:
                raise RuntimeError("The selected BLE connection lost synchronization")
            address_field = 1 if actual == 27 else 2
            if actual == kind and pb_value(fields, address_field) == access_address:
                return fields
    raise RuntimeError("WHAD synchronization or injection report timed out")


def parse_whad_advertising(payload):
    fields = pb_fields(payload)
    if pb_value(fields, 2) not in (37, 38, 39) or pb_value(fields, 7) != 0x8e89bed6:
        return []
    if 6 in fields and not pb_value(fields, 6):
        return []
    pdu = pb_value(fields, 8, b"")
    if len(pdu) < 8 or pdu[1] != len(pdu) - 2 or pdu[0] & 15 not in (0, 1, 2, 4, 6) or pdu[1] > 37:
        return []
    kind = pdu[0] & 15
    if kind == 1 and pdu[1] != 12:
        return []
    rssi = pb_value(fields, 3, 0) & 0xffffffff
    if rssi & 0x80000000:
        rssi -= 1 << 32
    return [{"type": "ble_device", "address": ":".join(f"{b:02X}" for b in pdu[2:8][::-1]),
             "address_type": (pdu[0] >> 6) & 1, "connectable": kind in (0, 1), "rssi": max(-127, min(20, rssi)),
             **advertising_data(b"" if kind == 1 else pdu[8:])}]


def whad_operation(selected, operation, cancelled, emit, request=None, serial_factory=Whad,
                   discover=None, lock_directory=Path("/tmp")):
    if selected.get("backend") != "whad":
        raise ValueError("BLE injection requires WHAD/ButteRFly firmware. Nordic Sniffer firmware is passive only.")
    request = injection_request(request or {}) if operation == "inject" else None
    discover = discover or controllers
    lock = acquire_lock(selected["interface"], lock_directory)
    serial = None
    cleanup = True
    try:
        verify_controller(selected, discover)
        if cancelled():
            raise Stopped()
        serial = serial_factory(selected["interface"])
        serial.guard = lambda: verify_controller(selected, discover)
        serial.guard()
        capability = serial.capabilities(cancelled)
        if operation == "capabilities":
            return capability
        if operation == "inject" and (not capability["can_inject"] or request["mode"] != "advertising" and not capability["can_inject_connection"]):
            raise RuntimeError("The selected WHAD firmware does not advertise the required BLE injection commands")
        if operation == "scan" and not capability["can_scan"]:
            raise RuntimeError("The selected WHAD firmware does not advertise passive BLE scanning")
        serial.radio_owned = True
        serial.command(19, cancelled=cancelled)
        serial.pending = []
        if operation == "stop":
            return {"ok": True, "cleanup_confirmed": True}
        if operation == "scan":
            serial.command(2, pb_int(2, 37) + pb_bytes(3, b"\xff" * 6), cancelled)
            serial.command(18, cancelled=cancelled)
            emit({"type": "usb_bluetooth_ready", "firmware": capability["firmware"]})
            last = {}
            while not cancelled():
                serial.guard()
                messages = serial.pending
                serial.pending = []
                messages += serial.messages()
                for domain, kind, payload in messages:
                    if (domain, kind) != (3, 30):
                        continue
                    for row in parse_whad_advertising(payload):
                        key = (row["address"], row["address_type"])
                        now = time.monotonic()
                        if now - last.get(key, -1) < 1:
                            continue
                        if len(last) >= 1024 and key not in last:
                            last.clear()
                        last[key] = now
                        emit(row)
            return
        if request["mode"] != "advertising":
            payload = (pb_int(1, request["access_address"]) + pb_int(2, request["crc_init"])
                       + pb_bytes(3, request["channel_map"].to_bytes(5, "little"))
                       + pb_int(4, request["hop_interval"]) + pb_int(5, request["hop_increment"]))
            serial.command(7, payload, cancelled)
            serial.command(18, cancelled=cancelled)
            emit({"type": "ble_inject_progress", "status": "synchronizing", "accepted": 0, "confirmed": 0})
            whad_wait(serial, 27, request["access_address"], cancelled, 8)
        emit({"type": "usb_bluetooth_ready", "mode": "inject", "firmware": capability["firmware"]})
        accepted = confirmed = 0
        for index in range(request["count"]):
            if cancelled():
                raise Stopped()
            payload = (pb_int(1, request["direction"]) + pb_int(2, request["channel"])
                       + pb_int(3, request["access_address"]) + pb_bytes(4, request["pdu"]))
            serial.command(14, payload, cancelled)
            accepted += 1
            if request["mode"] != "advertising":
                result = whad_wait(serial, 31, request["access_address"], cancelled, 3)
                if pb_value(result, 1):
                    confirmed += 1
            emit({"type": "ble_inject_progress", "status": "running", "accepted": accepted, "confirmed": confirmed,
                  "requested": request["count"], "over_air_delivery_verified": False})
            if index + 1 < request["count"]:
                until = time.monotonic() + request["interval_ms"] / 1000
                while time.monotonic() < until:
                    if cancelled():
                        raise Stopped()
                    time.sleep(0.02)
    finally:
        armed = serial is not None and serial.radio_owned
        try:
            if serial is not None:
                try:
                    serial.close()
                except BaseException:
                    cleanup = False
                    raise
        finally:
            os.close(lock)
            if operation == "inject":
                emit({"type": "ble_inject_stopped", "cleanup_confirmed": cleanup,
                      "msg": ("WHAD Stop acknowledged; serial released." if armed else "No injection was armed; serial released.")
                      if cleanup else "WHAD Stop was not confirmed. Keep the adapter attached and retry Stop."})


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


def wait_for_injection_arm(cancelled):
    """A spawned helper cannot transmit until its owner publishes and arms that run."""
    data = b""
    until = time.monotonic() + 5
    while time.monotonic() < until:
        if cancelled():
            raise Stopped()
        if select.select([sys.stdin], [], [], 0.1)[0]:
            chunk = os.read(sys.stdin.fileno(), 32)
            if not chunk:
                raise Stopped()
            data += chunk
            if data == b"arm\n":
                return
            if b"\n" in data or len(data) > 16:
                raise Stopped()
    raise RuntimeError("BLE injection was not armed by its owning app")


def main():
    job_id = None
    def emit(value):
        if job_id is not None:
            value = {**value, "native_job_id": job_id}
        print(json.dumps(value, separators=(",", ":")), flush=True)
    if len(sys.argv) == 2 and sys.argv[1] == "inventory":
        emit({"ok": True, "controllers": controllers()})
        return
    if len(sys.argv) != 3 or sys.argv[1] not in ("scan", "inject", "capabilities", "stop") or len(sys.argv[2]) > 8192:
        raise ValueError("Expected USB Bluetooth operation and configuration")
    operation = sys.argv[1]
    config = json.loads(base64.b64decode(sys.argv[2], validate=True))
    if operation == "inject":
        job_id = str(config.get("native_job_id", ""))
        if not re.fullmatch(r"[0-9a-fA-F-]{36}", job_id):
            raise ValueError("Invalid BLE injection owner")
    selected = config["controller"]
    if not re.fullmatch(r"(?:hci|ttyACM)[0-9]{1,5}", selected["interface"]) or not re.fullmatch(r"[0-9a-f]{64}", selected["token"]):
        raise ValueError("Invalid USB Bluetooth identity")
    if selected["backend"] == "hci":
        if selected["index"] != int(selected["interface"][3:]) or not 0 <= selected["index"] <= 65534:
            raise ValueError("Invalid USB Bluetooth index")
    elif selected["backend"] not in ("nordic_sniffer", "whad") or not re.fullmatch(r"ttyACM[0-9]{1,5}", selected["interface"]):
        raise ValueError("Unsupported USB Bluetooth firmware")
    if operation in ("capabilities", "stop"):
        result = whad_operation(selected, operation, lambda: False, emit)
        emit(result)
        return
    if operation == "inject" and selected["backend"] != "whad":
        raise ValueError("BLE injection requires WHAD/ButteRFly firmware. Nordic Sniffer firmware is passive only.")
    pid, start = int(config["pid"]), str(config["start"])
    if pid <= 1 or not re.fullmatch(r"[0-9]{1,24}", start):
        raise ValueError("Invalid USB Bluetooth owner")
    duration = int(config.get("duration_seconds", 300))
    maximum = 30 if operation == "inject" else 300
    if not 1 <= duration <= maximum:
        raise ValueError(f"USB Bluetooth operation is limited to {maximum} seconds")
    deadline = time.monotonic() + duration
    stopping = False
    def interrupted(signum, frame):
        nonlocal stopping
        stopping = True
    for signum in (signal.SIGTERM, signal.SIGHUP, signal.SIGINT):
        signal.signal(signum, interrupted)
    def cancelled():
        nonlocal stopping
        if time.monotonic() >= deadline or not owner_alive(pid, start):
            stopping = True
        if not stopping and select.select([sys.stdin], [], [], 0)[0]:
            # Stop or EOF closes the owned session, including loss of the app's pipe.
            os.read(sys.stdin.fileno(), 4096)
            stopping = True
        return stopping
    operation_started = False
    try:
        if operation == "inject":
            wait_for_injection_arm(lambda: stopping or time.monotonic() >= deadline or not owner_alive(pid, start))
            if cancelled():
                raise Stopped()
            injection_request(config.get("request", {}))
        if selected["backend"] == "whad":
            operation_started = True
            whad_operation(selected, operation, cancelled, emit, config.get("request"))
        elif selected["backend"] == "hci":
            passive_scan(selected, cancelled, emit)
        else:
            passive_nordic(selected, cancelled, emit)
    except Stopped:
        pass
    finally:
        if operation == "inject" and not operation_started:
            emit({"type": "ble_inject_stopped", "cleanup_confirmed": True,
                  "msg": "No injection was armed; no radio control was sent."})
        if operation == "scan":
            emit({"type": "ble_scan_stopped", "msg": "USB Bluetooth scan stopped; the exclusive controller handle was closed."})


if __name__ == "__main__":
    try:
        main()
    except Exception as error:
        print(json.dumps({"ok": False, "type": "usb_bluetooth_error", "msg": clean(str(error), 240)}), flush=True)
        sys.exit(1)
