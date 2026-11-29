"""Simulated descriptor writes only. Tests never open a real HID device."""
import sys
sys.dont_write_bytecode=True
import importlib.util
import io
import json
from pathlib import Path
import unittest
from unittest.mock import patch

spec=importlib.util.spec_from_file_location("native_usb_hid",Path(__file__).resolve().parents[2] / "app/src/main/assets/native-usb-hid.py")
hid=importlib.util.module_from_spec(spec)
spec.loader.exec_module(hid)


class HidTests(unittest.TestCase):
    def execute(self,steps,stop=False):
        data=io.StringIO(json.dumps(dict(pid=123,start="77",steps=steps))+"\n")
        writes=[]
        stat="123 (fixture) "+" ".join(["0"]*19+["77"])
        hid.running=True
        with patch.object(hid.sys,"stdin",data),patch.object(hid.sys,"stdout",io.StringIO()), \
             patch.object(hid.os,"O_NONBLOCK",2048,create=True),patch.object(hid.signal,"signal"), \
             patch.object(hid.os,"open",return_value=42),patch.object(hid.os,"close"), \
             patch.object(hid.os,"write",side_effect=lambda fd,body:writes.append(body) or len(body)), \
             patch("builtins.open",side_effect=lambda *_:io.StringIO(stat)), \
             patch.object(hid.select,"select",side_effect=lambda *_:([data],[],[]) if stop else ([],[],[])):
            try:
                hid.main()
            except (InterruptedError,ValueError):
                pass
        return writes
    def test_keyboard_press_always_has_release(self):
        report=[0,0,4,0,0,0,0,0]
        writes=self.execute([dict(report=report,delay=0)])
        self.assertEqual(bytes(report),writes[0])
        self.assertEqual(bytes(8),writes[-1])
    def test_stop_before_start_sends_only_release(self):
        writes=self.execute([dict(report=[1,0,4,0,0,0,0,0],delay=0)],stop=True)
        self.assertEqual([bytes(8)],writes)
    def test_malformed_report_never_sends_a_key(self):
        self.assertEqual([bytes(8)],self.execute([dict(report=[4],delay=0)]))


if __name__=="__main__":
    unittest.main()
