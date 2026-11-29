"""Owned hostapd/DHCP/HTTP portal. No iptables, forwarding, or shared-service changes."""
import base64
import http.server
import ipaddress
import json
import os
from pathlib import Path
import signal
import subprocess
import sys
import threading
import time
import urllib.parse

running = True
output_lock = threading.Lock()


def emit(kind, **fields):
    with output_lock:
        print(json.dumps(dict(type=kind, **fields)), flush=True)


def handler(html_path, notice, event=emit):
    class Portal(http.server.BaseHTTPRequestHandler):
        timeout = 3
        def log_message(self, *_):
            pass
        def respond(self, body, status=200):
            self.send_response(status)
            self.send_header("Content-Type", "text/html; charset=utf-8")
            self.send_header("Content-Length", str(len(body)))
            self.send_header("Cache-Control", "no-store")
            self.end_headers()
            self.wfile.write(body)
        def observed(self, kind):
            event("portal_client_seen", ip=self.client_address[0], mac="unknown",
                  user_agent=self.headers.get("User-Agent", "")[:256], request_type=kind)
        def do_GET(self):
            self.observed("GET")
            event("portal_viewed", client_ip=self.client_address[0])
            data=html_path.read_bytes() if html_path.is_file() else b"<p>NRSuite portal is loading.</p>"
            if notice:
                data=b"<aside>Local NRSuite test portal. No Internet access.</aside>"+data
            self.respond(data)
        def do_POST(self):
            self.observed("POST")
            try:
                length=int(self.headers.get("Content-Length", "0"))
                if length<0 or length>2048:
                    self.respond(b"Request too large",413)
                    return
                data=self.rfile.read(length)
                content=self.headers.get("Content-Type", "").split(";")[0]
                if content=="application/json":
                    raw=json.loads(data)
                    if not isinstance(raw,dict):
                        raise ValueError("Expected form object")
                    fields={str(k)[:64]:str(v)[:256] for k,v in list(raw.items())[:12]}
                elif content=="application/x-www-form-urlencoded":
                    fields={k[:64]:v[-1][:256] for k,v in list(urllib.parse.parse_qs(data.decode("utf-8"),keep_blank_values=True,max_num_fields=12).items())}
                else:
                    self.respond(b"Use a URL-encoded or JSON form",415)
                    return
                # Data is sent only to the owning app session, never written to disk/logs here.
                while len(json.dumps(fields).encode("utf-8"))>2400:
                    fields.pop(next(reversed(fields)))
                event("captive_data", ip=self.client_address[0], user_agent=self.headers.get("User-Agent", "")[:128],data=fields)
                self.respond(b"<p>Submission received by the local test application.</p>")
            except (ValueError,UnicodeError):
                self.respond(b"Invalid form",400)
    return Portal


class OwnedServer(http.server.ThreadingHTTPServer):
    daemon_threads=True
    request_queue_size=8
    def __init__(self,*args,**kwargs):
        self.slots=threading.BoundedSemaphore(8)
        super().__init__(*args,**kwargs)
    def process_request(self,request,address):
        if not self.slots.acquire(blocking=False):
            self.shutdown_request(request)
            return
        try:
            super().process_request(request,address)
        except BaseException:
            self.slots.release()
            raise
    def process_request_thread(self,request,address):
        try:
            super().process_request_thread(request,address)
        finally:
            self.slots.release()


def hostapd_config(config,iface):
    ssid=bytes.fromhex(config["ssid_hex"])
    channel=int(config["channel"])
    if not 1<=len(ssid)<=32 or not 1<=channel<=196 or not iface.replace("_","").isalnum():
        raise ValueError("Invalid AP configuration")
    lines=[f"interface={iface}","driver=nl80211",f"ssid2={ssid.hex()}",
           "hw_mode="+("g" if channel<=14 else "a"),f"channel={channel}","auth_algs=1","wpa=0","ignore_broadcast_ssid=0"]
    bssid=config.get("bssid", "")
    if bssid:
        raw=bytes.fromhex(bssid.replace(":",""))
        if len(raw)!=6 or raw[0]&1:
            raise ValueError("Invalid unicast AP BSSID")
        lines.append("bssid="+bssid)
    return "\n".join(lines)+"\n"


def main():
    config=json.loads(base64.b64decode(sys.argv[1],validate=True))
    iface=sys.argv[2]
    directory=Path(sys.argv[3])
    if directory.parent!=Path("/tmp") or not directory.name.startswith("nrsuite-portal-"):
        raise ValueError("Invalid owned portal directory")
    address=str(ipaddress.IPv4Address("192.168.77.1"))
    conf=directory/"hostapd.conf"
    conf.write_text(hostapd_config(config,iface))
    signal.signal(signal.SIGTERM, lambda *_: globals().__setitem__("running",False))
    signal.signal(signal.SIGINT, lambda *_: globals().__setitem__("running",False))
    children=[];server=None;address_added=False
    try:
        subprocess.run(["/usr/sbin/ip","address","add",address+"/24","dev",iface],check=True,stdout=subprocess.DEVNULL,stderr=subprocess.DEVNULL)
        address_added=True
        hostapd=subprocess.Popen(["/usr/sbin/hostapd",str(conf)],stdout=subprocess.DEVNULL,stderr=subprocess.DEVNULL)
        children.append(hostapd)
        dns=["/usr/sbin/dnsmasq","--keep-in-foreground","--conf-file=/dev/null",f"--interface={iface}","--bind-interfaces",
             f"--listen-address={address}","--dhcp-range=192.168.77.20,192.168.77.100,255.255.255.0,10m",
             f"--dhcp-option=3,{address}",f"--dhcp-option=6,{address}",f"--dhcp-leasefile={directory/'leases'}","--no-resolv","--no-hosts"]
        if config.get("dns_hijack",True):
            dns.append(f"--address=/#/{address}")
        dhcp=subprocess.Popen(dns,stdout=subprocess.DEVNULL,stderr=subprocess.DEVNULL)
        children.append(dhcp)
        server=OwnedServer((address,80),handler(directory/"portal.html",config.get("show_notice",True)))
        server.daemon_threads=True
        thread=threading.Thread(target=server.serve_forever,daemon=True)
        thread.start()
        time.sleep(.75)
        if any(child.poll() is not None for child in children):
            raise RuntimeError("hostapd or DHCP/DNS failed. Check AP driver support and port availability.")
        emit("native_portal_ready",url=f"http://{address}/")
        while running:
            if any(child.poll() is not None for child in children):
                raise RuntimeError("An owned AP service exited")
            time.sleep(.1)
    finally:
        if server:
            server.shutdown();server.server_close()
        for child in reversed(children):
            if child.poll() is None:
                child.terminate()
            try:
                child.wait(timeout=1)
            except subprocess.TimeoutExpired:
                child.kill();child.wait(timeout=1)
        if address_added:
            subprocess.run(["/usr/sbin/ip","address","del",address+"/24","dev",iface],stdout=subprocess.DEVNULL,stderr=subprocess.DEVNULL)
        for name in ("hostapd.conf","leases","portal.html","portal.html.next"):
            try:
                (directory/name).unlink(missing_ok=True)
            except OSError:
                pass
        try:
            directory.rmdir()
        except OSError:
            pass


if __name__=="__main__":
    try:
        main()
    except Exception as exc:
        emit("native_portal_error",msg=str(exc))
        raise SystemExit(1)
