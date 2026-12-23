#!/usr/bin/env python3
"""Non-destructive black-box UI smoke test of the actual debug APK."""
import json
import os
import re
import subprocess
import socket
import ssl
import struct
import urllib.request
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
    return lines[0] if lines else "unknown"

def capture(name):
    global width,height
    time.sleep(1)
    png = adb("exec-out", "screencap", "-p")
    if png.startswith(b"\x89PNG") and len(png) >= 24:
        width,height = struct.unpack(">II",png[16:24])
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
    event("Online playback","NOT_TESTED","no authorized deterministic online media fixture; controls only")

def audit_category(name):
    if step_tap("category_"+name.lower(),[name],pause=4):
        return
    # The category bar scrolls horizontally. Find its actual row from the UI tree.
    root,_=ui()
    if root is None:
        return
    nodes=[n for n in root.iter("node") if (n.get("text") or "").strip() in ("Movie","Indian","Asian","Anime","Western","Series","Animation","Home")]
    coords=[center(n) for n in nodes if center(n) and center(n)[1]<height*.32]
    if not coords:
        return
    y=sorted(p[1] for p in coords)[len(coords)//2]/height
    for attempt in range(2):
        swipe(.87,y,.22,y)
        if tap_label(name,wait=3):
            time.sleep(3)
            capture("category_"+name.lower()+"_after_horizontal_scroll")
            event("Category "+name,"CONTROL_TAPPED","visible after horizontal scroll")
            return
    event("Category "+name,"NOT_REACHED","not found after horizontal scroll; check actual catalog configuration")

def network_diagnostics():
    """Test ordinary internet reachability and categorize app errors without collecting credentials."""
    data={}
    try:
        data["host_dns"]="OK" if socket.getaddrinfo("example.com",443) else "NO_ADDRESS"
    except Exception as e:
        data["host_dns"]=type(e).__name__
    try:
        with urllib.request.urlopen("https://example.com/",timeout=10,context=ssl.create_default_context()) as resp:
            data["host_https_status"]=resp.status
    except Exception as e:
        data["host_https_status"]=type(e).__name__
    for key,args in (
        ("android_clock",("date","-u")),
        ("airplane_mode",("settings","get","global","airplane_mode_on")),
        ("private_dns_mode",("settings","get","global","private_dns_mode")),
    ):
        try:
            data[key]=adb("shell",*args,timeout=10).decode(errors="replace").strip()[:100]
        except Exception as e:
            data[key]=type(e).__name__
    try:
        output=adb("shell","dumpsys","connectivity",timeout=15).decode(errors="replace")
        data["android_validated_internet"]=any("VALIDATED" in line and "INTERNET" in line for line in output.splitlines() if "Capabilities" in line)
    except Exception as e:
        data["android_validated_internet"]=type(e).__name__
    try:
        out=adb("shell","ping","-c","1","-W","3","example.com",timeout=12,check=False).decode(errors="replace")
        data["android_dns_probe"]="RESOLVED" if re.search(r"PING\s+example\.com\s+\(",out) else "UNCONFIRMED"
        data["android_icmp_reply"]="1 received" in out or "1 packets received" in out
    except Exception as e:
        data["android_dns_probe"]=type(e).__name__
    (OUT/"network-connectivity.json").write_text(json.dumps(data,indent=2))
    event("Network diagnostics","CAPTURED",str(data))
    # A failed ICMP response alone does not establish blocked HTTPS.
    return data

def classify_network_logs():
    """Export counts and error types only, not raw URLs, headers, tokens or request bodies."""
    tags=["MovieBoxLocalRouter","LocalMovieBoxServer","MovieViewModel","AppDohDns","OkHttp","AndroidRuntime","ExoPlayerImplInternal"]
    filters=[tag+":W" for tag in tags]+["*:S"]
    raw=adb("logcat","-d","-v","brief",*filters,check=False,timeout=20).decode(errors="replace")
    rules={
      "dns":r"UnknownHostException|NXDOMAIN|Unable to resolve host|DNS initialization failed",
      "timeout":r"SocketTimeoutException|timeout|timed out",
      "tls":r"SSLHandshakeException|SSLPeerUnverifiedException|CertPathValidatorException|certificate",
      "connection":r"ConnectException|Connection refused|No route to host|Network is unreachable",
      "http_401_403":r"\bHTTP(?:\s+status)?[\s:=]+(?:401|403)\b",
      "http_429":r"\bHTTP(?:\s+status)?[\s:=]+429\b",
      "http_5xx":r"\bHTTP(?:\s+status)?[\s:=]+5\d\d\b",
      "parsing":r"JsonDataException|JsonEncodingException|MalformedJsonException|JSONException",
      "media_decoder":r"MediaCodecVideoDecoderException|DecoderInitializationException|Decoder failed"
    }
    counts={k:sum(bool(re.search(pattern,line,re.I)) for line in raw.splitlines()) for k,pattern in rules.items()}
    (OUT/"network-error-types.json").write_text(json.dumps(counts,indent=2))
    event("App error classification","CAPTURED",str(counts)+"; zero counts do not prove successful access")

def audit_home_feed():
    root=capture("03_home")
    if has_label(root,"Unable to load feed"):
        event("Catalog feed","NETWORK_BLOCKED","app displayed Unable to load feed; cause not yet determined")
        if tap_label("Retry",wait=4):
            time.sleep(8)
            root=capture("03_home_retry")
            if has_label(root,"Unable to load feed"):
                event("Catalog retry","NETWORK_BLOCKED","still showing feed error after one retry")
            else:
                event("Catalog retry","UNVERIFIED","error label disappeared; inspect capture")
    return root

def local_media_fixture():
    """Generate original test bars; seed only the disposable debug emulator."""
    clip=OUT/"ui-test-clip.mp4"
    p=subprocess.run(["ffmpeg","-hide_banner","-loglevel","error","-y","-f","lavfi","-i",
        "testsrc2=size=640x360:rate=24","-f","lavfi","-i","sine=frequency=440:sample_rate=44100",
        "-t","45","-c:v","libx264","-preset","fast","-pix_fmt","yuv420p","-c:a","aac","-movflags","+faststart",str(clip)],
        capture_output=True,timeout=60)
    if p.returncode or not clip.exists():
        event("Offline fixture","ERROR","could not generate original test clip")
        return False
    probe=subprocess.run(["ffprobe","-v","error","-show_entries","format=duration:stream=codec_name,codec_type","-of","json",str(clip)],capture_output=True,timeout=15,check=True)
    (OUT/"fixture-media.json").write_bytes(probe.stdout)
    dest="files/CineFlix/UIAudit/UI_Audit_Test_Clip.mp4"
    adb("shell","run-as",PACKAGE,"mkdir","-p","files/CineFlix/UIAudit")
    with clip.open("rb") as f:
        # tee uses the app UID through run-as; no app source or permissions changed.
        p=subprocess.run(["adb","shell","-T","run-as",PACKAGE,"tee",dest],
                         stdin=f,stdout=subprocess.DEVNULL,stderr=subprocess.PIPE,timeout=30)
    if p.returncode:
        event("Offline fixture","ERROR","debug app-private fixture copy failed")
        return False
    actual=adb("shell","run-as",PACKAGE,"stat","-c","%s",dest).decode().strip()
    if actual != str(clip.stat().st_size):
        event("Offline fixture","ERROR","fixture size mismatch after transfer")
        return False
    event("Offline fixture","PASS","original 45-second H.264/AAC test bars seeded; byte count verified")
    return True

def audit_offline():
    global failed
    try:
        if not local_media_fixture():
            failed=True
            return
        adb("shell","am","force-stop",PACKAGE)
        adb("shell","am","start","-W","-n",ACTIVITY,timeout=60)
        time.sleep(7)
        dismiss_entry()
        start_record("04-offline-fixture")
        if not step_tap("21_downloads_with_fixture",["Downloads","nav_download"],pause=4):
            return
        root,_=ui()
        if not has_label(root,"UI Audit Test Clip"):
            event("Offline fixture discovery","NOT_REACHED","seeded file not listed yet")
            return
        event("Offline fixture discovery","PASS","generated clip listed")
        step_tap("22_download_filter_active",["Active"])
        step_tap("23_download_filter_completed",["Completed"])
        if not tap_label("UI Audit Test Clip",wait=5,contains=True):
            event("Offline player","NOT_REACHED","clip row unavailable")
            return
        capture("24_offline_player_picker")
        if not tap_label("CineFlix Player",wait=6):
            event("Offline player","NOT_REACHED","built-in player choice missing")
            return
        time.sleep(1)
        # Fullscreen rotates the emulator and Android displays a one-time education overlay.
        # Capture first to update coordinate geometry for landscape.
        root=capture("25_offline_player_start")
        if has_label(root,"Viewing full screen"):
            if tap_label("Got it","android:id/ok",wait=5):
                event("Fullscreen education","DISMISSED","Android system overlay acknowledged")
            else:
                event("Fullscreen education","NOT_REACHED","Android overlay button not located")
        adb("shell","input","tap",width//2,height//2)
        first=capture("25_offline_player_ready")
        if not has_label(first,"Play/Pause"):
            adb("shell","input","tap",width//2,height//2)
            first=capture("25_offline_controls")
        time.sleep(3)
        second=capture("26_offline_player_later")
        if not has_label(second,"Play/Pause"):
            adb("shell","input","tap",width//2,height//2)
            second=capture("26_offline_controls")
        # Position labels may not be exposed by Compose or may hide with controls.
        # Report observed positions rather than claiming playback success from navigation alone.
        def timestamps(root):
            return [x for x in visible_labels(root) if re.search(r"\b\d{1,2}:\d{2}\b",x)]
        a,b=timestamps(first),timestamps(second)
        confirmed=has_label(first,"Close Player") or has_label(second,"Close Player") or has_label(first,"Play/Pause") or has_label(second,"Play/Pause")
        def elapsed(values):
            for v in values:
                m=re.fullmatch(r"(\d{1,2}):(\d{2})",v.strip())
                if m:
                    secs=int(m[1])*60+int(m[2])
                    if secs < 45:
                        return secs
            return None
        aa,bb=elapsed(a),elapsed(b)
        advancing=confirmed and aa is not None and bb is not None and bb>aa
        event("Offline player","PASS" if advancing else "UNVERIFIED","playback position advanced" if advancing else "review recording; progress not established",) 
        event("Offline progress evidence","CAPTURED",str(a[:4])+" -> "+str(b[:4]))
    except Exception as e:
        failed=True
        event("Offline test","ERROR",str(e)[:250])
    finally:
        stop_record()

def run():
    global width,height,failed
    apk = next(INPUT.rglob("*.apk"))
    adb("wait-for-device")
    if os.environ.get("CINEFLIX_UI_FIXTURE") == "1":
        adb("reverse","tcp:8765","tcp:8765")
    adb("install", "-r", str(apk), timeout=120)
    event("Install", "PASS", PACKAGE)
    size = adb("shell","wm","size").decode()
    matches = re.findall(r"(\d+)x(\d+)",size)
    if matches:
        width,height=map(int,matches[-1])
    (OUT/"device.txt").write_text(size+adb("shell","wm","density").decode())
    adb("logcat","-c")
    network_diagnostics()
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
    audit_home_feed()
    if os.environ.get("CINEFLIX_UI_FIXTURE") == "1":
        root,_=ui()
        if has_label(root,"Unable to load feed"):
            event("Synthetic catalog","FAIL","fixture feed not loaded")
            failed=True
        else:
            event("Synthetic catalog","VISIBLE","verify original fixture artwork and rankings in capture")
        if step_tap("fixture_movie_tab",["Movie"],pause=2):
            if tap_label("Filter",wait=4):
                root=capture("fixture_filter_screen")
                event("Filter dropdowns","VISIBLE" if all(has_label(root,k) for k in ("Genre","Country","Year")) else "UNVERIFIED","compact filter controls")
                if tap_label("More",wait=4):
                    root=capture("fixture_more_filters")
                    event("More filters","VISIBLE" if has_label(root,"More filters") and has_label(root,"Confirm") else "UNVERIFIED","confirm controls")
                    adb("shell","input","keyevent","4")
                    time.sleep(1)
                adb("shell","input","keyevent","4")
                time.sleep(1)
            else:
                event("Filter screen","NOT_REACHED","filter control unavailable")
            tap_label("Home",wait=4)
        capture("fixture_home_before_scroll")
    swipe(.5,.78,.5,.28)
    capture("04_home_scrolled")
    swipe(.5,.28,.5,.82)
    capture("05_home_restored")
    for name in ("Movie","Series","Anime","Hindi","Bangla"):
        audit_category(name)
    stop_record()
    start_record("02-navigation-search")
    if step_tap("06_downloads",["Downloads","nav_download"]):
        root,_=ui()
        if has_label(root,"No Downloads Yet"):
            event("Downloads empty state","VISIBLE","filters intentionally hidden when no files exist; fixture test follows")
        else:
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
    classify_network_logs()
    audit_offline()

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
    failed=failed or any(e["status"] in ("ERROR","FAIL") for e in events)
    (OUT/"report.json").write_text(json.dumps(events,indent=2))
    blocked=[e for e in events if e["status"] in ("NETWORK_BLOCKED","NOT_REACHED","NOT_TESTED","UNVERIFIED","LOADING")]
    summary=["# CineFlix UI audit","", "Result: "+("ERROR" if failed else "PARTIAL / BLOCKED" if blocked else "SMOKE CHECKS COMPLETE"), "", "This is a smoke test. Captures and control taps are evidence, not proof of pixel-perfect UI or successful playback.","","| Step | Status | Detail |","| --- | --- | --- |"]
    for e in events:
        summary.append("| "+ " | ".join(str(e[k]).replace("|","/").replace("\n"," ") for k in ("step","status","detail"))+" |")
    (OUT/"summary.md").write_text("\n".join(summary)+"\n")
    print("\n".join(summary),flush=True)
sys.exit(1 if failed else 0)
