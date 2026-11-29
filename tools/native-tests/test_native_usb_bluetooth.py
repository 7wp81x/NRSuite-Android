"""Protocol and ownership fixtures use synthetic USB trees/frames, never a radio."""
import importlib.util
import os
from pathlib import Path
import struct
import tempfile
import unittest
from unittest.mock import patch

SOURCE = Path(__file__).resolve().parents[2] / "app/src/main/assets/native-usb-bluetooth.py"
SPEC = importlib.util.spec_from_file_location("native_usb_bluetooth", SOURCE)
bt = importlib.util.module_from_spec(SPEC)
SPEC.loader.exec_module(bt)


def hci_packet(data=b"\x02\x01\x06\x05\x09Test", kind=0, rssi=-45):
    report = bytes((kind, 1)) + bytes.fromhex("665544332211") + bytes((len(data),)) + data + struct.pack("b", rssi)
    return bytes((4, 0x3e, len(report) + 2, 2, 1)) + report


def nordic_packet(data=b"\x05\x09Test", protocol=3, flags=1, kind=0):
    radio = bytes.fromhex("d6be898e") + bytes((kind | 0x40, len(data) + 6, 0)) + bytes.fromhex("665544332211") + data + b"\x00" * 3
    payload = bytes((10, flags, 37, 45)) + b"\x00" * 6 + radio
    header = bytes((6, len(payload), 1)) if protocol == 1 else struct.pack("<HB", len(payload), protocol)
    return header + b"\x01\x00\x02" + payload


class UsbBluetoothTests(unittest.TestCase):
    def test_hci_advertisement_preserves_metadata(self):
        data = b"\x05\x09Test\x03\x03\x0f\x18\x04\xff\x4c\x00\x01"
        row = bt.parse_advertising(hci_packet(data))[0]
        self.assertEqual(row["address"], "11:22:33:44:55:66")
        self.assertEqual((row["name"], row["rssi"], row["address_type"]), ("Test", -45, 1))
        self.assertEqual(row["services"], ["0000180f-0000-1000-8000-00805f9b34fb"])
        self.assertEqual(row["manufacturer_data"], "4c0001")
        self.assertTrue(row["connectable"])

    def test_hci_rejects_truncation_lengths_and_unknown_report_types(self):
        packet = hci_packet()
        self.assertEqual(bt.parse_advertising(packet[:-1]), [])
        self.assertEqual(bt.parse_advertising(packet + b"\x00"), [])
        self.assertEqual(bt.parse_advertising(hci_packet(kind=7)), [])

    def test_hci_nonconnectable_and_unavailable_rssi(self):
        row = bt.parse_advertising(hci_packet(kind=3, rssi=127))[0]
        self.assertFalse(row["connectable"])
        self.assertEqual(row["rssi"], -127)

    def test_advertising_tlv_is_bounded_and_control_text_removed(self):
        self.assertEqual(bt.advertising_data(b"\x05\x09A\x00B\x01")["name"], "AB")
        self.assertEqual(bt.advertising_data(b"\x20\x09bad")["name"], "")

    def test_slip_chunking_escape_resynchronization_and_bounds(self):
        raw = b"\xab\xbc\xcd\x01"
        encoded = bt.slip_encode(raw)
        decoder = bt.Slip()
        self.assertEqual(decoder.feed(encoded[:4]), [])
        self.assertEqual(decoder.feed(encoded[4:]), [raw])
        self.assertEqual(decoder.feed(b"\xab\xcd\x01\xbc"), [])
        self.assertEqual(decoder.feed(b"\xab" + b"a" * 1025 + b"\xbc"), [])
        self.assertEqual(decoder.feed(bt.slip_encode(b"ok")), [b"ok"])

    def test_nordic_v1_v2_v3_frames_decode_to_the_same_ble_model(self):
        for protocol in (1, 2, 3):
            row = bt.parse_nordic_advertising(nordic_packet(protocol=protocol))[0]
            self.assertEqual((row["name"], row["rssi"], row["address"]), ("Test", -45, "11:22:33:44:55:66"))
            self.assertTrue(row["connectable"])

    def test_nordic_invalid_crc_data_channel_and_truncation_are_ignored(self):
        self.assertEqual(bt.parse_nordic_advertising(nordic_packet(flags=0)), [])
        self.assertEqual(bt.parse_nordic_advertising(nordic_packet(flags=5)), [])
        self.assertEqual(bt.parse_nordic_advertising(nordic_packet()[:-1]), [])
        self.assertEqual(bt.parse_nordic_advertising(nordic_packet(kind=5)), [])
        self.assertEqual(bt.parse_nordic_advertising(nordic_packet(flags=0x21)), [])

    def test_single_selection_never_falls_back_or_guesses_among_adapters(self):
        with self.assertRaises(RuntimeError): bt.select_controller([])
        with self.assertRaises(RuntimeError): bt.select_controller([{}, {}])
        self.assertEqual(bt.select_controller([{"interface": "hci3"}])["interface"], "hci3")

    def test_pinned_identity_rejects_removal_and_hci_slot_reuse(self):
        selected = {"backend": "hci", "interface": "hci1", "token": "original"}
        with self.assertRaises(RuntimeError): bt.verify_controller(selected, lambda: [])
        with self.assertRaises(RuntimeError): bt.verify_controller(selected, lambda: [{**selected, "token": "replacement"}])

    def test_real_usb_ancestor_and_firmware_define_adapter_identity(self):
        with tempfile.TemporaryDirectory() as temporary:
            base = Path(temporary); devices = base / "devices"; usb = devices / "usb1/1-2"
            usb.mkdir(parents=True)
            for name, value in {"idVendor": "1915", "idProduct": "522a", "busnum": "1", "devnum": "7", "product": "nRF Sniffer for Bluetooth LE"}.items():
                (usb / name).write_text(value)
            serial = base / "tty"; serial.mkdir(); node = usb / "1-2:1.0/tty/ttyACM0"; node.mkdir(parents=True)
            (serial / "ttyACM0").symlink_to(node)
            rows = bt.nordic_controllers(serial, devices)
            self.assertEqual(len(rows), 1)
            original = rows[0]["token"]
            (usb / "devnum").write_text("8")
            self.assertNotEqual(bt.nordic_controllers(serial, devices)[0]["token"], original)
            (usb / "idProduct").write_text("521f")
            self.assertEqual(bt.nordic_controllers(serial, devices), [])

    def test_uart_and_virtual_hci_are_excluded(self):
        with tempfile.TemporaryDirectory() as temporary:
            base = Path(temporary); devices = base / "devices"; node = devices / "platform/bluetooth/hci0"
            node.mkdir(parents=True); cls = base / "bluetooth"; cls.mkdir(); (cls / "hci0").symlink_to(node)
            self.assertEqual(bt.hci_controllers(cls, devices), [])

    def test_live_owner_start_time_and_zombie_checks(self):
        with tempfile.TemporaryDirectory() as temporary:
            proc = Path(temporary); (proc / "9").mkdir()
            fields = ["S"] + ["0"] * 18 + ["123"]
            (proc / "9/stat").write_text("9 (app with spaces) " + " ".join(fields))
            self.assertTrue(bt.owner_alive(9, "123", proc))
            self.assertFalse(bt.owner_alive(9, "124", proc))
            fields[0] = "Z"; (proc / "9/stat").write_text("9 (app) " + " ".join(fields))
            self.assertFalse(bt.owner_alive(9, "123", proc))

    def test_lock_rejects_concurrent_owner_and_symlink(self):
        with tempfile.TemporaryDirectory() as temporary:
            directory = Path(temporary); first = bt.acquire_lock("hci1", directory)
            try:
                with self.assertRaises(BlockingIOError): bt.acquire_lock("hci1", directory)
            finally: os.close(first)
            target = directory / "target"; target.write_text("preserve")
            (directory / "nrsuite-usb-bluetooth-hci2.lock").symlink_to(target)
            with self.assertRaises(OSError): bt.acquire_lock("hci2", directory)
            self.assertEqual(target.read_text(), "preserve")

    def test_slot_replacement_during_bind_sends_no_hci_commands_and_closes(self):
        selected = {"backend": "hci", "interface": "hci1", "index": 1, "token": "old", "description": "Fixture"}
        class Fake:
            closed = False
            def command(self, *args): raise AssertionError("replacement must not receive commands")
            def close(self): self.closed = True
        fake = Fake()
        with tempfile.TemporaryDirectory() as temporary:
            with patch.object(bt, "verify_controller", side_effect=[None, RuntimeError("replaced")]):
                with self.assertRaises(RuntimeError): bt.passive_scan(selected, lambda: False, lambda row: None, lambda index: fake, lock_directory=Path(temporary))
        self.assertTrue(fake.closed)

    def test_hci_startup_is_passive_and_closes_the_exclusive_socket(self):
        selected = {"backend": "hci", "interface": "hci1", "index": 1, "token": "old", "description": "Fixture"}
        class Fake:
            closed = False
            commands = []
            def command(self, opcode, data, cancelled): self.commands.append((opcode, data))
            def close(self): self.closed = True
        fake = Fake(); seen = []
        with tempfile.TemporaryDirectory() as temporary:
            bt.passive_scan(selected, lambda: bool(seen), seen.append, lambda index: fake,
                            lambda: [selected], Path(temporary))
        parameters = next(data for opcode, data in fake.commands if opcode == 0x200b)
        self.assertEqual(parameters[0], 0)
        self.assertNotIn(0x200d, [opcode for opcode, data in fake.commands])
        self.assertTrue(fake.closed)

    def test_cancelled_start_never_opens_the_selected_radio(self):
        selected = {"backend": "hci", "interface": "hci1", "index": 1, "token": "fixture"}
        with tempfile.TemporaryDirectory() as temporary:
            with self.assertRaises(bt.Stopped):
                bt.passive_scan(selected, lambda: True, lambda row: None,
                                lambda index: self.fail("cancelled start opened a radio"),
                                lambda: [selected], Path(temporary))

    def test_nordic_stop_closes_only_the_owned_serial_session(self):
        selected = {"backend": "nordic_sniffer", "interface": "ttyACM0", "token": "fixture", "description": "Fixture"}
        class Fake:
            closed = False
            sent = []
            def version(self, cancelled): return "fixture-version"
            def send(self, *args): self.sent.append(args)
            def read(self): return []
            def close(self): self.closed = True
        fake = Fake(); seen = []
        with tempfile.TemporaryDirectory() as temporary:
            bt.passive_nordic(selected, lambda: bool(seen), seen.append, lambda iface: fake,
                              lambda: [selected], Path(temporary))
        self.assertTrue(fake.closed)
        self.assertEqual(fake.sent, [(7, b"\x00")])
        self.assertEqual(seen[0]["type"], "usb_bluetooth_ready")


if __name__ == "__main__":
    unittest.main()
