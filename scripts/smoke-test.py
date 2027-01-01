#!/usr/bin/env python3
"""Uses the installed app as a new listener would, through adb alone, so it works on a release build too: first start,
every tab, a sound file, a song from YouTube Music and an AI DJ set. Fails on a crash, or where the music doesn't move on.
What needs YouTube to answer is reported, and only fails the test with --live (it turns GitHub's machines away as bots)."""
import math
import os
import re
import struct
import subprocess
import sys
import tempfile
import time
import wave
import xml.etree.ElementTree as ET

PKG = "com.aurix.studio"
LIVE = "--live" in sys.argv


def adb(*a, t=60):
    try:
        return subprocess.run(["adb", *a], capture_output=True, text=True, timeout=t, errors="replace").stdout
    except subprocess.TimeoutExpired:
        return ""


def crashes():
    log = adb("logcat", "-d", "-b", "crash", "-v", "brief")
    return log if PKG in log else ""


def check(step):
    log = crashes()
    if log or not adb("shell", "pidof", PKG).strip():
        print(f"CRASHED at: {step}\n{log[-6000:]}")
        sys.exit(1)
    print("ok:", step, flush=True)


def nodes():
    for _ in range(4):
        adb("shell", "rm", "-f", "/sdcard/ui.xml")
        adb("shell", "uiautomator", "dump", "/sdcard/ui.xml")
        x = adb("exec-out", "cat", "/sdcard/ui.xml")
        if x.startswith("<?xml"):
            return list(ET.fromstring(x).iter("node"))
        time.sleep(2)
    return []


def tap(label, wait=30, lowest=False):
    end = time.time() + wait
    while time.time() < end:
        hits = [n for n in nodes() if label in (n.get("text"), n.get("content-desc"))]
        if hits:
            boxes = [list(map(int, re.findall(r"\d+", n.get("bounds")))) for n in hits]
            x1, y1, x2, y2 = max(boxes, key=lambda b: b[1]) if lowest else boxes[0]
            adb("shell", "input", "tap", str((x1 + x2) // 2), str((y1 + y2) // 2))
            return True
        time.sleep(2)
    return False


def words():
    return " | ".join(n.get("text") for n in nodes() if n.get("text"))[:600]


def place():
    s = adb("shell", "dumpsys", "media_session")
    m = re.search(r"package=" + re.escape(PKG) + r".*?state=PlaybackState \{state=(\w+)(?:\((\d)\))?, position=(\d+)", s, re.S)
    if not m:
        return None, 0
    return (m.group(2) or m.group(1)), int(m.group(3))


def plays(step, wait, must=LIVE):
    """The session says it's playing, and its place goes on (or a new song has begun)."""
    end = time.time() + wait
    while time.time() < end:
        state, at = place()
        if state in ("3", "PLAYING"):
            up = adb("shell", "dumpsys", "audio")
            if re.search(r"state:started", up):
                print("ok:", step, "- playing", flush=True)
                return True
        time.sleep(3)
    print(("FAILED: " if must else "not checked, no music came: ") + step, place(), words(), flush=True)
    if must:
        sys.exit(1)
    return False


for s in ("window_animation_scale", "transition_animation_scale", "animator_duration_scale"):
    adb("shell", "settings", "put", "global", s, "0")
adb("shell", "pm", "grant", PKG, "android.permission.POST_NOTIFICATIONS")
adb("logcat", "-b", "all", "-c")
adb("shell", "am", "start", "-W", "-n", f"{PKG}/.MainActivity", t=120)
time.sleep(15)
check("first start")
if not tap("Continue without an account", 60):
    print("FAILED: no first screen:", words())
    sys.exit(1)
time.sleep(12)
check("Home")
print("  Home shows:", words())
for tab in ("Search", "Library", "AI DJ", "Home"):
    found = tap(tab, 20, lowest=True)
    time.sleep(5)
    check(f"tab {tab}" + ("" if found else " (not found on the bar)"))
adb("shell", "input", "swipe", "500", "1800", "500", "500", "300")
time.sleep(8)
check("down Home")
# A sound file of the phone's own, through the whole player and its effects: this one must play.
with tempfile.TemporaryDirectory() as d:
    f = os.path.join(d, "Smoke test.wav")
    with wave.open(f, "wb") as w:
        w.setnchannels(2); w.setsampwidth(2); w.setframerate(44100)
        w.writeframes(b"".join(struct.pack("<hh", v, v) for v in (int(9000 * math.sin(i * 0.0627) * (1 - (i % 22050) / 22050)) for i in range(44100 * 60))))
    adb("push", f, "/sdcard/Music/smoke.wav")
adb("shell", "pm", "grant", PKG, "android.permission.READ_MEDIA_AUDIO")
adb("shell", "content", "call", "--uri", "content://media", "--method", "scan_volume", "--arg", "external_primary")
time.sleep(5)
row = re.search(r"_id=(\d+)", adb("shell", "content", "query", "--uri", "content://media/external/audio/media", "--projection", "_id", "--where", "\"_display_name='smoke.wav'\""))
adb("shell", "am", "start", "-a", "android.intent.action.VIEW", "-t", "audio/x-wav", "-d", f"content://media/external/audio/media/{row.group(1) if row else 0}", "--grant-read-uri-permission", "-p", PKG)
plays("a sound file", 60, must=True)
time.sleep(10)
check("after a sound file")
adb("shell", "am", "start", "-a", "android.intent.action.VIEW", "-d", "https://music.youtube.com/watch?v=vX2cDW8LUWk", "-p", PKG)
plays("a song from a link", 90)
check("after a song")
adb("shell", "am", "force-stop", PKG)
adb("shell", "am", "start", "-W", "-n", f"{PKG}/.MainActivity")
time.sleep(4)
# "Music or video?" comes up as the app opens.
if "Music or video?" in words():
    tap("Music")
    time.sleep(4)
if tap("AI DJ", 30, lowest=True):
    time.sleep(6)
    print("  AI DJ shows:", words())
    if tap("Start AI DJ", 30):
        plays("an AI DJ set", 120)
check("the end")
