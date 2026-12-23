#!/usr/bin/env python3
"""Non-destructive black-box UI smoke test of the actual debug APK."""
import json
import os
import re
import subprocess
import sys
import time
import xml.etree.ElementTree as ET
from pathlib import Path

PACKAGE = "com.simple.cineflix"
ACTIVITY = PACKAGE + "/com.example.MainActivity"
INPUT = Path(sys.argv[1])
OUT = Path(sys.argv[2])
OUT.mkdir(parents=True, exist_ok=True)
events = []
recording = None
record_path = None
failed = False
width, height = 1080, 2400

def adb(*args, timeout=35, check=True):
    p = subprocess.run(["adb", *map(str, args)], capture_output=True, timeout=timeout)
    if check and p.returncode:
        raise RuntimeError("adb " + str(args[0]) + ": " + p.stderr.decode(errors="replace")[:400])
    return p.stdout

def event(name, status, detail=""):
    events.append({"step": name, "status": status, "detail": detail})
    print(f"AUDIT {status}: {name} {detail}", flush=True)

def ui():
    for _ in range(2):
        try:
            adb("shell", "uiautomator", "dump", "/sdcard/cineflix-audit.xml", timeout=22)
            raw = adb("exec-out", "cat", "/sdcard/cineflix-audit.xml")
            return ET.fromstring(raw), raw
        except (ET.ParseError, subprocess.TimeoutExpired, RuntimeError):
            time.sleep(1)
    return None, b""

def foreground():
    data = adb("shell", "dumpsys", "activity", "activities", check=False).decode(errors="replace")
    lines = [x.strip() for x in data.splitlines() if "mResumedActivity" in x or "topResumedActivity" in x]
    return next((x for x in lines if PACKAGE in x), lines[0] if lines else "unknown")

def capture(name):
    time.sleep(1)
    png = adb("exec-out", "screencap", "-p")
    if png.startswith(b"\x89PNG"):
        (OUT / (name + ".png")).write_bytes(png)
    root, raw = ui()
    if raw:
        (OUT / (name + ".xml")).write_bytes(raw)
    labels = []
    if root is not None:
        for node in root.iter("node"):
            label = node.get("text") or node.get("content-desc") or ""
            if label and label not in labels:
                labels.append(label[:100])
    # Do not print account data or all UI text into CI logs.
    event(name, "CAPTURED", f"{len(labels)} visible labels; app foreground={PACKAGE in foreground()}")
    return root

def center(node):
    points = re.findall(r"\d+", node.get("bounds", ""))
    if len(points) != 4:
        return None
    a,b,c,d = map(int, points)
    if c <= a or d <= b or a >= width or b >= height:
        return None
    return (a+c)//2, (b+d)//2

def tap_label(*labels, wait=10, contains=False):
    deadline = time.monotonic() + wait
    names = [x.casefold() for x in labels]
    while True:
        root, _ = ui()
        if root is not None:
            parents = {child: parent for parent in root.iter() for child in parent}
            for node in root.iter("node"):
                values = [(node.get(k) or "").strip().casefold() for k in ("text","content-desc","resource-id")]
                if not any(v and (v == label or (contains and label in v)) for label in names for v in values):
                    continue
                target = node
                while target.get("clickable") != "true" and target in parents:
                    target = parents[target]
                if target.tag != "node" or target.get("clickable") != "true":
                    target = node
                pt = center(target)
                if pt:
                    adb("shell", "input", "tap", *pt)
                    time.sleep(1.4)
                    return True
        if time.monotonic() >= deadline:
            return False
        time.sleep(.7)

def step_tap(name, labels, pause=2):
    if not tap_label(*labels):
        event(name, "NOT_REACHED", "control not exposed or not present")
        return False
    time.sleep(pause)
    capture(name)
    return True

def swipe(x1,y1,x2,y2):
    adb("shell", "input", "swipe", int(width*x1), int(height*y1), int(width*x2), int(height*y2), 500)
    time.sleep(1.2)

def start_record(name):
    global recording, record_path
    record_path = "/sdcard/" + name + ".mp4"
    recording = subprocess.Popen(["adb","shell","screenrecord","--time-limit","170","--bit-rate","2000000",record_path],stdout=subprocess.DEVNULL,stderr=subprocess.DEVNULL)

def stop_record():
    global recording, record_path
    if recording is None:
        return
    try:
        adb("shell", "pkill", "-INT", "screenrecord", check=False)
        recording.wait(timeout=15)
    except (subprocess.TimeoutExpired, RuntimeError):
        recording.terminate()
    try:
        adb("pull", record_path, str(OUT / Path(record_path).name), timeout=30, check=False)
    finally:
        recording = None

def dismiss_entry():
    for _ in range(6):
        if not tap_label("Skip", "Continue as guest", "Not now", "Later", "Close", "Allow", wait=2):
            break
        time.sleep(2)

def run():
    global width,height,failed
    apk = next(INPUT.rglob("*.apk"))
    adb("wait-for-device")
    adb("install", "-r", str(apk), timeout=120)
    event("Install", "PASS", PACKAGE)
    size = adb("shell","wm","size").decode()
    matches = re.findall(r"(\d+)x(\d+)",size)
    if matches:
        width,height=map(int,matches[-1])
    (OUT/"device.txt").write_text(size+adb("shell","wm","density").decode())
    adb("logcat","-c")
    adb("shell","input","keyevent","82")
    adb("shell","am","start","-W","-n",ACTIVITY,timeout=60)
    start_record("01-startup-home")
    time.sleep(8)
    capture("01_launch")
    dismiss_entry()
    time.sleep(8)
    capture("02_after_onboarding")
    if PACKAGE not in foreground():
        raise RuntimeError("CineFlix not in foreground after launch")
    if not tap_label("Home","nav_home",wait=5):
        event("Home","NOT_REACHED","home control unavailable; may be onboarding or update gate")
    else:
        time.sleep(6)
        event("Home","CONTROL_TAPPED")
    capture("03_home")
    swipe(.5,.78,.5,.28)
    capture("04_home_scrolled")
    swipe(.5,.28,.5,.82)
    capture("05_home_restored")
    for name in ("Movie","Series","Anime","Hindi","Bangla"):
        step_tap("category_"+name.lower(),[name],pause=4)
    stop_record()
    start_record("02-navigation-search")
    if step_tap("06_downloads",["Downloads","nav_download"]):
        step_tap("07_download_active",["Active"])
        step_tap("08_download_completed",["Completed"])
    step_tap("09_profile",["Profile","nav_settings"])
    step_tap("10_my_list",["My List","nav_watchlist"])
    step_tap("11_return_home",["Home","nav_home"])
    if step_tap("12_search",["Search"]):
        root,_=ui()
        edit = next((n for n in root.iter("node") if n.get("class","").endswith("EditText")),None) if root is not None else None
        point = center(edit) if edit is not None else None
        if point:
            adb("shell","input","tap",*point)
            term=re.sub(r"[^A-Za-z0-9 ]","",os.environ.get("AUDIT_QUERY","Nature"))[:40] or "Nature"
            adb("shell","input","text",term.replace(" ","%s"))
            time.sleep(5)
            capture("13_search_suggestions")
            adb("shell","input","keyevent","66")
            time.sleep(8)
            capture("14_search_results")
            event("Details and player","NOT_TESTED","no deterministic authorized catalog fixture; inspect screenshots for next selectors")
        else:
            event("Search typing","NOT_REACHED","editable field unavailable")
    stop_record()

try:
    run()
except Exception as e:
    failed=True
    event("Execution","ERROR",str(e)[:400])
finally:
    try:
        stop_record()
        crash = adb("logcat","-d","-b","crash",check=False).decode(errors="replace")
        (OUT/"crash-log.txt").write_text(crash)
        app_crash=bool(re.search(r"Process:\s*"+re.escape(PACKAGE)+r"(?:,|:|\s)",crash))
        event("App crash buffer","FAIL" if app_crash else "PASS","app process crash found" if app_crash else "no app crash found in buffer")
        failed=failed or app_crash
    except Exception as e:
        event("Crash log","ERROR",str(e)[:200])
        failed=True
    (OUT/"report.json").write_text(json.dumps(events,indent=2))
    summary=["# CineFlix UI audit","", "This is a smoke test. Captures and control taps are evidence, not proof of pixel-perfect UI or successful playback.","","| Step | Status | Detail |","| --- | --- | --- |"]
    for e in events:
        summary.append("| "+ " | ".join(str(e[k]).replace("|","/").replace("\n"," ") for k in ("step","status","detail"))+" |")
    (OUT/"summary.md").write_text("\n".join(summary)+"\n")
    print("\n".join(summary),flush=True)
sys.exit(1 if failed else 0)
