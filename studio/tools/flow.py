# Headless check of the whole step 3 flow with a fake API: python3 flow.py outdir
# post -> plan -> change -> Continue -> (bad JSON -> one fix) -> preview plays -> save -> reopen
import base64, json, pathlib, sys
from playwright.sync_api import sync_playwright

out = pathlib.Path(sys.argv[1]); out.mkdir(parents=True, exist_ok=True)
page_url = (pathlib.Path(__file__).resolve().parents[2] / "app/src/main/assets/studio/player.html").as_uri()

FAKE = """
window.FAKE = { queue: [], bodies: [], files: {} };
window.Native = {
  hasKey: p => p !== "gemini" || !!FAKE.key, setKey: (p, k) => { FAKE.key = k; }, budgetLeft: () => 100000, spent: () => {}, getVoice: () => "",
  call: (id, provider, model, body) => { FAKE.bodies.push(JSON.parse(body)); const a = FAKE.queue.shift();
    const events = provider === "openai" ? [{ type: "response.completed", response: { status: "completed", usage: { input_tokens: 1000, output_tokens: 500 },
          output: [{ type: "message", content: [{ type: "output_text", text: a }] }] } }]
      : provider === "claude" ? [{ type: "message_start", message: { usage: { input_tokens: 900, cache_read_input_tokens: 100, output_tokens: 1 } } },
          { type: "content_block_delta", delta: { type: "text_delta", text: a } },
          { type: "message_delta", delta: { stop_reason: "end_turn" }, usage: { output_tokens: 500 } }]
      : [{ candidates: [{ content: { parts: [{ text: a }] }, finishReason: "STOP" }], usageMetadata: { promptTokenCount: 1000, candidatesTokenCount: 400, thoughtsTokenCount: 100 } }];
    setTimeout(() => Studio.reply(id, true, events.map(e => JSON.stringify(e)).join("\\n")), 50); },
  image: (id) => setTimeout(() => Studio.reply(id, false, "off"), 10),
  save: (n, j) => { FAKE.files[n] = j; }, list: () => JSON.stringify(Object.keys(FAKE.files)), open: n => FAKE.files[n] || ""
};
"""
PLAN = json.dumps({"style": "test", "why": "test", "title": "Flow test", "characters": [{"name": "A", "look": "x"}],
                   "lines": [{"who": "A", "text": "test line", "action": "stands"}], "needs": []})
def flat(tag):
    return {"captions": True, "scenes": [
        {"dur": 1.5, "say": tag + " scene one", "els": [{"type": "text", "text": "*" + tag + "* 1", "x": 360, "y": 420, "size": 90, "in": "words"}]},
        {"dur": 1.5, "say": tag + " scene two", "transition": "slide", "els": [{"type": "circle", "x": 360, "y": 420, "r": 180, "color": "accent", "in": "pop", "glow": True}]}]}
THREE = {"mode": "3d", "captions": True, "cast": {"A": {"shirt": "#3a7bd5"}, "B": {"shirt": "#d9534f"}}, "scenes": [
    {"say": "test line one", "who": "A", "dur": 1.5, "set": "kitchen", "shot": "medium", "actors": [{"id": "A", "gesture": "wave"}, {"id": "B"}]},
    {"say": "test line two", "who": "B", "dur": 1.5, "set": "nightField", "look": "NIGHT_EMBER", "shot": "close", "actors": [{"id": "B", "face": "scream", "gesture": "armsUp"}]},
    {"say": "test effect", "dur": 1.5, "engine": "babylon", "kind": "portal", "title": "TEST"}]}
results = []
def check(name, ok, info=""):
    results.append(bool(ok)); print("PASS" if ok else "FAIL", name, info)

with sync_playwright() as p:
    b = p.chromium.launch(args=["--use-gl=swiftshader", "--enable-unsafe-swiftshader", "--ignore-gpu-blocklist"])
    pg = b.new_page(viewport={"width": 412, "height": 915}); errors = []
    pg.on("pageerror", lambda e: errors.append(str(e)))
    pg.add_init_script(FAKE); pg.goto(page_url)
    def idle():  # polled: the page CSP blocks wait_for_function
        for _ in range(600):
            pg.wait_for_timeout(100)
            if pg.evaluate("() => !document.getElementById('send').disabled"): return
        raise TimeoutError("still busy")
    status = lambda: pg.inner_text("#status")
    queue = lambda *a: pg.evaluate("a => FAKE.queue.push(...a)", list(a))
    shot = lambda: pg.evaluate("document.getElementById('c').toDataURL()")
    def seek(v): pg.evaluate("v => { const s = document.getElementById('seek'); s.value = v; s.oninput() }", v)
    def plays():
        seek(0); pg.click("#play"); pg.wait_for_timeout(600); a = shot(); pg.wait_for_timeout(900); c = shot(); pg.click("#play"); return a != c
    def frames(name, total, fps=15):
        d = out / name; d.mkdir(exist_ok=True)
        for i in range(int(total * fps)):
            seek(i / fps / total * 1000)
            (d / f"f{i:04d}.png").write_bytes(base64.b64decode(shot().split(",")[1]))

    def say(text): pg.fill("#msgin", text); pg.click("#send")
    def opt(sel, v):
        if not pg.is_visible("#settings"): pg.click("#gear")
        pg.select_option(sel, v); pg.click("#gear")
    opt("#model", "gpt-6-luna")
    png = out / "ref.png"; pg.screenshot(path=str(png), clip={"x": 0, "y": 0, "width": 100, "height": 100})
    pg.set_input_files("#shot", str(png)); pg.wait_for_timeout(500); pg.fill(".ref input", "amar logo")
    queue(PLAN); say("flow test post"); idle()
    check("reference note sent", "1. amar logo" in pg.evaluate("() => JSON.stringify(FAKE.bodies[0])") and "input_image" in pg.evaluate("() => JSON.stringify(FAKE.bodies[0])"))
    check("plan shown", pg.is_visible("#review") and "Flow test" in pg.inner_text("#plan"), status())
    queue(PLAN); say("change something"); idle()
    check("change keeps plan", pg.is_visible("#plan"), status())

    opt("#mode", "2d"); queue(json.dumps(flat("first"))); pg.click("#yes"); idle()
    check("2d ready", status().startswith("Video ready"), status()); check("2d plays", plays()); frames("2d", 3)

    queue('{"scenes":[]}', json.dumps(flat("fixed"))); n = pg.evaluate("FAKE.bodies.length"); pg.click("#yes"); idle()
    check("bad json fixed once", status().startswith("Video ready") and pg.evaluate("FAKE.bodies.length") == n + 2, status())

    seek(300); before = shot()
    broken = dict(flat("broken")); broken["scenes"] = broken["scenes"] + [{"dur": 1}]
    queue(json.dumps(broken), "not json"); pg.click("#yes"); idle()
    check("double failure reported", status().startswith("Hoy nai"), status())
    seek(300); check("old preview survives failure", shot() == before); check("old preview still plays", plays())

    opt("#mode", "3d"); queue(json.dumps(THREE)); pg.click("#yes"); idle()
    check("3d ready", status().startswith("Video ready"), status() + " " + pg.inner_text("#msg"))
    pg.wait_for_timeout(1500); check("3d plays", plays()); frames("3d", 4.5)

    seek(200); before = shot()
    bad3d = dict(THREE); bad3d["scenes"] = [THREE["scenes"][0], {"dur": 1, "actors": []}]
    queue(json.dumps(bad3d), "not json"); pg.click("#yes"); idle()
    seek(200); check("3d preview survives failure", status().startswith("Hoy nai") and shot() == before, status())
    check("3d preview still plays after failure", plays())

    # valid shape, but throws only while drawing (unknown colour name in a gradient)
    opt("#mode", "2d"); queue(json.dumps(flat("base"))); pg.click("#yes"); idle()
    bad = flat("bad"); bad["scenes"][1]["els"][0]["color"] = {"linear": ["nocolour", "ink"]}
    queue(json.dumps(bad), "not json"); pg.click("#yes"); idle()
    check("preview plays after draw-time failure", status().startswith("Hoy nai") and plays(), status())

    name = pg.evaluate("Object.keys(FAKE.files)[0]")
    opt("#saved", name); pg.wait_for_timeout(1500); check("saved video reopens and plays", plays(), pg.inner_text("#msg"))
    for model in ["claude-sonnet-5-6", "gemini-helium"]:
        opt("#model", model)
        if pg.is_visible("#keyrow"): pg.fill("#key", "test-key"); pg.click("#keysave")
        opt("#mode", "2d"); pg.click("#new"); queue(PLAN); say("post for " + model); idle(); queue(json.dumps(flat("m"))); pg.click("#yes"); idle()
        check(model + " makes a playing story", status().startswith("Video ready") and plays() and "out 1000" in pg.inner_text("#usage"), status() + pg.inner_text("#usage"))
    queue(json.dumps(flat("reviewed"))); pg.click("#review2"); idle()
    check("review replaces story", status().startswith("Review") and "reviewed" in pg.text_content("#vtext"), status())
    check("review sends frames", pg.evaluate("() => JSON.stringify(FAKE.bodies.at(-1)).includes('image/jpeg')"))
    check("effects cues", len(pg.evaluate("s => Player.sounds(s)", flat("x"))) == 1)  # pop and whoosh at once: one sound
    pg.screenshot(path=str(out / "screen.png"))
    pg.click("#new"); pg.screenshot(path=str(out / "empty.png"))
    pg.set_input_files("#shot", str(png)); pg.wait_for_timeout(500); pg.screenshot(path=str(out / "attach.png"))
    print("page errors:", errors[:6])
    b.close()
print(f"{sum(results)}/{len(results)} passed")
