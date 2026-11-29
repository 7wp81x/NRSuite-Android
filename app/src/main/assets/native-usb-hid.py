"""Write validated keyboard reports to an already configured NetHunter HID endpoint."""
import json
import os
import select
import signal
import sys
import time

running=True


def main():
    global running
    config=json.loads(sys.stdin.readline(262145))
    signal.signal(signal.SIGTERM,lambda *_:globals().__setitem__("running",False))
    signal.signal(signal.SIGINT,lambda *_:globals().__setitem__("running",False))
    pid=int(config["pid"]);start=str(config["start"])
    def alive():
        if not running:
            return False
        try:
            with open(f"/proc/{pid}/stat") as info:
                current=info.read().rsplit(") ",1)[1].split()[19]
            if current!=start:
                return False
        except (OSError,IndexError):
            return False
        readable,_,_=select.select([sys.stdin],[],[],0)
        if readable:
            # Any extra input or closed stdin is an explicit stop request.
            return False
        return True
    def pause(seconds):
        end=time.monotonic()+seconds
        while time.monotonic()<end:
            if not alive():
                raise InterruptedError("Native USB HID stopped")
            time.sleep(min(.01,max(0,end-time.monotonic())))
    fd=os.open("/dev/hidg0",os.O_WRONLY|os.O_NONBLOCK)
    sent=0
    def write(data,stoppable=True):
        end=time.monotonic()+2
        while True:
            if stoppable and not alive():
                raise InterruptedError("Native USB HID stopped")
            try:
                if os.write(fd,data)!=8:
                    raise OSError("Partial HID report")
                return
            except BlockingIOError:
                if time.monotonic()>=end:
                    raise TimeoutError("USB HID host is not accepting keyboard reports")
                select.select([],[fd],[],.02)
    try:
        for step in config["steps"]:
            if not alive():
                raise InterruptedError("Native USB HID stopped")
            keys=bytes(step["report"])
            if len(keys)!=8:
                raise ValueError("Invalid HID report")
            if any(keys):
                write(keys);sent+=1;pause(.01);write(bytes(8))
            pause(int(step["delay"])/1000)
        print(json.dumps(dict(ok=True,reports=sent)),flush=True)
    finally:
        try:
            write(bytes(8),False)
        except OSError:
            pass
        os.close(fd)


if __name__=="__main__":
    try:
        main()
    except Exception as exc:
        print(json.dumps(dict(ok=False,msg=str(exc))),flush=True)
        raise SystemExit(1)
