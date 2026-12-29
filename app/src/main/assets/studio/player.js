// Draws a story.json (skill/story-format.md) on a canvas. draw(t) is pure, so preview and export match.
var Player = (function () {
  var W = 720, H = 960, TRANS = .55, CARRY = .7;
  // every family ends in Anek so Bangla always has glyphs
  var FONTS = { sans: "StudioAnek", display: "StudioSora, StudioAnek", round: "StudioBaloo, StudioAnek" };
  var EASE = {
    linear: function (p) { return p; },
    out: function (p) { return p >= 1 ? 1 : 1 - Math.pow(2, -9 * p); },
    inout: function (p) { return p < .5 ? 4 * p * p * p : 1 - Math.pow(-2 * p + 2, 3) / 2; },
    back: function (p) { var c = 1.4; return 1 + (c + 1) * Math.pow(p - 1, 3) + c * Math.pow(p - 1, 2); }
  };
  var g, story, pics = {}, waits = [], grain;

  function num(v, d) { return typeof v === "number" && isFinite(v) ? v : d; }
  function clamp(p) { return p < 0 ? 0 : p > 1 ? 1 : p; }
  function rnd(i) { var x = Math.sin(i * 127.1 + 311.7) * 43758.5453; return x - Math.floor(x); }
  function color(c, d) { c = c || d; return story.palette[c] || c; }
  function rgba(c, a) {
    c = color(c, "ink");
    var m = /^#([0-9a-f]{3}|[0-9a-f]{6})$/i.exec(c);
    if (!m) return c;
    var h = m[1].length === 3 ? m[1].replace(/./g, "$&$&") : m[1], n = parseInt(h, 16);
    return "rgba(" + (n >> 16) + "," + (n >> 8 & 255) + "," + (n & 255) + "," + a + ")";
  }
  // "accent", "#hex", {linear:[c1,c2..],angle} or {radial:[c1,c2..]} over a w x h box centred on the origin
  function fill(c, d, w, h) {
    if (!c || typeof c === "string") return color(c, d);
    var stops = c.linear || c.radial || [d, d], gr;
    if (c.radial) gr = g.createRadialGradient(-w * .2, -h * .25, 0, 0, 0, Math.max(w, h) * .75);
    else {
      var a = num(c.angle, 90) * Math.PI / 180, r = (Math.abs(Math.cos(a)) * w + Math.abs(Math.sin(a)) * h) / 2;
      gr = g.createLinearGradient(-Math.cos(a) * r, -Math.sin(a) * r, Math.cos(a) * r, Math.sin(a) * r);
    }
    stops.forEach(function (s, i) { gr.addColorStop(i / Math.max(1, stops.length - 1), color(s, "ink")); });
    return gr;
  }

  function check(s) {
    if (!s || !Array.isArray(s.scenes) || !s.scenes.length) throw new Error("scenes nai");
    s.scenes.forEach(function (sc, i) {
      if (!(sc.dur > 0)) throw new Error("scene " + (i + 1) + ": dur nai");
      if (s.mode !== "3d" && !Array.isArray(sc.els)) throw new Error("scene " + (i + 1) + ": els nai");
    });
    s.palette = Object.assign({ bg: "#07080f", bg2: "#141633", ink: "#f5f6ff", accent: "#7c5cff", accent2: "#2fe6c8" }, s.palette);
    return s;
  }

  function load(canvas, s) {
    story = check(s);
    canvas.width = W; canvas.height = H;
    g = canvas.getContext("2d");
    pics = {}; waits = [];
    Object.keys(story.images || {}).forEach(function (k) {
      // only embedded pictures: a story never makes the player reach the network
      if (String(story.images[k]).indexOf("data:image/") !== 0) return;
      var im = new Image();
      waits.push(new Promise(function (ok) { im.onload = im.onerror = ok; }));
      im.src = story.images[k]; pics[k] = im;
    });
    if (document.fonts) ["StudioAnek", "StudioSora", "StudioBaloo"].forEach(function (f) {
      waits.push(document.fonts.load("700 40px " + f, "Aঅ").catch(function () {}));
    });
    if (story.mode === "3d") load3d();
    return duration();
  }

  // scene.engine picks three (characters, default), babylon or playcanvas; scene.overlay adds a second engine on top
  var FXKINDS = { babylon: ["galaxy", "portal", "burst"], playcanvas: ["coins", "tower", "cube", "crash"], pixi: ["speedlines", "confetti", "shock"], ogl: ["plasma", "tunnel", "custom"] };
  function fxSpec(o, over) {
    if (!o || !FXKINDS[o.engine]) return null;
    var list = FXKINDS[o.engine], c = [story.palette.accent, story.palette.accent2];
    return { engine: o.engine, kind: list.indexOf(o.kind) < 0 ? list[0] : o.kind, glsl: typeof o.glsl === "string" ? o.glsl : "", overlay: over,
      colors: c.map(function (x, i) { return /^#[0-9a-f]{6}$/i.test(x) ? x : ["#7c5cff", "#2fe6c8"][i]; }),
      values: Array.isArray(o.values) ? o.values.map(Number).filter(isFinite) : [], logo: pics.logo && pics.logo.complete ? pics.logo : undefined };
  }
  var plan3d = [];
  function load3d() {
    var three = [], at = 0;
    window.FX.reset();
    plan3d = story.scenes.map(function (sc) {
      var p = { base: fxSpec(sc, false), over: fxSpec(sc.overlay, true), from: at };
      if (!p.base) { three.push(sc); at += Math.max(15, Math.round(sc.dur * 30)) / 30; }
      return p;
    });
    var glow = [];
    plan3d.forEach(function (p) { [p.base, p.over].forEach(function (f) { if (f && (f.engine === "babylon" || f.engine === "pixi")) glow.push(f); }); });
    if (glow.length) waits.push(window.FX.warm(glow));
    window.Blocky.load(Object.assign({}, story, { scenes: three }));
  }
  function draw3d(i, t) {
    var p = plan3d[i];
    if (p.base) g.drawImage(window.FX.frame(p.base.engine, p.base, t), 0, 0, W, H);
    else g.drawImage(window.Blocky.frame(p.from + Math.min(t, Math.max(15, Math.round(story.scenes[i].dur * 30)) / 30 - .02)), 0, 0, W, H);
    // one WebGL canvas per library, so an overlay must use a different library from the base
    if (p.over && (!p.base || p.base.engine !== p.over.engine)) {
      g.save(); g.globalCompositeOperation = "screen";
      g.drawImage(window.FX.frame(p.over.engine, p.over, t), 0, 0, W, H);
      g.restore();
    }
    var title = story.scenes[i].title;
    if (title) {
      var size = 64; font(size, 800);
      size *= Math.min(1, (W - 80) / g.measureText(String(title)).width); font(size, 800);
      g.textAlign = "center"; g.textBaseline = "middle"; g.shadowColor = "rgba(0,0,0,.7)"; g.shadowBlur = 24;
      g.fillStyle = "#fff"; g.fillText(String(title), W / 2, (story.scenes[i].logo ? 295 : 170) - 40 * window.FX.ease(story.scenes[i].titleEase || "back.out", clamp(t / .7)));
      g.shadowColor = "transparent";
    }
  }

  function ready() { return Promise.all(waits); }

  function duration() { return story.scenes.reduce(function (a, s) { return a + s.dur; }, 0); }

  function blob(x, y, r, c, a) {
    var gr = g.createRadialGradient(x, y, 0, x, y, r);
    gr.addColorStop(0, rgba(c, a)); gr.addColorStop(.55, rgba(c, a * .35)); gr.addColorStop(1, rgba(c, 0));
    g.fillStyle = gr; g.fillRect(x - r, y - r, r * 2, r * 2);
  }

  function backdrop(t) {
    var p = story.palette, i, b = story.backdrop || "aurora";
    var gr = g.createLinearGradient(0, 0, W * .3, H);
    gr.addColorStop(0, p.bg); gr.addColorStop(1, p.bg2);
    g.fillStyle = gr; g.fillRect(0, 0, W, H);
    if (b === "none") return;
    if (b === "stage") {
      blob(W / 2, 250 + Math.sin(t * .4) * 20, 560, p.accent, .34);
      var hz = 660;
      g.save(); g.lineWidth = 1.5;
      var fl = g.createLinearGradient(0, hz, 0, H);
      fl.addColorStop(0, rgba(p.accent2, 0)); fl.addColorStop(1, rgba(p.accent2, .3));
      g.strokeStyle = fl;
      for (i = -9; i <= 9; i++) { g.beginPath(); g.moveTo(W / 2 + i * 22, hz); g.lineTo(W / 2 + i * 150, H); g.stroke(); }
      for (i = 0; i < 9; i++) { var q = ((i + t * .35) % 9) / 9, y = hz + q * q * (H - hz); g.beginPath(); g.moveTo(0, y); g.lineTo(W, y); g.stroke(); }
      g.restore();
      return;
    }
    blob(W * .15 + Math.sin(t * .31) * 120, H * .2 + Math.cos(t * .23) * 90, 520, p.accent, .42);
    blob(W * .95 + Math.cos(t * .27) * 110, H * .62 + Math.sin(t * .35) * 120, 500, p.accent2, .3);
    blob(W * .3 + Math.sin(t * .19) * 90, H * 1.02, 430, p.accent, .25);
    if (b === "bokeh" || b === "stars") for (i = 0; i < (b === "stars" ? 70 : 22); i++) {
      var r = b === "stars" ? 1 + rnd(i) * 2 : 8 + rnd(i) * 34;
      var yy = ((rnd(i + 7) * H - t * (6 + rnd(i + 3) * 18)) % H + H) % H;
      blob(rnd(i + 1) * W, yy, r * 2, p.ink, b === "stars" ? .5 + .3 * Math.sin(t * 2 + i) : .09);
    }
  }

  function finish(time) {
    var v = g.createRadialGradient(W / 2, H * .45, H * .3, W / 2, H / 2, H * .72);
    v.addColorStop(0, "rgba(0,0,0,0)"); v.addColorStop(1, "rgba(0,0,0,.55)");
    g.fillStyle = v; g.fillRect(0, 0, W, H);
    if (!grain) {
      var c = document.createElement("canvas"); c.width = c.height = 180;
      var x = c.getContext("2d"), d = x.createImageData(180, 180);
      for (var i = 0; i < d.data.length; i += 4) { d.data[i] = d.data[i + 1] = d.data[i + 2] = rnd(i) * 255; d.data[i + 3] = 12; }
      x.putImageData(d, 0, 0); grain = c;
    }
    var f = Math.floor(time * 24);
    g.save(); g.translate(-Math.floor(rnd(f) * 180), -Math.floor(rnd(f + 9) * 180));
    g.fillStyle = g.createPattern(grain, "repeat"); g.fillRect(0, 0, W + 180, H + 180); g.restore();
  }

  // position, size and opacity of an element at scene time t
  function state(e, t) {
    var s = { x: num(e.x, 0), y: num(e.y, 0), scale: num(e.scale, 1), rot: num(e.rot, 0), opacity: num(e.opacity, 1), tilt: num(e.tilt, 0), blur: num(e.blur, 0) };
    var keys = e.keys || [];
    Object.keys(s).forEach(function (k) {
      var prev = { t: num(e.at, 0), v: s[k] };
      for (var i = 0; i < keys.length; i++) {
        var key = keys[i];
        if (typeof key[k] !== "number") continue;
        if (t >= key.t) { prev = { t: key.t, v: key[k] }; s[k] = key[k]; continue; }
        var p = key.t > prev.t ? clamp((t - prev.t) / (key.t - prev.t)) : 1;
        s[k] = prev.v + (key[k] - prev.v) * (EASE[key.ease] || EASE.inout)(p);
        break;
      }
    });
    var kind = e["in"] || "none", age = t - num(e.at, 0);
    var p = clamp(age / .7), o = EASE.out(p), a = clamp(age / .35);
    if (kind === "pop") { s.scale *= .5 + .5 * EASE.back(p); s.opacity *= a; }
    if (kind === "fade") s.opacity *= clamp(age / .5);
    if (kind === "rise") { s.y += (1 - o) * 90; s.opacity *= a; }
    if (kind === "drop") { s.y -= (1 - o) * 420; s.opacity *= a; }
    if (kind === "left") { s.x -= (1 - o) * W; }
    if (kind === "right") { s.x += (1 - o) * W; }
    if (kind === "zoom") { s.scale *= 1 + (1 - o) * .9; s.opacity *= a; s.blur += (1 - o) * 14; }
    if (kind === "flip") { s.tilt += (1 - o) * 80; s.opacity *= a; }
    if (typeof e.until === "number" && e.out) {
      var q = EASE.inout(clamp((t - (e.until - .35)) / .35));
      s.opacity *= 1 - q;
      if (e.out === "rise") s.y -= q * 70;
      if (e.out === "zoom") s.scale *= 1 + q * .4;
    }
    if (e.loop === "float") { s.y += Math.sin(t * 1.7 + num(e.x, 0)) * 9; s.rot += Math.sin(t * 1.1 + num(e.y, 0)) * .8; }
    if (e.loop === "breathe") s.scale *= 1 + Math.sin(t * 2.2) * .025;
    if (e.loop === "spin") s.rot += t * 40;
    if (e.loop === "sway") s.tilt += Math.sin(t * 1.2) * 14;
    return s;
  }

  var BN = /[\u0980-\u09ff]/;
  function font(size, weight) { g.font = (weight || 700) + " " + size + "px " + (FONTS[story.font] || FONTS.sans); }
  function tracking(text, size) { if ("letterSpacing" in g) g.letterSpacing = BN.test(text) || size < 44 ? "0px" : (-size * .025) + "px"; }
  function graphemes(s) {
    return window.Intl && Intl.Segmenter ? Array.from(new Intl.Segmenter().segment(s), function (x) { return x.segment; }) : Array.from(s);
  }

  // words marked *like this* take the accent colour
  function layout(text, max) {
    var lines = [], hi = false;
    String(text).split("\n").forEach(function (part) {
      var line = [], width = 0, space = g.measureText(" ").width;
      part.split(" ").forEach(function (raw) {
        if (raw.charAt(0) === "*") hi = true;
        var word = raw.replace(/\*/g, ""), w = g.measureText(word).width;
        if (line.length && width + space + w > max) { lines.push({ words: line, w: width }); line = []; width = 0; }
        width += (line.length ? space : 0) + w;
        line.push({ s: word, w: w, hi: hi });
        if (/\*[^\w\u0980-\u09ff]*$/.test(raw) && raw.length > 1) hi = false;
      });
      lines.push({ words: line, w: width });
    });
    return lines;
  }

  function text(e, str, t, age) {
    var size = num(e.size, 56), max = num(e.w, W - 80), weight = e.weight;
    font(size, weight); tracking(str, size);
    var widest = Math.max.apply(null, String(str).replace(/\*/g, "").split(/\s+/).map(function (w) { return g.measureText(w).width; }));
    if (widest > max) { size *= max / widest; font(size, weight); tracking(str, size); }
    var lines = layout(str, max), lh = size * (BN.test(str) ? 1.4 : 1.18), n = 0;
    var space = g.measureText(" ").width, total = lines.reduce(function (a, l) { return a + l.words.join("").length; }, 0);
    var chars = e["in"] === "type" ? Math.ceil(graphemes(String(str)).length * clamp(age / num(e.secs, 1.2))) : Infinity;
    var base = fill(e.color, "ink", max, lines.length * lh);
    g.textAlign = "left";
    var sweep = sweepFill(e, t, max, lines.length * lh);
    lines.forEach(function (line, i) {
      var x = e.align === "left" ? -max / 2 : -line.w / 2, y = (i - (lines.length - 1) / 2) * lh;
      line.words.forEach(function (word) {
        var s = word.s, q = 1;
        if (e["in"] === "words") q = clamp((age - n * num(e.stagger, .11)) / .55);
        if (chars !== Infinity) { var gs = graphemes(s); s = gs.slice(0, Math.max(0, chars)).join(""); chars -= gs.length + 1; }
        n++;
        if (q > 0 && s) {
          var dy = (1 - EASE.out(q)) * size * .55;
          g.save(); g.globalAlpha *= clamp(q * 1.8);
          g.fillStyle = word.hi ? fill(e.highlight, "accent2", max, lh) : base;
          g.fillText(s, x, y + dy);
          if (sweep) { g.shadowColor = "transparent"; g.fillStyle = sweep; g.fillText(s, x, y + dy); }
          g.restore();
        }
        x += word.w + space;
      });
    });
    if ("letterSpacing" in g) g.letterSpacing = "0px";
  }

  // a band of light crossing the element once, from e.sweep seconds after it appears
  function sweepFill(e, t, w, h) {
    if (typeof e.sweep !== "number") return null;
    var p = (t - num(e.at, 0) - e.sweep) / .9;
    if (p <= 0 || p >= 1) return null;
    var cx = -w + 2 * w * EASE.inout(p), gr = g.createLinearGradient(cx - w * .25, -h * .2, cx + w * .25, h * .2);
    gr.addColorStop(0, "rgba(255,255,255,0)"); gr.addColorStop(.5, "rgba(255,255,255,.75)"); gr.addColorStop(1, "rgba(255,255,255,0)");
    return gr;
  }

  function box(w, h, r) {
    var p = new Path2D(); r = Math.max(0, Math.min(r, w / 2, h / 2));
    p.moveTo(-w / 2 + r, -h / 2);
    p.arcTo(w / 2, -h / 2, w / 2, h / 2, r); p.arcTo(w / 2, h / 2, -w / 2, h / 2, r);
    p.arcTo(-w / 2, h / 2, -w / 2, -h / 2, r); p.arcTo(-w / 2, -h / 2, w / 2, -h / 2, r);
    p.closePath(); return p;
  }

  function shadow(e) {
    if (e.glow) { g.shadowColor = rgba(e.glow === true ? (typeof e.color === "string" ? e.color : "accent") : e.glow, .9); g.shadowBlur = num(e.glowSize, 36); }
    else if (e.shadow) { g.shadowColor = "rgba(0,0,0,.5)"; g.shadowBlur = num(e.shadow, 40); g.shadowOffsetY = num(e.shadow, 40) * .45; }
  }

  function paint(e, path, t, w, h) {
    var line = num(e.stroke, 0), sw = sweepFill(e, t, w, h);
    function go(style) {
      if (line) { g.lineWidth = line; g.strokeStyle = style; g.stroke(path); }
      else { g.fillStyle = style; g.fill(path); }
    }
    shadow(e);
    go(fill(e.color, "ink", w, h));
    g.shadowColor = "transparent";
    if (e.edge) { // thin lit rim, what makes a card read as glass
      var gr = g.createLinearGradient(-w / 2, -h / 2, w / 2, h / 2);
      gr.addColorStop(0, "rgba(255,255,255,.55)"); gr.addColorStop(.4, "rgba(255,255,255,.08)"); gr.addColorStop(1, "rgba(255,255,255,.2)");
      g.lineWidth = 1.5; g.strokeStyle = gr; g.stroke(path);
    }
    if (sw) go(sw);
  }

  function particles(e, age) {
    var n = Math.min(160, num(e.n, 40)), w = num(e.w, W), h = num(e.h, H), size = num(e.size, 4), i;
    g.globalCompositeOperation = "lighter";
    g.fillStyle = color(e.color, "accent2");
    var alpha = g.globalAlpha;
    for (i = 0; i < n; i++) {
      var x, y, a, r = size * (.4 + rnd(i + 2));
      if (e.mode === "burst") {
        var q = clamp(age / (1 + rnd(i + 5) * .6)); if (q >= 1) continue;
        var ang = rnd(i) * 6.283, d = EASE.out(q) * w / 2 * (.35 + rnd(i + 1) * .65);
        x = Math.cos(ang) * d; y = Math.sin(ang) * d + q * q * 80; a = 1 - q;
      } else {
        x = (rnd(i) - .5) * w + Math.sin(age + i) * 14;
        y = h / 2 - ((rnd(i + 1) * h + age * (20 + rnd(i + 4) * 60)) % h);
        a = .25 + .6 * Math.abs(Math.sin(age * 1.5 + i));
      }
      g.globalAlpha = alpha * a * .22; g.beginPath(); g.arc(x, y, r * 3, 0, 7); g.fill();
      g.globalAlpha = alpha * a; g.beginPath(); g.arc(x, y, r, 0, 7); g.fill();
    }
  }

  // draws the element's own content around the origin
  function content(e, t, depth) {
    var age = t - num(e.at, 0), w = num(e.w, 100), h = num(e.h, 100);
    var drawn = e["in"] === "draw" ? EASE.inout(clamp(age / num(e.secs, .9))) : 1;
    g.lineCap = g.lineJoin = "round"; g.textBaseline = "middle"; g.textAlign = "center";
    if (e.type === "text") {
      shadow(e); text(e, e.text, t, age);
    } else if (e.type === "number") {
      var v = num(e.from, 0) + (num(e.to, 0) - num(e.from, 0)) * EASE.inout(clamp(age / num(e.secs, 1.4)));
      var d = num(e.decimals, 0), size = num(e.size, 120);
      var str = (e.prefix || "") + v.toLocaleString("en-US", { minimumFractionDigits: d, maximumFractionDigits: d }) + (e.suffix || "");
      font(size, e.weight || 800); tracking(str, size); shadow(e);
      g.fillStyle = fill(e.color, "ink", g.measureText(str).width, size); g.fillText(str, 0, 0);
      if ("letterSpacing" in g) g.letterSpacing = "0px";
    } else if (e.type === "rect") {
      paint(e, box(w, h, num(e.r, 0)), t, w, h);
    } else if (e.type === "circle") {
      var r = num(e.r, 50), c = new Path2D();
      c.arc(0, 0, r, -Math.PI / 2, -Math.PI / 2 + Math.PI * 2 * drawn);
      paint(e, c, t, r * 2, r * 2);
    } else if (e.type === "path" && e.d) {
      if (drawn < 1 && e.stroke) g.setLineDash([drawn * num(e.length, 1500), num(e.length, 1500)]);
      paint(e, new Path2D(String(e.d)), t, w, h);
    } else if (e.type === "line") {
      var x2 = num(e.x2, 100) * drawn, y2 = num(e.y2, 0) * drawn, lw = num(e.stroke, 6);
      var p = new Path2D(); p.moveTo(0, 0); p.lineTo(x2, y2);
      if (e.arrow) {
        var a = Math.atan2(y2, x2), n = lw * 3;
        p.moveTo(x2 - n * Math.cos(a - .6), y2 - n * Math.sin(a - .6)); p.lineTo(x2, y2);
        p.lineTo(x2 - n * Math.cos(a + .6), y2 - n * Math.sin(a + .6));
      }
      shadow(e); g.lineWidth = lw; g.strokeStyle = color(e.color, "ink"); g.stroke(p);
    } else if (e.type === "particles") {
      particles(e, age);
    } else if (e.type === "image") {
      var im = pics[e.src];
      if (im && im.complete && im.naturalWidth) {
        shadow(e);
        if (e.r) { if (e.shadow || e.glow) { g.fillStyle = "#000"; g.fill(box(w, h, e.r)); g.shadowColor = "transparent"; } g.clip(box(w, h, e.r)); }
        g.drawImage(im, -w / 2, -h / 2, w, h);
      }
    } else if (e.type === "group") {
      var m = e.mask;
      if (m) {
        if (m.d) g.clip(new Path2D(String(m.d)));
        else if (m.circle) { var mc = new Path2D(); mc.arc(0, 0, m.circle, 0, 7); g.clip(mc); }
        else g.clip(box(num(m.w, w), num(m.h, h), num(m.r, 0)));
      }
      (e.els || []).forEach(function (child) { element(child, t, depth + 1); });
    }
  }

  // pseudo-3D turn around the vertical axis: render flat, redraw in strips with perspective, then place once
  var buffers = new WeakMap();
  function canvas(w, h) { var c = document.createElement("canvas"); c.width = w; c.height = h; return c; }
  function tilted(e, t, depth, deg) {
    var w = num(e.w, 400), h = num(e.h, 400), pad = 80, W2 = w + pad * 2, H2 = h + pad * 2;
    var b = buffers.get(e);
    if (!b) buffers.set(e, b = { flat: canvas(W2, H2), turned: canvas(Math.ceil(W2 * 1.2), Math.ceil(H2 * 1.8)) });
    var main = g; g = b.flat.getContext("2d");
    g.setTransform(1, 0, 0, 1, 0, 0); g.clearRect(0, 0, W2, H2); g.save(); g.translate(W2 / 2, H2 / 2);
    content(e, t, depth);
    g.restore(); g = main;
    var a = Math.max(-85, Math.min(85, deg)) * Math.PI / 180, f = 1100, N = 80, sw = W2 / N;
    var out = b.turned.getContext("2d"), cx = b.turned.width / 2, cy = b.turned.height / 2;
    out.clearRect(0, 0, b.turned.width, b.turned.height);
    function at(x) { var k = f / (f + x * Math.sin(a)); return { x: x * Math.cos(a) * k, k: k }; }
    for (var i = 0; i < N; i++) {
      var l = at(i * sw - W2 / 2), r = at((i + 1) * sw - W2 / 2), k = (l.k + r.k) / 2;
      // whole-pixel edges: strips touch without overlapping, so translucent parts show no seams
      var x0 = Math.round(cx + l.x), x1 = Math.round(cx + r.x);
      if (x1 > x0) out.drawImage(b.flat, i * sw, 0, sw, H2, x0, cy - H2 * k / 2, x1 - x0, H2 * k);
    }
    g.drawImage(b.turned, -cx, -cy);
  }

  function element(e, t, depth, from) {
    if (!e || depth > 6) return;
    var at = num(e.at, 0);
    if (!from && (t < at || (typeof e.until === "number" && t >= e.until))) return;
    var s = state(e, t);
    if (from) ["x", "y", "scale", "rot", "opacity", "tilt"].forEach(function (k) { s[k] = from.s[k] + (s[k] - from.s[k]) * from.p; });
    var was = state(e, Math.max(at, t - 1 / 30)), dx = was.x - s.x, dy = was.y - s.y;
    var ghosts = !from && depth === 0 && Math.hypot(dx, dy) > 18 ? 4 : 0;
    for (var i = ghosts; i >= 0; i--) {
      g.save();
      g.translate(s.x + dx * i / 4, s.y + dy * i / 4);
      g.rotate(s.rot * Math.PI / 180);
      g.scale(Math.max(.001, s.scale), Math.max(.001, s.scale));
      g.globalAlpha *= clamp(s.opacity) * (i ? .16 : 1);
      if (s.blur > .4) g.filter = "blur(" + s.blur.toFixed(1) + "px)";
      if (e.blend === "add") g.globalCompositeOperation = "lighter";
      g.fillStyle = g.strokeStyle = color(typeof e.color === "string" ? e.color : null, "ink");
      if (Math.abs(s.tilt) > .5) tilted(e, t, depth, s.tilt); else content(e, t, depth);
      g.restore();
    }
  }

  // slow push by default; an element's depth (0 = pinned, 1 = normal, 2 = near) sets how much it follows
  function camera(sc, t) {
    var c = sc.cam || {}, p = EASE.inout(clamp(t / sc.dur)) * .7 + clamp(t / sc.dur) * .3;
    function lerp(v, a, b) { v = Array.isArray(v) ? v : [a, b]; return num(v[0], a) + (num(v[1], a) - num(v[0], a)) * p; }
    return { zoom: lerp(c.zoom, 1, 1.07), x: lerp(c.x, 0, 0), y: lerp(c.y, 0, 0) };
  }

  function byId(sc, id) { return sc && id ? sc.els.filter(function (e) { return e.id === id; })[0] : null; }

  // prev: the scene being left or entered, used to carry elements sharing an id across the cut
  function scene(sc, t, prev, skip) {
    var c = camera(sc, t);
    sc.els.forEach(function (e) {
      if (skip && byId(skip, e.id)) return;
      var d = num(e.depth, 1), z = 1 + (c.zoom - 1) * d, old = byId(prev, e.id), from = null;
      if (old && t < CARRY) {
        var s = state(old, prev.dur), pc = camera(prev, prev.dur), pz = 1 + (pc.zoom - 1) * d;
        // previous screen position expressed in this scene's camera space
        s.x = ((s.x - W / 2) * pz - pc.x * d + c.x * d) / z + W / 2;
        s.y = ((s.y - H / 2) * pz - pc.y * d + c.y * d) / z + H / 2;
        s.scale *= pz / z;
        from = { s: s, p: EASE.inout(clamp(t / CARRY)) };
      }
      g.save();
      g.translate(W / 2 - c.x * d, H / 2 - c.y * d); g.scale(z, z); g.translate(-W / 2, -H / 2);
      element(e, t, 0, from);
      g.restore();
    });
  }

  function caption(sc, t) {
    if (!story.captions || !sc.say) return;
    var words = String(sc.say).split(/\s+/).filter(Boolean), per = 4, pos = clamp(t / sc.dur) * words.length;
    var cur = Math.min(words.length - 1, Math.floor(pos));
    if (sc.wordAt) for (cur = 0; cur < words.length - 1 && sc.wordAt[cur + 1] <= t;) cur++; // synced to the voice
    var first = cur - cur % per;
    var page = words.slice(first, first + per), size = 36;
    font(size, 700); tracking("", 0);
    var space = g.measureText(" ").width, full = g.measureText(page.join(" ")).width;
    if (full > W - 120) { size *= (W - 120) / full; font(size, 700); space = g.measureText(" ").width; full = W - 120; }
    g.save();
    g.textAlign = "left"; g.textBaseline = "middle";
    g.translate(0, 872);
    g.fillStyle = "rgba(6,7,14,.62)"; g.translate(W / 2, 0); g.fill(box(full + 52, 70, 35)); g.translate(-W / 2, 0);
    var x = (W - full) / 2;
    page.forEach(function (word, i) {
      g.fillStyle = first + i === cur ? color("accent2") : first + i < cur ? "#fff" : "rgba(255,255,255,.45)";
      g.fillText(word, x, 2);
      x += g.measureText(word).width + space;
    });
    g.restore();
  }

  function logo(sc) {
    var im = sc.logo && pics.logo;
    if (!im || !im.complete || !im.naturalWidth) return;
    var k = 150 / Math.max(im.naturalWidth, im.naturalHeight), w = im.naturalWidth * k, h = im.naturalHeight * k;
    g.drawImage(im, (W - w) / 2, 60, w, h);
  }

  function draw(time) {
    var i = 0, t = Math.max(0, Math.min(time, duration() - .001));
    while (t >= story.scenes[i].dur) t -= story.scenes[i++].dur;
    var sc = story.scenes[i], prev = story.scenes[i - 1], kind = sc.transition || "fade";
    var p = prev && kind !== "cut" ? EASE.inout(clamp(t / TRANS)) : 1;
    g.save(); g.clearRect(0, 0, W, H);
    if (story.mode === "3d") { draw3d(i, t); logo(sc); caption(sc, t); g.restore(); return; }
    backdrop(time);
    if (p < 1) {
      g.save();
      if (kind === "slide") g.translate(-W * p, 0);
      else if (kind === "zoom") { g.translate(W / 2, H / 2); g.scale(1 + p * .8, 1 + p * .8); g.translate(-W / 2, -H / 2); g.globalAlpha = clamp(1 - p * 1.6); }
      else if (kind === "wipe") { var cut = new Path2D(), edge = (W + 260) * p - 130; cut.moveTo(edge + 130, 0); cut.lineTo(W + 300, 0); cut.lineTo(W + 300, H); cut.lineTo(edge - 130, H); g.clip(cut); }
      else g.globalAlpha = clamp(1 - p * 1.7);
      scene(prev, prev.dur - .001, null, sc);
      g.restore();
    }
    g.save();
    if (p < 1) {
      if (kind === "slide") g.translate(W * (1 - p), 0);
      else if (kind === "wipe") { var keep = new Path2D(), ed = (W + 260) * p - 130; keep.moveTo(-300, 0); keep.lineTo(ed + 130, 0); keep.lineTo(ed - 130, H); keep.lineTo(-300, H); g.clip(keep); }
    }
    // carried elements must not fade with the rest of the incoming scene
    if (p < 1 && (kind === "fade" || kind === "zoom")) {
      var carried = sc.els.filter(function (e) { return byId(prev, e.id); });
      g.save(); g.globalAlpha = clamp(p * 1.7 - .5);
      scene(Object.assign({}, sc, { els: sc.els.filter(function (e) { return carried.indexOf(e) < 0; }) }), t, null);
      g.restore();
      scene(Object.assign({}, sc, { els: carried }), t, prev);
    } else scene(sc, t, prev);
    g.restore();
    finish(time);
    logo(sc);
    caption(sc, t);
    g.restore();
  }

  function cues(srt) {
    function sec(h, m, s, ms) { return +h * 3600 + +m * 60 + +s + +(ms + "00").slice(0, 3) / 1000; }
    var out = [];
    String(srt).replace(/\r/g, "").split(/\n\s*\n/).forEach(function (block) {
      var lines = block.split("\n");
      for (var i = 0; i < lines.length; i++) {
        var m = /(\d+):(\d+):(\d+)[,.](\d+)\s*-->\s*(\d+):(\d+):(\d+)[,.](\d+)/.exec(lines[i]);
        if (!m) continue;
        var text = lines.slice(i + 1).join(" ").replace(/<[^>]*>/g, "").trim();
        if (text) out.push({ from: sec(m[1], m[2], m[3], m[4]), to: sec(m[5], m[6], m[7], m[8]), text: text });
        break;
      }
    });
    return out.sort(function (a, b) { return a.from - b.from; });
  }
  function words(s) { return String(s || "").split(/\s+/).filter(Boolean); }
  function bare(w) { return w.toLowerCase().replace(/[^\p{L}\p{M}\p{N}]/gu, ""); }

  // when each script word is spoken: matching words take the SRT time, the rest sit between their neighbours
  function align(script, spoken) {
    var n = script.length, m = spoken.length, i, j, at = new Array(n), hits = 0;
    var a = script.map(bare), b = spoken.map(function (w) { return bare(w.s); });
    var best = []; for (i = 0; i <= n; i++) best.push(new Int32Array(m + 1));
    for (i = n - 1; i >= 0; i--) for (j = m - 1; j >= 0; j--)
      best[i][j] = a[i] && a[i] === b[j] ? best[i + 1][j + 1] + 1 : Math.max(best[i + 1][j], best[i][j + 1]);
    for (i = 0, j = 0; i < n && j < m;) {
      if (a[i] && a[i] === b[j]) { at[i] = spoken[j].t; hits++; i++; j++; }
      else if (best[i + 1][j] >= best[i][j + 1]) i++; else j++;
    }
    var share = n ? hits / n : 0;
    // hardly anything matches (other alphabet, say): spread the script evenly over the spoken words
    if (share < .3) at = script.map(function (w, k) { return spoken[Math.floor(k * m / n)].t; });
    var end = spoken[m - 1].end;
    for (i = 0; i < n; i++) {
      if (at[i] !== undefined) continue;
      for (j = i; j < n && at[j] === undefined; j++);
      var lo = i ? at[i - 1] : spoken[0].t, hi = j < n ? at[j] : end;
      for (var k = i; k < j; k++) at[k] = lo + (hi - lo) * (k - i + (i ? 1 : 0)) / (j - i + (i ? 1 : 0));
    }
    return { at: at, share: share };
  }

  // element times were written for the old length; squeeze them when a scene gets shorter
  function squeeze(els, k) {
    (els || []).forEach(function (e) {
      if (!e) return;
      ["at", "until", "sweep"].forEach(function (p) { if (typeof e[p] === "number") e[p] *= k; });
      (e.keys || []).forEach(function (key) { key.t *= k; });
      squeeze(e.els, k);
    });
  }

  // a copy of the story whose scenes follow the voice. length: audio seconds, if known
  function retime(source, srt, length) {
    var s = JSON.parse(JSON.stringify(source)), list = cues(srt), spoken = [];
    if (!list.length) throw new Error("SRT te kono line pai nai");
    list.forEach(function (c) {
      var w = words(c.text), chars = w.join("").length || 1, done = 0;
      w.forEach(function (x) {
        var t = c.from + (c.to - c.from) * done / chars; done += x.length;
        spoken.push({ s: x, t: t, end: c.from + (c.to - c.from) * done / chars });
      });
    });
    var script = [], first = s.scenes.map(function (sc) { var i = script.length; script.push.apply(script, words(sc.say)); return i; });
    if (!script.length) throw new Error("story te kono line nai");
    var m = align(script, spoken);
    function frame(t) { return Math.round(t * 30) / 30; }
    var starts = [], MIN = .5;
    s.scenes.forEach(function (sc, i) {
      var t = !i ? 0 : words(sc.say).length ? m.at[first[i]] - .08 : first[i] < script.length ? (starts[i - 1] + m.at[first[i]]) / 2 : list[list.length - 1].to;
      starts.push(i ? Math.max(frame(t), starts[i - 1] + MIN) : 0);
    });
    var end = Math.max(frame(Math.max(list[list.length - 1].to + .3, length || 0)), starts[starts.length - 1] + MIN);
    s.scenes.forEach(function (sc, i) {
      var dur = frame((i + 1 < starts.length ? starts[i + 1] : end) - starts[i]);
      if (dur < sc.dur) squeeze(sc.els, dur / sc.dur);
      sc.dur = dur;
      sc.wordAt = words(sc.say).map(function (w, k) { return Math.max(0, m.at[first[i] + k] - starts[i]); });
    });
    return { story: s, share: m.share };
  }

  // sound effects that follow what is on screen: [{t, name}]. A scene may name its own with "sfx".
  var SOUNDS = ["whoosh_short", "pop_soft", "pop_b", "money", "bell_pop", "riser_burst", "click"];
  var BYKIND = { coins: "money", confetti: "bell_pop", crash: "riser_burst", burst: "riser_burst", shock: "riser_burst" };
  function sounds(s) {
    var out = [], at = 0;
    (s.scenes || []).forEach(function (sc, i) {
      var own = SOUNDS.indexOf(sc.sfx) >= 0 ? sc.sfx : BYKIND[sc.kind] || (sc.overlay && BYKIND[sc.overlay.kind]) || (sc.title ? "pop_b" : i ? "whoosh_short" : "");
      if (own && sc.sfx !== "none") out.push({ t: at, name: own });
      (sc.els || []).forEach(function (e) {
        var name = e["in"] === "pop" ? "pop_soft" : e.type === "number" ? "click" : "";
        if (name) out.push({ t: at + Math.max(0, num(e.at, 0)), name: name });
      });
      at += sc.dur;
    });
    out.sort(function (a, b) { return a.t - b.t; });
    var last = -1;
    return out.filter(function (c) { if (c.t - last < .25 || c.t >= at) return false; last = c.t; return true; });
  }

  return { sounds: sounds, retime: retime, load: load, ready: ready, draw: draw, duration: duration };
})();
