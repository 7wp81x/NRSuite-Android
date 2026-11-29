"""Synthetic BLE PDUs and WHAD UART peers only. These tests do not use a radio."""
import importlib.util
import base64
import contextlib
import io
import json
import os
from pathlib import Path
import pty
import select
import struct
import tempfile
import termios
import threading
import time
import unittest
from unittest.mock import patch

spec = importlib.util.spec_from_file_location("nrsuite_whad_test", Path(__file__).parents[2] / "app/src/main/assets/native-usb-bluetooth.py")
ble = importlib.util.module_from_spec(spec)
spec.loader.exec_module(ble)
ADVERTISEMENT = "420F0100000000C008094E52532D4C4142"
SELECTED = {"backend": "whad", "interface": "ttyACM0", "token": "a" * 64, "description": "Synthetic WHAD fixture"}


def vi(value):
    result = bytearray()
    while value >= 128:
        result.append((value & 127) | 128)
        value >>= 7
    result.append(value)
    return bytes(result)


def integer(field, value):
    return vi(field * 8) + vi(value)


def blob(field, value):
    return vi(field * 8 + 2) + vi(len(value)) + value


def response(domain, kind, data=b""):
    payload = blob(domain, blob(kind, data))
    return b"\xac\xbe" + struct.pack("<H", len(payload)) + payload


class Peer:
    """A PTY firmware simulator, with independent framing and explicit protocol fields."""
    def __init__(self, capability=6, commands=None, stop_failure=False, advertise=False):
        self.master, self.slave = pty.openpty()
        self.original = termios.tcgetattr(self.slave)
        self.capability = capability
        self.commands = commands if commands is not None else sum(1 << bit for bit in (1, 7, 14, 18, 19))
        self.stop_failure = stop_failure
        self.advertise = advertise
        self.seen = []
        self.sent_packets = []
        self.errors = []
        self.done = threading.Event()
        self.address = None
        self.stop_count = 0
        self.thread = threading.Thread(target=self.run, daemon=True)
        self.thread.start()

    def run(self):
        buffer = bytearray()
        try:
            while not self.done.is_set():
                if not select.select([self.master], [], [], 0.03)[0]:
                    continue
                buffer.extend(os.read(self.master, 4096))
                while len(buffer) >= 4:
                    if buffer[:2] != b"\xac\xbe":
                        raise AssertionError("Unexpected UART framing")
                    length = struct.unpack_from("<H", buffer, 2)[0]
                    if len(buffer) < length + 4:
                        break
                    packet = bytes(buffer[4:length + 4]); del buffer[:length + 4]
                    domain, kind, payload = ble.whad_decode(packet)
                    self.seen.append((domain, kind, payload))
                    if (domain, kind) == (2, 3):
                        info = integer(1, 1) + integer(3, 0x0100) + integer(7, 1) + integer(9, 2)
                        info += blob(10, vi(ble.WHAD_BLE | self.capability))
                        answer = response(2, 4, info)
                    elif (domain, kind) == (2, 5):
                        answer = response(2, 6, integer(1, ble.WHAD_BLE) + integer(2, self.commands))
                    elif domain == 3:
                        if kind == 19:
                            self.stop_count += 1
                        code = 1 if self.stop_failure and self.stop_count > 1 else 0
                        answer = response(1, 2, integer(1, code) if code else b"")
                        if kind == 7:
                            self.address = ble.pb_value(ble.pb_fields(payload), 1)
                        elif kind == 18 and self.address:
                            answer += response(3, 27, integer(1, self.address))
                        elif kind == 18 and self.advertise:
                            answer += response(3, 30, integer(2, 37) + integer(6, 1) + integer(7, 0x8e89bed6) + blob(8, bytes.fromhex(ADVERTISEMENT)))
                        elif kind == 14:
                            fields = ble.pb_fields(payload); self.sent_packets.append(fields)
                            direction = ble.pb_value(fields, 1)
                            if direction in (3, 4):
                                answer += response(3, 31, integer(1, 1) + integer(2, self.address) + integer(3, 2))
                    else:
                        raise AssertionError("Unexpected protocol domain")
                    os.write(self.master, answer)
        except BaseException as error:
            if not self.done.is_set(): self.errors.append(error)

    def open(self):
        original_open = os.open
        def redirect(path, flags, *args, **kwargs):
            if path == "/dev/ttyACM0": return os.dup(self.slave)
            return original_open(path, flags, *args, **kwargs)
        with patch.object(ble.os, "open", side_effect=redirect):
            return ble.Whad("ttyACM0")

    def close(self):
        self.done.set(); self.thread.join(1)
        os.close(self.master); os.close(self.slave)
        if self.errors: raise self.errors[0]


class InjectionTests(unittest.TestCase):
    def main_with_control(self, control):
        read_fd, write_fd = os.pipe()
        config = {"controller": SELECTED, "pid": 42, "start": "1", "native_job_id": "11111111-1111-1111-1111-111111111111",
                  "duration_seconds": 30, "request": {"pdu": ADVERTISEMENT}}
        if control: os.write(write_fd, control)
        else: os.close(write_fd)
        output = io.StringIO()
        try:
            with os.fdopen(read_fd, "rb", buffering=0) as stream, patch.object(ble.sys, "stdin", stream), \
                 patch.object(ble.sys, "argv", ["helper", "inject", base64.b64encode(json.dumps(config).encode()).decode()]), \
                 patch.object(ble, "owner_alive", return_value=True), patch.object(ble.signal, "signal"), \
                 patch.object(ble, "whad_operation") as operation, contextlib.redirect_stdout(output):
                ble.main()
                calls = operation.call_count
        finally:
            if control: os.close(write_fd)
        return calls, [json.loads(line) for line in output.getvalue().splitlines()]

    def test_stop_or_eof_before_arming_never_enters_radio_operation(self):
        for control in (b"", b"stop\n", b"arm\nstop\n"):
            calls, events = self.main_with_control(control)
            self.assertEqual(calls, 0)
            self.assertTrue(events[-1]["cleanup_confirmed"])
            self.assertIn("no radio control", events[-1]["msg"])

    def test_only_explicit_owner_arming_can_enter_injection_operation(self):
        calls, events = self.main_with_control(b"arm\n")
        self.assertEqual(calls, 1)
        self.assertEqual(events, [])

    def connection(self, mode="peripheral"):
        return {"mode": mode, "pdu": "0100", "access_address": "11223344", "crc_init": "123456",
                "channel_map": "1fffffffff", "hop_interval": 24, "hop_increment": 5}

    def operation(self, peer, operation, request=None, emit=None, cancelled=lambda: False, discover=None):
        events = []
        with tempfile.TemporaryDirectory() as directory:
            value = ble.whad_operation(SELECTED, operation, cancelled, emit or events.append, request,
                serial_factory=lambda iface: peer.open(), discover=discover or (lambda: [SELECTED]), lock_directory=Path(directory))
        return value, events

    def test_golden_uart_discovery_and_empty_success_frames(self):
        message = ble.whad_message(2, 3, ble.pb_int(1, 0x0100))
        self.assertEqual(message.hex(), "12051a03088002")
        self.assertEqual(ble.whad_decode(bytes.fromhex("0a021200")), (1, 2, b""))

    def test_fragmented_frames_resynchronize_and_bound_noise(self):
        decoder = ble.WhadFrames()
        self.assertEqual(decoder.feed(b"noise\xac\xbe\xff\xff\xac"), [])
        self.assertEqual(decoder.feed(bytes.fromhex("be04000a021200")), [bytes.fromhex("0a021200")])
        decoder.feed(b"x" * 20000)
        self.assertLessEqual(len(decoder.buffer), 8192)

    def test_malformed_protobuf_fields_are_rejected(self):
        for data in (b"\x00", b"\x0a\x10x", b"\x08" + b"\xff" * 10, b"\x0b"):
            with self.assertRaises(ValueError): ble.pb_fields(data)
        with self.assertRaises(ValueError): ble.pb_value(ble.pb_fields(b"\x08\x01\x08\x02"), 1)

    def test_legacy_advertisement_and_connection_parameters_validate(self):
        self.assertEqual(ble.injection_request({"pdu": ADVERTISEMENT})["pdu"], bytes.fromhex(ADVERTISEMENT))
        for mode in ("central", "peripheral"):
            request = ble.injection_request(self.connection(mode))
            self.assertEqual(request["direction"], 4 if mode == "central" else 3)
            self.assertEqual(request["channel_map"], 0x1fffffffff)

    def test_invalid_packets_counts_and_channels_are_refused(self):
        cases = [{"pdu": "420101"}, {"pdu": ADVERTISEMENT, "count": 21}, {"pdu": ADVERTISEMENT, "count": True},
                 {"pdu": ADVERTISEMENT, "interval_ms": 99}, {"pdu": ADVERTISEMENT, "channel": 0},
                 {**self.connection(), "access_address": "8e89bed6"}, {**self.connection(), "channel_map": "ffffffffff"},
                 {**self.connection(), "hop_interval": 5}, {**self.connection(), "pdu": "0000"}]
        for request in cases:
            with self.subTest(request=request), self.assertRaises(ValueError): ble.injection_request(request)

    def test_sniffer_firmware_is_rejected_before_open_or_any_command(self):
        selected = dict(SELECTED, backend="nordic_sniffer")
        with self.assertRaisesRegex(ValueError, "Nordic Sniffer"):
            ble.whad_operation(selected, "inject", lambda: False, lambda row: None, {"pdu": ADVERTISEMENT},
                serial_factory=lambda name: self.fail("Sniffer was opened"))

    def test_discovery_is_read_only_and_restores_serial_attributes(self):
        peer = Peer()
        try:
            result, events = self.operation(peer, "capabilities")
            self.assertTrue(result["can_inject"]); self.assertTrue(result["can_inject_connection"])
            self.assertEqual(result["firmware"], "1.0.2")
            self.assertEqual([(d, k) for d, k, p in peer.seen], [(2, 3), (2, 5)])
            self.assertEqual(termios.tcgetattr(peer.slave), peer.original)
            self.assertEqual(events, [])
        finally: peer.close()

    def test_missing_injection_capability_never_arms_radio(self):
        peer = Peer(capability=2)
        try:
            with self.assertRaisesRegex(RuntimeError, "required BLE injection"):
                self.operation(peer, "inject", {"pdu": ADVERTISEMENT})
            self.assertFalse(any(d == 3 for d, k, p in peer.seen))
        finally: peer.close()

    def test_missing_raw_command_never_arms_radio(self):
        peer = Peer(commands=(1 << 1) | (1 << 18) | (1 << 19))
        try:
            with self.assertRaisesRegex(RuntimeError, "required BLE injection"):
                self.operation(peer, "inject", {"pdu": ADVERTISEMENT})
            self.assertEqual(peer.sent_packets, [])
        finally: peer.close()

    def test_raw_transmission_uses_requested_channel_and_does_not_claim_reception(self):
        peer = Peer()
        try:
            _, events = self.operation(peer, "inject", {"pdu": ADVERTISEMENT, "channel": 39})
            self.assertEqual(len(peer.sent_packets), 1)
            self.assertEqual(ble.pb_value(peer.sent_packets[0], 2), 39)
            self.assertEqual(ble.pb_value(peer.sent_packets[0], 3), 0x8e89bed6)
            self.assertEqual(ble.pb_value(peer.sent_packets[0], 4, b""), bytes.fromhex(ADVERTISEMENT))
            progress = next(e for e in events if e.get("status") == "running")
            self.assertEqual(progress["accepted"], 1); self.assertEqual(progress["confirmed"], 0)
            self.assertFalse(progress["over_air_delivery_verified"])
            self.assertTrue(events[-1]["cleanup_confirmed"])
            self.assertEqual(termios.tcgetattr(peer.slave), peer.original)
        finally: peer.close()

    def test_both_connection_directions_wait_for_matching_firmware_report(self):
        for mode, direction in (("peripheral", 3), ("central", 4)):
            peer = Peer()
            try:
                _, events = self.operation(peer, "inject", self.connection(mode))
                self.assertEqual(ble.pb_value(peer.sent_packets[0], 1), direction)
                self.assertTrue(any(e.get("confirmed") == 1 for e in events))
                self.assertTrue(events[-1]["cleanup_confirmed"])
            finally: peer.close()

    def test_passive_whad_scan_keeps_startup_advertisement_and_never_injects(self):
        peer = Peer(advertise=True); events = []; deadline = time.monotonic() + 1
        def cancelled(): return any(e.get("type") == "ble_device" for e in events) or time.monotonic() > deadline
        try:
            self.operation(peer, "scan", emit=events.append, cancelled=cancelled)
            self.assertTrue(any(e.get("name") == "NRS-LAB" for e in events))
            self.assertEqual(peer.sent_packets, [])
            self.assertEqual([k for d, k, p in peer.seen if d == 3], [19, 2, 18, 19])
        finally: peer.close()

    def test_cancel_after_first_packet_stops_remaining_transmissions(self):
        peer = Peer(); stopped = [False]; events = []
        def emit(row):
            events.append(row)
            if row.get("accepted") == 1: stopped[0] = True
        try:
            with self.assertRaises(ble.Stopped):
                self.operation(peer, "inject", {"pdu": ADVERTISEMENT, "count": 20}, emit, lambda: stopped[0])
            self.assertEqual(len(peer.sent_packets), 1)
            self.assertTrue(events[-1]["cleanup_confirmed"])
            self.assertEqual(peer.stop_count, 2)
        finally: peer.close()

    def test_failed_stop_is_reported_and_serial_is_still_closed(self):
        peer = Peer(stop_failure=True); events = []
        try:
            with self.assertRaisesRegex(RuntimeError, "rejected BLE command"):
                self.operation(peer, "inject", {"pdu": ADVERTISEMENT}, events.append)
            self.assertFalse(events[-1]["cleanup_confirmed"])
            self.assertEqual(termios.tcgetattr(peer.slave), peer.original)
        finally: peer.close()

    def test_replacement_before_open_sends_nothing(self):
        with tempfile.TemporaryDirectory() as directory, self.assertRaisesRegex(RuntimeError, "removed or replaced"):
            ble.whad_operation(SELECTED, "inject", lambda: False, lambda row: None, {"pdu": ADVERTISEMENT},
                serial_factory=lambda name: self.fail("Replacement was opened"), discover=lambda: [dict(SELECTED, token="b" * 64)], lock_directory=Path(directory))

    def test_cancel_before_open_sends_nothing(self):
        with tempfile.TemporaryDirectory() as directory, self.assertRaises(ble.Stopped):
            ble.whad_operation(SELECTED, "inject", lambda: True, lambda row: None, {"pdu": ADVERTISEMENT},
                serial_factory=lambda name: self.fail("Cancelled operation was opened"), discover=lambda: [SELECTED], lock_directory=Path(directory))

    def test_whad_advertisement_metadata_and_bad_crc(self):
        pdu = bytes.fromhex(ADVERTISEMENT)
        payload = integer(2, 37) + integer(3, (1 << 64) - 55) + integer(6, 1) + integer(7, 0x8e89bed6) + blob(8, pdu)
        row = ble.parse_whad_advertising(payload)[0]
        self.assertEqual(row["name"], "NRS-LAB"); self.assertEqual(row["rssi"], -55)
        self.assertEqual(row["address_type"], 1)
        bad = integer(2, 37) + integer(6, 0) + integer(7, 0x8e89bed6) + blob(8, pdu)
        self.assertEqual(ble.parse_whad_advertising(bad), [])


if __name__ == "__main__": unittest.main()
