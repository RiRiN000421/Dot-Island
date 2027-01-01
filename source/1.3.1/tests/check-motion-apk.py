"""Run after assembleDebug with dexdump from Android build-tools on PATH."""
from pathlib import Path
from zipfile import ZipFile
import subprocess,sys,tempfile

def check(apk):
    with ZipFile(apk) as archive, tempfile.TemporaryDirectory() as folder:
        for name in archive.namelist():
            if not name.endswith(".dex"):
                continue
            data=archive.read(name)
            if b'IslandOverlayService$startCameraMotion$layer$' not in data:
                continue
            dex=Path(folder)/"motion.dex"
            dex.write_bytes(data)
            lines=subprocess.check_output(["dexdump","-d",str(dex)],text=True,errors="replace").splitlines()
            for i,line in enumerate(lines):
                if "invoke-static" not in line or "IslandOverlayService;.access$retireOutgoing:" not in line:
                    continue
                callback="\n".join(lines[i+1:i+10])
                if ".getAnimation:()Landroid/view/animation/Animation;" in callback:
                    raise SystemExit("FAIL first frame calls View.getAnimation() instead of the service animator")
                if "access$getIslandAnimator" in callback and "Landroid/animation/ValueAnimator;.start:()V" in callback:
                    print("PASS first frame starts IslandOverlayService's ValueAnimator in "+name)
                    return
    raise SystemExit("FAIL expected first-frame callback not found in debug APK")

check(sys.argv[1])
