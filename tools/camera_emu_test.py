#!/usr/bin/env python3
"""Drive the emulator through Take photo and capture a still."""
import os
import re
import subprocess
import sys
import time
from pathlib import Path

ADB = os.path.expandvars(r"%LOCALAPPDATA%\Android\Sdk\platform-tools\adb.exe")
PKG = "com.example.reclaim"
DUMP = Path(os.environ.get("TEMP", ".")) / "reclaim_uidump.xml"
SHOT_DIR = Path(os.environ.get("TEMP", "."))


def adb(*args, check=True):
    cmd = [ADB, *args]
    return subprocess.run(cmd, check=check, capture_output=True)


def adb_shell(*args, check=True):
    return adb("shell", *args, check=check)


def dump_ui():
    adb_shell("uiautomator", "dump", "/sdcard/d.xml")
    pulled = adb("exec-out", "cat", "/sdcard/d.xml")
    DUMP.write_bytes(pulled.stdout)
    return pulled.stdout.decode("utf-8", errors="ignore")


def bounds_for(dump: str, needle: str):
    # Match a node that contains needle (id= or text=) then its bounds.
    for node in dump.split("<node "):
        if needle not in node:
            continue
        m = re.search(r'bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"', node)
        if m:
            x1, y1, x2, y2 = map(int, m.groups())
            return (x1 + x2) // 2, (y1 + y2) // 2
    return None


def tap_needle(dump: str, needle: str, label: str):
    xy = bounds_for(dump, needle)
    if not xy:
        print(f"FAIL: could not find {label}: {needle}")
        texts = sorted(set(re.findall(r'text="([^"]+)"', dump)))
        print("visible texts:", texts)
        ids = sorted(set(re.findall(r'resource-id="([^"]+)"', dump)))
        print("visible ids:", ids)
        return False
    print(f"tap {label} @ {xy[0]},{xy[1]}")
    adb_shell("input", "tap", str(xy[0]), str(xy[1]))
    time.sleep(2)
    return True


def screenshot(name: str):
    path = SHOT_DIR / name
    data = adb("exec-out", "screencap", "-p").stdout
    path.write_bytes(data)
    print(f"screenshot {path} ({len(data)} bytes)")
    return path


def focus():
    out = adb_shell("dumpsys", "window").stdout.decode("utf-8", errors="ignore")
    m = re.search(r"mCurrentFocus=Window\{[^ ]+ u0 ([^}]+)", out)
    return m.group(1).strip() if m else "?"


def main():
    adb_shell("pm", "grant", PKG, "android.permission.CAMERA", check=False)
    adb_shell("am", "force-stop", PKG)
    time.sleep(1)
    adb_shell("am", "start", "-n", f"{PKG}/.MainActivity")
    time.sleep(6)

    dump = dump_ui()
    if not tap_needle(dump, 'text="Report Lost"', "Report Lost"):
        return 1

    dump = dump_ui()
    if not tap_needle(dump, 'resource-id="com.example.reclaim:id/form_add_photo"', "Add photo"):
        # fallback to text
        if not tap_needle(dump, 'text="Add photo"', "Add photo text"):
            return 1

    dump = dump_ui()
    if not tap_needle(dump, 'text="Take photo"', "Take photo"):
        return 1

    time.sleep(3)
    print("focus after take photo:", focus())
    dump = dump_ui()
    screenshot("reclaim_camera_preview.png")

    if "camera_unavailable" in dump.lower() or "Camera unavailable" in dump:
        print("FAIL: camera unavailable dialog")
        return 1
    if not tap_needle(dump, 'resource-id="com.example.reclaim:id/camera_shutter"', "shutter"):
        return 1

    time.sleep(4)
    dump = dump_ui()
    screenshot("reclaim_camera_captured.png")
    print("focus after capture:", focus())

    if tap_needle(dump, 'resource-id="com.example.reclaim:id/camera_use"', "Use photo"):
        time.sleep(2)
        dump = dump_ui()
        screenshot("reclaim_form_after_photo.png")
        if 'resource-id="com.example.reclaim:id/form_photo_preview"' in dump:
            print("PASS: photo returned to report form")
        else:
            print("WARN: did not see form_photo_preview id")
            texts = sorted(set(re.findall(r'text="([^"]+)"', dump)))
            print("texts:", texts)

    # Look for compressed files
    listing = adb_shell("run-as", PKG, "ls", "files/pending_photos", check=False)
    print("pending_photos:", listing.stdout.decode("utf-8", errors="ignore"))
    log = adb("logcat", "-d", "-s", "CameraActivity:E", "CameraX:E", "AndroidRuntime:E")
    err = log.stdout.decode("utf-8", errors="ignore")
    if "AndroidRuntime" in err and "FATAL" in err:
        print("FAIL: crash in logcat")
        print(err[-2000:])
        return 1
    if "CameraActivity" in focus() or "camera_use" in dump or "form_photo_preview" in dump:
        print("PASS: camera flow reached capture/confirm")
        return 0
    print("INCONCLUSIVE")
    return 2


if __name__ == "__main__":
    sys.exit(main())
