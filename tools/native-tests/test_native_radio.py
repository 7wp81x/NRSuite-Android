"""Offline packet-format checks. Importing this test never opens a radio socket."""
import sys
sys.dont_write_bytecode=True
import importlib.util
from pathlib import Path
import struct
import unittest

spec = importlib.util.spec_from_file_location("native_radio", Path(__file__).resolve().parents[2] / "app/src/main/assets/native-radio.py")
radio = importlib.util.module_from_spec(spec)
spec.loader.exec_module(radio)


class PacketTests(unittest.TestCase):
    def test_deauth_address_order_reason_and_sequence(self):
        frame = radio.deauth("02:11:22:33:44:55", "06:11:22:33:44:55", 7, 17)
        self.assertEqual(len(frame), 34)
        self.assertEqual(frame[:8], radio.RADIOTAP)
        self.assertEqual(frame[8:10], b"\xc0\0")
        self.assertEqual(frame[12:18], radio.mac("06:11:22:33:44:55"))
        self.assertEqual(frame[18:24], radio.mac("02:11:22:33:44:55"))
        self.assertEqual(struct.unpack_from("<H", frame, 30)[0], 17 << 4)
        self.assertEqual(struct.unpack_from("<H", frame, 32)[0], 7)

    def test_beacon_ssid_rates_channel_and_hidden_mode(self):
        frame = radio.beacon("Demo", "02:11:22:33:44:55", 6, 0)
        self.assertIn(b"\0\x04Demo", frame)
        self.assertTrue(frame.endswith(b"\x03\x01\x06"))
        self.assertNotIn(b"Demo", radio.beacon("Demo", "02:11:22:33:44:55", 6, 0, True))
        five = radio.beacon("Demo", "02:11:22:33:44:55", 36, 0)
        self.assertIn(b"\x01\x03\x8c\x98\xb0", five)

    def test_ssid_limit_is_bytes_not_characters(self):
        with self.assertRaises(ValueError):
            radio.beacon("\u00e9" * 17, "02:11:22:33:44:55", 1, 0)
        radio.beacon("\u00e9" * 16, "02:11:22:33:44:55", 1, 0)


if __name__ == "__main__":
    unittest.main()
