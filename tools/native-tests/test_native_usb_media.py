"""Drive-attribute fixtures only. No USB functions or actual backing images are used."""
from pathlib import Path
import os
import shutil
import subprocess
import tempfile
import time
import unittest

SCRIPT=Path(__file__).resolve().parents[2] / "app/src/main/assets/native-usb-media.sh"
SHELL=Path("C:/Program Files/Git/bin/bash.exe") if os.name=="nt" else shutil.which("sh")


@unittest.skipUnless(SHELL and Path(SHELL).is_file(),"A POSIX shell is needed for owned-file fixtures")
class MediaTests(unittest.TestCase):
    def fixture(self,action,initial=""):
        with tempfile.TemporaryDirectory(prefix="native-media-") as temp:
            root=Path(temp).resolve()
            self.assertEqual(Path(tempfile.gettempdir()).resolve(),root.parent)
            lun=root/"lun";lun.mkdir()
            (lun/"file").write_text(initial)
            (lun/"ro").write_text("0")
            image=root/"owned image.img";image.write_bytes(b"fixture"*100)
            stop=root/"stop";done=root/"done";ready=root/"ready";owner=root/"owner.stat"
            owner.write_text("123 (fixture owner) "+" ".join(["0"]*19+["77"]))
            proc=subprocess.Popen([str(SHELL),SCRIPT.as_posix(),lun.as_posix(),image.as_posix(),stop.as_posix(),done.as_posix(),ready.as_posix(),owner.as_posix(),"77","0"],stdout=subprocess.PIPE,stderr=subprocess.PIPE)
            try:
                until=time.monotonic()+5
                while not ready.exists() and proc.poll() is None and time.monotonic()<until:
                    time.sleep(.02)
                if not initial:
                    self.assertTrue(ready.exists(),"Supervisor did not prepare fixture")
                    self.assertEqual(image.as_posix(),(lun/"file").read_text().strip())
                    self.assertEqual("1",(lun/"ro").read_text().strip())
                action(root,lun,stop,owner)
                output,error=proc.communicate(timeout=5)
                self.assertTrue(done.exists(),error.decode(errors="replace"))
                return (lun/"file").read_text().strip(),(lun/"ro").read_text().strip(),done.read_text().strip(),image.exists()
            finally:
                if proc.poll() is None:
                    proc.terminate();proc.communicate(timeout=5)
    def test_stop_detaches_only_owned_copy_and_restores_read_only_setting(self):
        self.assertEqual(("","0","detached",False),self.fixture(lambda root,lun,stop,owner:stop.touch()))
    def test_external_media_replacement_is_preserved(self):
        result=self.fixture(lambda root,lun,stop,owner:(lun/"file").write_text("/external/other.img"))
        self.assertEqual(("/external/other.img","1","external_change",False),result)
    def test_owner_process_disappearance_detaches_without_app_cleanup(self):
        self.assertEqual(("","0","detached",False),self.fixture(lambda root,lun,stop,owner:owner.unlink()))
    def test_existing_media_is_never_taken_over(self):
        self.assertEqual(("/external/existing.img","0","external_change",False),self.fixture(lambda *_:None,initial="/external/existing.img"))


if __name__=="__main__":
    unittest.main()
