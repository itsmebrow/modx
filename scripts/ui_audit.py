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

def visible_labels(root):
    if root is None:
        return []
    return [v for n in root.iter("node") for v in
            (n.get("text",""), n.get("content-desc","")) if v]

def has_label(root, label):
    return any(label.casefold() in x.casefold() for x in visible_labels(root))

def open_search_result():
    """Select the first visible, labelled result only after the results heading exists."""
    root, _ = ui()
    if not has_label(root, "Search results"):
        return False
    nodes = list(root.iter("node"))
    heading = next((n for n in nodes if "search results" in n.get("text","").casefold()), None)
    hp = center(heading) if heading is not None else None
    if not hp:
        return False
    parents = {child: parent for parent in root.iter() for child in parent}
    candidates = {}
    for node in nodes:
        label = (node.get("content-desc") or node.get("text") or "").strip()
        if not label or node.get("package") != PACKAGE:
            continue
        if label.casefold() in {"search", "clear search", "search results", "home", "downloads", "my list", "profile"}:
            continue
        target = node
        while target.get("clickable") != "true" and target in parents:
            target = parents[target]
        if target.get("clickable") != "true" or target.get("enabled") == "false":
            continue
        pt = center(target)
        bounds = re.findall(r"\d+", target.get("bounds", ""))
        if not pt or len(bounds) != 4:
            continue
        a,b,c,d = map(int,bounds)
        # Poster grid tiles have a tall, narrow footprint below the heading.
        if b <= hp[1] or c-a > width*.48 or d-b < height*.07 or d-b < (c-a)*.85:
            continue
        candidates[(a,b,c,d)] = pt
    if not candidates:
        return False
    _,pt = min(candidates.items(),key=lambda pair:(pair[0][1],pair[0][0]))
    adb("shell","input","tap",*pt)
    time.sleep(6)
    return True

def popup_audit(name, trigger, heading):
    if not tap_label(trigger,wait=5):
        event(name,"NOT_REACHED","control not visible or exposed")
        return
    root = capture(name)
    if not has_label(root,heading):
        event(name,"UNVERIFIED","expected popup heading not found")
        return
    labels = visible_labels(root)
    empty = any("no playable quality" in t.casefold() or "no additional audio source" in t.casefold() or "no external subtitles" in t.casefold() for t in labels)
    loading = any("loading available options" in t.casefold() for t in labels)
    if loading:
        time.sleep(8)
        root = capture(name+"_after_wait")
        labels = visible_labels(root)
        empty = any("no playable quality" in t.casefold() or "no additional audio source" in t.casefold() or "no external subtitles" in t.casefold() for t in labels)
        loading = any("loading available options" in t.casefold() for t in labels)
    event(name,"EMPTY_OPTIONS" if empty else "LOADING" if loading else "POPUP_VISIBLE",
          "no choices reported" if empty else "still loading" if loading else "heading verified; review screenshot for actual choices")
    if not tap_label("Close",wait=3):
        adb("shell","input","keyevent","4")
        time.sleep(1)

def audit_details():
    if not open_search_result():
        event("Details and player","NOT_REACHED","no labelled visible poster result")
        return
    root = capture("15_details")
    if not (has_label(root,"Info") and (has_label(root,"Download") or has_label(root,"Wishlist") or has_label(root,"Saved"))):
        event("Details","UNVERIFIED","details controls not confirmed")
        return
    event("Details","VISIBLE","info and action controls found")
    if tap_label("Info",wait=4):
        capture("16_details_info")
        tap_label("Close",wait=4)
    for name,trigger,heading in (
        ("17_player_quality","Quality","Select quality"),
        ("18_player_audio","Audio language","Select language"),
        ("19_player_subtitle","Subtitles","Select subtitle"),
    ):
        popup_audit(name,trigger,heading)
    if tap_label("Download","download_movie_button",wait=4):
        time.sleep(4)
        root=capture("20_download_popup")
        if has_label(root,"Choose Quality") or has_label(root,"Quality"):
            event("Download options","VISIBLE","quality control visible; no download submitted")
        else:
            event("Download options","UNVERIFIED","quality control not confirmed")
        # Never confirm a download or select paid/protected options.
        tap_label("Close",wait=4)
    else:
        event("Download options","NOT_REACHED","download control unavailable")
    event("Playback","NOT_TESTED","no authorized deterministic media fixture; controls only")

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
            stop_record()
            start_record("03-details-popups")
            audit_details()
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
