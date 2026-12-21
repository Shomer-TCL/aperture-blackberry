#!/usr/bin/env python3
"""Run one private, synthetic smoke test on the disposable CI emulator."""

import subprocess
import time

SERIAL = "emulator-5554"


def adb(*args, check=True):
    result = subprocess.run(
        ["adb", "-s", SERIAL, *args], text=True, capture_output=True,
        timeout=35, check=False,
    )
    if check and result.returncode:
        raise RuntimeError(f"adb {args!r} failed: {result.stderr.strip()}")
    return result.stdout if result.returncode == 0 else ""


def eventually(label, probe, seconds=40):
    until = time.monotonic() + seconds
    while time.monotonic() < until:
        if value := probe():
            return value
        time.sleep(0.6)
    raise RuntimeError(f"Timed out waiting for {label}")


def active(activity):
    # dumpsys prints activities inside the package in the short form (pkg/.Name).
    short = activity[len(PACKAGE):] if activity.startswith(PACKAGE + ".") else activity
    names = (f"{PACKAGE}/{activity}", f"{PACKAGE}/{short}")
    return any(
        "resumedactivity" in line.lower() and any(name in line for name in names)
        for line in adb("shell", "dumpsys", "activity", "activities").splitlines()
    )


def start(activity):
    result = adb("shell", "am", "start", "-W", "-n", f"{PACKAGE}/{activity}")
    if "Status: ok" not in result:
        raise RuntimeError(f"App launch failed: {result.strip()}")
    try:
        eventually(activity, lambda: active(activity))
    except RuntimeError:
        print("resumed:", [line.strip() for line in adb("shell", "dumpsys", "activity", "activities").splitlines()
                           if "resumedactivity" in line.lower()][:2], flush=True)
        print("screen:", [(n.get("resource-id", "").rsplit("/", 1)[-1], n.get("text", "")[:40])
                          for n in nodes() if n.get("text") or n.get("resource-id")][:30], flush=True)
        raise


def key(code):
    adb("shell", "input", "keyevent", code)


def app_file(name):
    return adb("shell", "run-as", PACKAGE, "cat", f"files/{name}", check=False)


import xml.etree.ElementTree as ET


def nodes():
    path = "/data/local/tmp/shomer-test-ui.xml"
    adb("shell", "rm", "-f", path)
    # Not "uiautomator dump": it waits for an idle screen, which a live preview never gives.
    adb("shell", "CLASSPATH=/data/local/tmp/shomerdump.jar:/system/framework/uiautomator.jar "
        "app_process /system/bin ShomerDump " + path + " 240 320", check=False)
    try:
        return [n.attrib for n in ET.fromstring(
            adb("shell", "cat", path, check=False)).iter("node")]
    except ET.ParseError:
        return []


def visible(text):
    return next((n for n in nodes() if n.get("text") == text), None)


import re

PACKAGE = "com.shomer.camera"
MAIN = "com.shomer.camera.CameraActivity"


def images():
    result = adb(
        "shell", "content", "query", "--uri", "content://media/external/images/media",
        "--projection", "_id:_size:owner_package_name:is_pending",
    )
    found = {}
    for line in result.splitlines():
        if f"owner_package_name={PACKAGE}" not in line or "is_pending=0" not in line:
            continue
        identifier = re.search(r"\b_id=(\d+)", line)
        size = re.search(r"\b_size=(\d+)", line)
        if identifier and size and int(size.group(1)) > 0:
            found[int(identifier.group(1))] = int(size.group(1))
    return found


def main():
    # Grant up front what the app asks for on first open; a test device has nobody to tap Allow.
    for permission in ("CAMERA", "RECORD_AUDIO", "ACCESS_FINE_LOCATION", "ACCESS_COARSE_LOCATION"):
        adb("shell", "pm", "grant", PACKAGE, "android.permission." + permission)
    before = images()
    start(MAIN)
    # The shutter view sits in a hidden frame on purpose (OK fires it with performClick()), so
    # it never shows in a screen dump; wait for the PHOTO soft key to read "Capture" instead.
    try:
        eventually("the Capture soft key", lambda: any(
            n.get("resource-id", "").endswith(":id/shomerSoftCenter")
            and n.get("text") == "Capture" for n in nodes()
        ), seconds=70)
    except RuntimeError:
        print("resumed:", [line.strip() for line in adb("shell", "dumpsys", "activity", "activities").splitlines()
                           if "resumedactivity" in line.lower()][:2], flush=True)
        print("screen:", [(n.get("resource-id", "").rsplit("/", 1)[-1], n.get("text", "")[:40], n.get("enabled"))
                          for n in nodes() if n.get("text") or n.get("resource-id")][:30], flush=True)
        raise
    # OK only fires once CameraX has bound and enabled the shutter, which the dump cannot show,
    # so press again if no photo arrives.
    for attempt in range(1, 5):
        key("KEYCODE_DPAD_CENTER")
        try:
            eventually("a new nonempty published Camera photo",
                       lambda: set(images()) - set(before), seconds=20 if attempt < 4 else 45)
            break
        except RuntimeError:
            if attempt == 4:
                raise
            print(f"OK press {attempt} saved no photo yet; pressing again", flush=True)
    print("Camera smoke passed: D-pad shutter saved a nonempty photo to MediaStore.")


if __name__ == "__main__":
    main()
