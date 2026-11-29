"""Local-only portal tests. No Wi-Fi interface, root service, DHCP or DNS is started."""
import sys
sys.dont_write_bytecode=True
import importlib.util
from pathlib import Path
import tempfile
import threading
import unittest
import urllib.request
import urllib.error

spec=importlib.util.spec_from_file_location("native_portal",Path(__file__).resolve().parents[2] / "app/src/main/assets/native-portal.py")
portal=importlib.util.module_from_spec(spec)
spec.loader.exec_module(portal)


class PortalTests(unittest.TestCase):
    def test_hostapd_values_cannot_inject_config_lines(self):
        config={"ssid_hex":"lab\nchannel=13".encode().hex(),"channel":6}
        conf=portal.hostapd_config(config,"wlan0")
        self.assertNotIn("ssid=lab",conf)
        self.assertEqual(1,conf.count("channel="))
        with self.assertRaises(ValueError):
            portal.hostapd_config(config,"wlan0\nother")
        with self.assertRaises(ValueError):
            portal.hostapd_config(dict(config,bssid="ff:ff:ff:ff:ff:ff"),"wlan0")

    def test_loopback_http_serves_only_owned_html_and_parses_fixture_form(self):
        rows=[]
        with tempfile.TemporaryDirectory() as temp:
            html=Path(temp)/"portal.html"
            html.write_text("<p>Local fixture</p>")
            server=portal.OwnedServer(("127.0.0.1",0),portal.handler(html,True,lambda kind,**fields: rows.append((kind,fields))))
            thread=threading.Thread(target=server.serve_forever,daemon=True);thread.start()
            base=f"http://127.0.0.1:{server.server_port}"
            try:
                self.assertIn(b"Local fixture",urllib.request.urlopen(base+"/../../other").read())
                self.assertEqual(200,urllib.request.urlopen(urllib.request.Request(base+"/form",data=b"fixture=demo")).status)
                self.assertEqual({"fixture":"demo"},next(fields["data"] for kind,fields in rows if kind=="captive_data"))
                with self.assertRaises(urllib.error.HTTPError) as error:
                    urllib.request.urlopen(urllib.request.Request(base,data=b"x"*2049))
                self.assertEqual(413,error.exception.code)
                error.exception.close()
            finally:
                server.shutdown();server.server_close();thread.join(timeout=2)


if __name__=="__main__":
    unittest.main()
