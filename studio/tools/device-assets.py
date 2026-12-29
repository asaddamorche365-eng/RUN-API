# Test inputs for StudioCheck (generated in CI, not committed): a tone as the voice and two tiny stories
import json, pathlib, subprocess
out = pathlib.Path(__file__).resolve().parents[2] / "app/src/androidTest/assets"
out.mkdir(parents=True, exist_ok=True)
subprocess.run(["ffmpeg", "-y", "-loglevel", "error", "-f", "lavfi", "-i", "sine=frequency=440:duration=4", "-b:a", "64k", str(out / "voice.mp3")], check=True)
lines = ["prothom line ekhane", "ditiyo line ta ekhane"]
flat = {"captions": True, "scenes": [{"dur": 2, "say": s, "els": [{"type": "text", "text": "check %d" % i, "x": 360, "y": 420, "size": 90, "in": "pop"}]} for i, s in enumerate(lines, 1)]}
three = {"mode": "3d", "captions": True, "cast": {"A": {}}, "scenes": [{"say": s, "who": "A", "dur": 2, "actors": [{"id": "A", "gesture": "wave"}]} for s in lines]}
(out / "story2d.json").write_text(json.dumps(flat)); (out / "story3d.json").write_text(json.dumps(three))
