#!/usr/bin/env python3
"""job.json + voice recording -> finished MP4.   python3 promo/make_video.py projects/<id> [--even-timing]
The job folder holds job.json (the JSON from promo/prompt.txt, plus "voice" and optional "screenshot" file names).
--even-timing skips speech recognition and spreads the words evenly (for testing only)."""
import json, math, os, re, shutil, subprocess, sys, wave

os.chdir(os.path.dirname(os.path.dirname(os.path.abspath(__file__))))
proj = os.path.relpath(os.path.abspath(sys.argv[1]))
name = os.path.basename(proj)
job = json.load(open(f"{proj}/job.json", encoding="utf-8"))
FPS, END_HOLD = 30, 90
run = lambda *a: subprocess.run([str(x) for x in a], check=True)
norm = lambda s: re.sub(r"[^a-z0-9']", "", s.lower().replace("’", "'"))
pick = lambda v, table, default: table.get(str(v).lower(), table[default])
hexcol = lambda v, d: v if isinstance(v, str) and re.fullmatch(r"#[0-9a-fA-F]{6}", v) else d

# ---- script and cue words (very short lines are joined to the one before, so no shot is a flash)
scenes = []
for s in job.get("scenes", []):
    words = [w for w in str(s.get("say", "")).split() if norm(w)]
    if not words: continue
    if scenes and len(words) < 3: scenes[-1]["words"] += words
    else: scenes.append({**s, "words": words})
if not scenes: sys.exit("job.json has no scene with spoken text")
cue = 0
for s in scenes: s["cue"] = cue; cue += len(s["words"])
all_words = [w for s in scenes for w in s["words"]]
open(f"{proj}/script.txt", "w", encoding="utf-8").write(" ".join(all_words) + "\n")

# ---- voice
os.makedirs(f"{proj}/audio", exist_ok=True); os.makedirs("public/audio", exist_ok=True)
import imageio_ffmpeg
wav = f"{proj}/audio/narration.wav"
run(imageio_ffmpeg.get_ffmpeg_exe(), "-v", "error", "-y", "-i", f"{proj}/{os.path.basename(job['voice'])}", "-ac", "1", "-ar", "48000", wav)
if "--even-timing" in sys.argv:
    with wave.open(wav) as w: dur = w.getnframes() / w.getframerate()
    step = dur / len(all_words)
    json.dump({"speech_end": dur, "words": [{"w": w, "t": round(i * step, 3), "end": round((i + .9) * step, 3)} for i, w in enumerate(all_words)]}, open(f"{proj}/words.json", "w"))
else:
    run(sys.executable, "scripts/align.py", wav, f"{proj}/script.txt", f"{proj}/words.json")

# ---- cast
def person(color, hair, hair_color, skin, legs):
    return {"skin": skin, "hair": {"style": hair, "color": hair_color},
            "outfit": {"torso": {"kind": "plain", "color": color}, "sleeves": {"color": color}, "legs": {"color": legs, "shoes": "#141826"}}}
cast = {"hero": person(hexcol(job.get("hero_color"), "#1f9d8a"), "spikyTop", "#2b2118", "#d9a27a", "#252a40"),
        "friend": person(hexcol(job.get("friend_color"), "#8a4fbf"), "bob", "#5a2f22", "#f0d0b0", "#3b3346")}
json.dump(cast, open(f"{proj}/cast.json", "w"))

# ---- shots: every place has a stage point and the direction the camera looks from
light = {"lights": {"hemi": {"sky": "#e6ddd2", "ground": "#8a7a6a", "intensity": 1.9},
                    "key": {"color": "#fff0dc", "intensity": 1.8, "from": [0.5, 0.8, 0.7], "shadow": True}}}
PLACES = {
    "street": {"set": "fireStreet", "look": "DAY_SUN", "at": (-2.5, -4), "dir": (0.36, 0.93)},
    "home":   {"set": "kitchen", "look": "INTERIOR_NEUTRAL", "at": (-4, -3), "dir": (0.91, 0.41), "lookOverrides": light, "setParams": {"chairs": [], "table": None}},
    "plaza":  {"set": "tabletPlaza", "look": "DAY_COOL", "at": (0, 0), "dir": (0.15, 0.99)},
    "night":  {"set": "nightField", "look": "NIGHT_EMBER", "at": (0, 0), "dir": (0.2, 0.98)},
    "castle": {"set": "fireCourtyard", "look": "PEACH_HIGHKEY", "at": (0, 0), "dir": (0.2, 0.98)},
}
SHOTS = {"close": (8.0, 4.6, 4.6), "medium": (12.0, 4.3, 3.9), "wide": (24.0, 8.0, 3.2), "walk": (14.0, 4.6, 3.8)}  # distance, camera y, target y
FACES = {"happy": "bigHappy", "talk": "neutralTalk", "laugh": "laugh", "smug": "smug", "worried": "worried", "shock": "hollowShock", "angry": "angryTalk", "deadpan": "deadpan"}
CLIPS = {"none": None, "point": "pointUp", "shrug": "shrugOut", "wave": "wave", "cheer": "armsUp", "present": "handUpQuick"}
words = json.load(open(f"{proj}/words.json"))
starts = [0] + [round(words["words"][s["cue"]]["t"] * FPS) for s in scenes[1:]]
ends = starts[1:] + [round(words["speech_end"] * FPS) + END_HOLD]
shots = []
for i, s in enumerate(scenes):
    p = pick(s.get("place"), PLACES, "street"); kind = str(s.get("shot", "medium")).lower()
    if kind not in SHOTS: kind = "medium"
    if kind == "walk" and p["set"] == "kitchen": kind = "medium"
    dist, cy, ty = SHOTS[kind]
    if p["set"] == "kitchen": dist = min(dist, 14.0)
    (ax, az), (dx, dz) = p["at"], p["dir"]
    both = str(s.get("who")) == "both"
    if both: dist = max(dist, 16.0)
    sx, sz = dz, -dx                      # sideways as the camera sees it
    yaw = round(math.degrees(math.atan2(dx, dz)))
    face = pick(s.get("face"), FACES, "talk")
    pos = [round(ax - sx * 2.0, 2), round(az - sz * 2.0, 2)] if both else [ax, az]
    hero = {"character": "hero", "pos": pos, "yaw": yaw, "talk": [s["cue"], s["cue"] + len(s["words"]) - 1],
            "faces": [{"f": 0, "v": "neutralTalk"}, {"word": s["cue"] + len(s["words"]) // 2, "v": face}]}
    clip = pick(s.get("gesture"), CLIPS, "none")
    actors = [hero]
    travel = 0.0
    if kind == "walk":
        travel = min(10.0, 0.2 * (ends[i] - starts[i]))
        hero.pop("yaw")
        hero["pos"] = [round(pos[0] - dx * travel, 2), round(pos[1] - dz * travel, 2)]; hero["to"] = pos; hero["clips"] = [{"clip": "walk", "at": 0}]
    elif clip:
        hero["clips"] = [{"clip": clip, "word": s["cue"] + min(1, len(s["words"]) - 1)}]
    if both:
        actors.append({"character": "friend", "pos": [round(ax + sx * 2.0, 2), round(az + sz * 2.0, 2)], "yaw": yaw - 25,
                       "faces": [{"f": 0, "v": "happyArcs" if face in ("bigHappy", "laugh") else "blank"}]})
    def key(u, d, back):                  # back = how far behind the end point the walker still is
        return {"u": u, "pos": [round(ax + dx * (d - back), 2), cy, round(az + dz * (d - back), 2)],
                "target": [round(ax - dx * back, 2), ty, round(az - dz * back, 2)], "ease": "linear"}
    shot = {"id": f"s{i+1}", "cue": s["cue"], "set": p["set"], "look": p["look"], "actors": actors,
            "shadow": {"focus": [ax, 0, az], "extent": 40},
            "camera": {"fov": 44, "keys": [key(0, dist, travel), key(1, dist if travel else dist * 0.9, 0)]}}
    for k in ("lookOverrides", "setParams"):
        if k in p: shot[k] = p[k]
    if i and i % 2 == 0: shot["sound"] = "whoosh"      # synthesised in mix_audio.py, no sound files needed
    shots.append(shot)
json.dump({"audio": f"audio/{name}.wav", "endHoldFrames": END_HOLD, "shots": shots}, open(f"{proj}/story.json", "w"))

npx = shutil.which("npx") or "npx"
run(npx, "tsx", "scripts/build-video.ts", proj)
run(sys.executable, "scripts/mix_audio.py", wav, f"{proj}/words.json", f"public/audio/{name}.wav", "--sounds", f"{proj}/sounds.json")

# ---- promo layer: hook, screenshot, end card
final = json.load(open(f"{proj}/final.json"))
promo = {"hook": str(job.get("hook", ""))[:48], "hookFrames": min(75, ends[0]),
         "endFrom": round(words["speech_end"] * FPS), "endTitle": str(job.get("end_title", ""))[:18], "endLine": str(job.get("end_line", ""))[:34],
         "screens": []}
shotfile = job.get("screenshot")
if shotfile:
    os.makedirs("public/jobs", exist_ok=True)
    ext = os.path.splitext(shotfile)[1].lower() or ".jpg"
    shutil.copy(f"{proj}/{os.path.basename(shotfile)}", f"public/jobs/{name}{ext}")
    promo["screenshot"] = f"jobs/{name}{ext}"
    chosen = [i for i, s in enumerate(scenes) if s.get("screen") is True] or [len(scenes) // 2]
    promo["screens"] = [[starts[i], ends[i] if i + 1 < len(scenes) else promo["endFrom"]] for i in chosen]
final.update(promo=promo, fast=os.environ.get("HQ") != "1")
json.dump(final, open(f"{proj}/final.json", "w"))

os.makedirs("out", exist_ok=True)
cmd = [npx, "remotion", "render", "src/index.ts", "Final", f"out/{name}.mp4", f"--props={proj}/final.json",
       f"--gl={os.environ.get('GL', 'swangle')}", "--crf=18", "--concurrency=2", "--timeout=180000"]
if os.environ.get("BROWSER"): cmd.append(f"--browser-executable={os.environ['BROWSER']}")
run(*cmd)
print(f"DONE out/{name}.mp4")
