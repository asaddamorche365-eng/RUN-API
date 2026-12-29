// Draws a story.json (skill/story-format.md) on a canvas. draw(t) is pure, so preview and export match.
var Player = (function () {
  var W = 720, H = 960;
  var FONTS = { sans: "sans-serif", serif: "serif", mono: "monospace", round: "'Comic Neue','Baloo 2',casual,sans-serif" };
  var EASE = {
    linear: function (p) { return p; },
    out: function (p) { return 1 - Math.pow(1 - p, 3); },
    inout: function (p) { return p < .5 ? 4 * p * p * p : 1 - Math.pow(-2 * p + 2, 3) / 2; },
    back: function (p) { var c = 1.70158; return 1 + (c + 1) * Math.pow(p - 1, 3) + c * Math.pow(p - 1, 2); }
  };
  var TRANS = .35;
  var g, story, pics = {};

  function num(v, d) { return typeof v === "number" && isFinite(v) ? v : d; }
  function clamp(p) { return p < 0 ? 0 : p > 1 ? 1 : p; }
  function color(c, d) { c = c || d; return story.palette[c] || c; }

  function check(s) {
    if (!s || !Array.isArray(s.scenes) || !s.scenes.length) throw new Error("scenes nai");
    s.scenes.forEach(function (sc, i) {
      if (!(sc.dur > 0)) throw new Error("scene " + (i + 1) + ": dur nai");
      if (!Array.isArray(sc.els)) throw new Error("scene " + (i + 1) + ": els nai");
    });
    s.palette = Object.assign({ bg: "#111111", bg2: "#222222", ink: "#ffffff", accent: "#ffcc33", accent2: "#33ccff" }, s.palette);
    return s;
  }

  function load(canvas, s) {
    story = check(s);
    canvas.width = W; canvas.height = H;
    g = canvas.getContext("2d");
    pics = {};
    Object.keys(story.images || {}).forEach(function (k) {
      // only embedded pictures: a story never makes the player reach the network
      if (String(story.images[k]).indexOf("data:image/") !== 0) return;
      var im = new Image(); im.src = story.images[k]; pics[k] = im;
    });
    return duration();
  }

  function duration() { return story.scenes.reduce(function (a, s) { return a + s.dur; }, 0); }

  function backdrop(t) {
    var p = story.palette, i, x, y;
    var grad = g.createLinearGradient(0, 0, 0, H);
    grad.addColorStop(0, p.bg); grad.addColorStop(1, p.bg2);
    g.fillStyle = grad; g.fillRect(0, 0, W, H);
    g.save(); g.fillStyle = g.strokeStyle = p.ink; g.globalAlpha = .07; g.lineWidth = 2;
    var b = story.backdrop;
    if (b === "grid") {
      for (x = (t * 12) % 60; x < W; x += 60) g.fillRect(x, 0, 2, H);
      for (y = (t * 12) % 60; y < H; y += 60) g.fillRect(0, y, W, 2);
    } else if (b === "dots") {
      for (x = 20; x < W; x += 44) for (y = (t * 10) % 44; y < H; y += 44) { g.beginPath(); g.arc(x, y, 4, 0, 7); g.fill(); }
    } else if (b === "orbs") {
      for (i = 0; i < 6; i++) { g.beginPath(); g.arc((i * 197) % W + Math.sin(t * .5 + i) * 50, (i * 331) % H + Math.cos(t * .4 + i) * 50, 70 + i * 18, 0, 7); g.fill(); }
    } else if (b === "waves") {
      for (i = 0; i < 7; i++) { g.beginPath(); for (x = 0; x <= W; x += 20) g.lineTo(x, 120 + i * 140 + Math.sin(x / 90 + t * 1.4 + i) * 24); g.stroke(); }
    } else if (b === "rays") {
      for (i = 0; i < 14; i++) { g.beginPath(); g.moveTo(W / 2, H / 2); var a = i * Math.PI / 7 + t * .08; g.arc(W / 2, H / 2, 900, a, a + .2); g.fill(); }
    } else if (b === "stars") {
      for (i = 0; i < 90; i++) { g.globalAlpha = .15 + .25 * Math.abs(Math.sin(t + i)); g.beginPath(); g.arc((i * .61803 % 1) * W, (i * .75488 % 1) * H, 1 + i % 3, 0, 7); g.fill(); }
    }
    g.restore();
  }

  // position, size and opacity of an element at scene time t
  function state(e, t) {
    var s = { x: num(e.x, 0), y: num(e.y, 0), scale: num(e.scale, 1), rot: num(e.rot, 0), opacity: num(e.opacity, 1) };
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
    return s;
  }

  function wrap(text, w) {
    var lines = [];
    String(text).split("\n").forEach(function (part) {
      var line = "";
      part.split(" ").forEach(function (word) {
        var next = line ? line + " " + word : word;
        if (line && g.measureText(next).width > w) { lines.push(line); line = word; } else line = next;
      });
      lines.push(line);
    });
    return lines;
  }

  function font(size, weight) { g.font = (weight || 800) + " " + size + "px " + (FONTS[story.font] || FONTS.sans); }

  function paint(e) { if (e.stroke) { g.lineWidth = e.stroke; g.stroke(); } else g.fill(); }

  function element(e, t, depth) {
    if (!e || depth > 6) return;
    var at = num(e.at, 0);
    if (t < at || (typeof e.until === "number" && t >= e.until)) return;
    var s = state(e, t), age = t - at, kind = e["in"] || "none";
    var p = kind === "none" ? 1 : clamp(age / (kind === "type" || kind === "draw" ? .8 : .45));
    var o = EASE.out(p);
    if (kind === "pop") s.scale *= EASE.back(p);
    if (kind === "slam") { s.scale *= 1 + (1 - o) * 1.6; s.opacity *= o; }
    if (kind === "fade") s.opacity *= p;
    if (kind === "rise") { s.y += (1 - o) * 120; s.opacity *= o; }
    if (kind === "left") s.x -= (1 - o) * W;
    if (kind === "right") s.x += (1 - o) * W;
    if (e.loop === "float") s.y += Math.sin(t * 2.4 + s.x) * 10;
    if (e.loop === "pulse") s.scale *= 1 + Math.sin(t * 6) * .06;
    if (e.loop === "spin") s.rot += t * 90;
    if (e.loop === "shake") s.rot += Math.sin(t * 22) * 4;

    g.save();
    g.translate(s.x, s.y);
    g.rotate(s.rot * Math.PI / 180);
    g.scale(Math.max(.001, s.scale), Math.max(.001, s.scale));
    g.globalAlpha *= clamp(s.opacity);
    g.fillStyle = g.strokeStyle = color(e.color, "ink");
    g.lineCap = g.lineJoin = "round";
    g.textAlign = "center"; g.textBaseline = "middle";
    var w = num(e.w, 100), h = num(e.h, 100), size = num(e.size, 48);
    if (e.type === "text") {
      font(size, e.weight);
      var lines = wrap(e.text, num(e.w, W - 80));
      var left = kind === "type" ? Math.ceil(String(e.text).length * p) : Infinity;
      lines.forEach(function (line, i) {
        var part = left === Infinity ? line : Array.from(line).slice(0, Math.max(0, left)).join("");
        left -= line.length + 1;
        g.fillText(part, 0, (i - (lines.length - 1) / 2) * size * 1.2);
      });
    } else if (e.type === "number") {
      font(size, e.weight);
      var v = num(e.from, 0) + (num(e.to, 0) - num(e.from, 0)) * EASE.out(clamp(age / num(e.secs, 1.2)));
      var d = num(e.decimals, 0);
      g.fillText((e.prefix || "") + v.toLocaleString("en-US", { minimumFractionDigits: d, maximumFractionDigits: d }) + (e.suffix || ""), 0, 0);
    } else if (e.type === "rect") {
      var r = Math.min(num(e.r, 0), w / 2, h / 2);
      g.beginPath();
      g.moveTo(-w / 2 + r, -h / 2);
      g.arcTo(w / 2, -h / 2, w / 2, h / 2, r); g.arcTo(w / 2, h / 2, -w / 2, h / 2, r);
      g.arcTo(-w / 2, h / 2, -w / 2, -h / 2, r); g.arcTo(-w / 2, -h / 2, w / 2, -h / 2, r);
      g.closePath(); paint(e);
    } else if (e.type === "circle") {
      g.beginPath();
      g.arc(0, 0, num(e.r, 50), -Math.PI / 2, -Math.PI / 2 + Math.PI * 2 * (kind === "draw" ? o : 1));
      paint(e);
    } else if (e.type === "line") {
      var k = kind === "draw" ? o : 1, x2 = num(e.x2, 100) * k, y2 = num(e.y2, 0) * k;
      g.lineWidth = num(e.stroke, 6);
      g.beginPath(); g.moveTo(0, 0); g.lineTo(x2, y2); g.stroke();
      if (e.arrow) {
        var a = Math.atan2(y2, x2), n = g.lineWidth * 3;
        g.beginPath(); g.moveTo(x2 - n * Math.cos(a - .6), y2 - n * Math.sin(a - .6)); g.lineTo(x2, y2);
        g.lineTo(x2 - n * Math.cos(a + .6), y2 - n * Math.sin(a + .6)); g.stroke();
      }
    } else if (e.type === "poly" && Array.isArray(e.points)) {
      g.beginPath();
      e.points.forEach(function (q) { g.lineTo(q[0], q[1]); });
      g.closePath(); paint(e);
    } else if (e.type === "emoji") {
      g.font = size + "px sans-serif";
      g.fillText(e.text, 0, 0);
    } else if (e.type === "image") {
      var im = pics[e.src];
      if (im && im.complete && im.naturalWidth) g.drawImage(im, -w / 2, -h / 2, w, h);
    } else if (e.type === "group") {
      (e.els || []).forEach(function (child) { element(child, t, depth + 1); });
    }
    g.restore();
  }

  function scene(sc, t) { sc.els.forEach(function (e) { element(e, t, 0); }); }

  function caption(sc, t) {
    if (!story.captions || !sc.say) return;
    var words = String(sc.say).split(/\s+/), per = 3, pages = Math.ceil(words.length / per);
    var page = Math.min(pages - 1, Math.floor(t / sc.dur * pages));
    var text = words.slice(page * per, page * per + per).join(" ");
    font(46, 800);
    g.textAlign = "center"; g.textBaseline = "middle"; g.lineJoin = "round";
    var size = Math.min(46, 46 * (W - 80) / Math.max(1, g.measureText(text).width));
    font(size, 800);
    g.lineWidth = 10; g.strokeStyle = "#000"; g.strokeText(text, W / 2, 860);
    g.fillStyle = "#fff"; g.fillText(text, W / 2, 860);
  }

  function draw(time) {
    var i = 0, t = Math.max(0, Math.min(time, duration() - .001));
    while (t >= story.scenes[i].dur) t -= story.scenes[i++].dur;
    var sc = story.scenes[i], kind = sc.transition || "cut";
    var p = i && kind !== "cut" ? EASE.inout(clamp(t / TRANS)) : 1;
    backdrop(time);
    if (p < 1) {
      var prev = story.scenes[i - 1];
      g.save();
      if (kind === "slide") g.translate(-W * p, 0);
      else if (kind === "wipe") { g.beginPath(); g.rect(W * p, 0, W, H); g.clip(); }
      else g.globalAlpha = 1 - p;
      scene(prev, prev.dur);
      g.restore();
    }
    g.save();
    if (p < 1) {
      if (kind === "slide") g.translate(W * (1 - p), 0);
      else if (kind === "wipe") { g.beginPath(); g.rect(0, 0, W * p, H); g.clip(); }
      else if (kind === "zoom") { g.translate(W / 2, H / 2); g.scale(.7 + .3 * p, .7 + .3 * p); g.translate(-W / 2, -H / 2); g.globalAlpha = p; }
      else g.globalAlpha = p;
    }
    scene(sc, t);
    g.restore();
    caption(sc, t);
  }

  return { load: load, draw: draw, duration: duration };
})();
