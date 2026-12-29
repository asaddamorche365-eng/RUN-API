# Headless check: python3 render.py story.json outdir [fps] -> PNG frames (and clip.mp4 when fps is given)
import base64, json, pathlib, subprocess, sys
from playwright.sync_api import sync_playwright
story, out = json.load(open(sys.argv[1])), pathlib.Path(sys.argv[2])
fps = int(sys.argv[3]) if len(sys.argv) > 3 else 0
out.mkdir(parents=True, exist_ok=True)
page_url = (pathlib.Path(__file__).resolve().parents[2] / "app/src/main/assets/studio/player.html").as_uri()
with sync_playwright() as p:
    b = p.chromium.launch(); pg = b.new_page(); errors = []
    pg.on("pageerror", lambda e: errors.append(str(e))); pg.on("console", lambda m: errors.append(m.text) if m.type == "error" else None)
    pg.goto(page_url)
    total = pg.evaluate("s => { window.T = Player.load(document.getElementById('c'), s); return Player.ready().then(() => T) }", story)
    times = [i / fps for i in range(int(total * fps))] if fps else [sum(s["dur"] for s in story["scenes"][:i]) + s["dur"] * .8 for i, s in enumerate(story["scenes"])]
    for i, t in enumerate(times):
        data = pg.evaluate("t => { Player.draw(t); return document.getElementById('c').toDataURL('image/png') }", t)
        (out / f"f{i:04d}.png").write_bytes(base64.b64decode(data.split(",")[1]))
    print("frames", len(times), "fonts", pg.evaluate("[...document.fonts].map(f => f.family + ':' + f.status)"), "errors", errors[:5])
    b.close()
if fps:
    subprocess.run(["ffmpeg", "-y", "-loglevel", "error", "-framerate", str(fps), "-i", str(out / "f%04d.png"), "-c:v", "libx264", "-pix_fmt", "yuv420p", "-crf", "22", str(out / "clip.mp4")], check=True)
