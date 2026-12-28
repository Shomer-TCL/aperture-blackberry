#!/usr/bin/env python3
"""Run one private, synthetic smoke test on the disposable CI emulator."""

import subprocess
import sys
import tempfile
import time
from pathlib import Path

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


def camera_image_rows():
    result = adb(
        "shell", "content", "query", "--uri", "content://media/external/images/media",
        "--projection", "_id:_size:owner_package_name:is_pending",
    )
    found = {}
    for line in result.splitlines():
        if f"owner_package_name={PACKAGE}" not in line:
            continue
        identifier = re.search(r"\b_id=(\d+)", line)
        size = re.search(r"\b_size=(\d+)", line)
        pending = re.search(r"\bis_pending=(\d+)", line)
        if identifier:
            found[int(identifier.group(1))] = (
                int(size.group(1)) if size else 0,
                int(pending.group(1)) if pending else -1,
            )
    return found


def images():
    return {identifier: size for identifier, (size, pending) in camera_image_rows().items()
            if pending == 0 and size > 0}


def center_text():
    screen = nodes()
    if not any(n.get("resource-id", "").endswith(":id/shomerModeQr") for n in screen):
        return None
    center = next((n for n in screen if n.get("resource-id", "").endswith(":id/shomerSoftCenter")), None)
    return center.get("text", "") if center is not None else ""


def decode_published(identifier):
    path = f"/data/local/tmp/shomer-synthetic-photo-{identifier}.jpg"
    uri = f"content://media/external/images/media/{identifier}"
    size = images().get(identifier)
    if not size:
        raise RuntimeError(f"Synthetic photo {identifier} is no longer published")
    row = adb("shell", "content", "query", "--uri", uri,
              "--projection", "_id:_size:_data")
    # Direct adb pull of the exact owned MediaStore row avoids text-mode shell
    # redirects/content-command diagnostics masquerading as image bytes.
    media_path = re.search(r"(?:^|, )_data=(/[^\r\n]+)$", row.strip())
    with tempfile.TemporaryDirectory(prefix="shomer-synthetic-") as directory:
        file = Path(directory) / "photo.jpg"

        def exact_jpeg_bytes():
            if not file.is_file() or file.stat().st_size != size:
                return False
            with file.open("rb") as image:
                if image.read(2) != b"\xff\xd8":
                    return False
                image.seek(max(0, size - 4096))
                return b"\xff\xd9" in image.read()

        if media_path and media_path.group(1).startswith(("/storage/", "/sdcard/")):
            adb("pull", media_path.group(1), str(file), check=False)

        if not exact_jpeg_bytes():
            # Some providers hide _data or prevent direct shell reads. Read the
            # exact content URI using binary exec-out, not text decoding or redirection.
            with file.open("wb") as output:
                result = subprocess.run(
                    ["adb", "-s", SERIAL, "exec-out", "content", "read", "--uri", uri],
                    stdout=output, stderr=subprocess.PIPE, timeout=35, check=False,
                )
            if result.returncode or not exact_jpeg_bytes():
                observed = file.stat().st_size
                raise RuntimeError(f"Synthetic photo {identifier}: could not retrieve exact JPEG "
                                   f"bytes; expected {size}, retrieved {observed}, "
                                   f"provider status {result.returncode}")

        try:
            adb("push", str(file), path)
            result = adb("shell", "CLASSPATH=/data/local/tmp/shomerdump.jar:/system/framework/uiautomator.jar "
                         f"app_process /system/bin ShomerDump --decode {path}")
            if not re.search(r"decoded [1-9]\d*x[1-9]\d* sampled [1-9]\d*x[1-9]\d*", result):
                raise RuntimeError(f"Android failed to decode synthetic photo {identifier}")
        finally:
            adb("shell", "rm", "-f", path)


def assert_burst():
    # The initial smoke capture has exercised and warmed the real CameraX hardware path.
    # All three releases are injected in a single adb shell command: deliberately no wait
    # for UI, capture callback, filesystem publication, or per-press adb round trip.
    eventually("ready capture after warmup", lambda: center_text() == "Capture")
    time.sleep(1.5)
    baseline_rows = camera_image_rows()
    started = time.monotonic()
    adb("shell", "input", "keyevent", *["KEYCODE_DPAD_CENTER"] * 3)
    if time.monotonic() - started >= 5:
        raise RuntimeError("Synthetic burst injection stalled; not a valid rapid-capture test")
    eventually("responsive post-burst Camera screen",
               lambda: center_text() in ("Capture", "Wait"), seconds=10)
    published = eventually("three nonempty burst photos", lambda: (
        new if len(new := set(images()) - set(baseline_rows)) >= 3 else None), seconds=60)
    eventually("ready capture after burst", lambda: center_text() == "Capture", seconds=30)
    time.sleep(2)
    actual = set(camera_image_rows()) - set(baseline_rows)
    if len(actual) != 3 or actual != published:
        raise RuntimeError(f"Expected three exact burst rows, found {sorted(actual)}")
    for identifier in sorted(actual):
        decode_published(identifier)
    if not active(MAIN):
        raise RuntimeError("Camera did not remain responsive after burst")
    print("Rapid burst passed: three exact published and Android-decodable photos.", flush=True)


def assert_explicit_qr_navigation():
    # The existing emulator camera provides a synthetic moving scene, not an injected QR.
    # This covers actual mode navigation and shutter behavior, not positive barcode decode.
    baseline = camera_image_rows()
    key("KEYCODE_DPAD_LEFT")  # Photo -> QR
    eventually("QR mode without a shutter/action", lambda: center_text() == "")
    key("KEYCODE_DPAD_CENTER")  # no code in the emulated camera scene
    time.sleep(1.5)
    if not active(MAIN) or center_text() != "" or camera_image_rows() != baseline:
        raise RuntimeError("QR mode without a code performed an unexpected capture/action")
    key("KEYCODE_DPAD_RIGHT")  # QR -> Photo
    eventually("Photo mode restored with Capture, not a QR action", lambda: center_text() == "Capture")
    if camera_image_rows() != baseline:
        raise RuntimeError("Mode transition unexpectedly saved a photo")
    key("KEYCODE_DPAD_CENTER")
    identifier = eventually("one photo after leaving QR mode", lambda: next(
        iter(set(images()) - set(baseline)), None), seconds=40)
    time.sleep(1.5)
    if set(camera_image_rows()) - set(baseline) != {identifier}:
        raise RuntimeError("Post-QR photo was duplicated or incomplete")
    decode_published(identifier)
    print("Explicit QR navigation passed; no-code OK did not capture, Photo resumed.", flush=True)


def main():
    group = sys.argv[1] if len(sys.argv) == 2 else "all"
    if group not in ("all", "rapid-capture", "qr-transition") or len(sys.argv) > 2:
        raise SystemExit("Use all, rapid-capture, or qr-transition")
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
    if group in ("all", "rapid-capture"):
        assert_burst()
    if group in ("all", "qr-transition"):
        assert_explicit_qr_navigation()


if __name__ == "__main__":
    main()
