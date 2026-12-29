// Post -> style + script (user approves or asks for changes) -> story.json -> preview
var Studio = (function () {
  var $ = function (id) { return document.getElementById(id); };
  // USD per 1M tokens in / out (PLAN.md, seen 2026-12-29); search is per 1000 calls
  var MODELS = { "gpt-6.3-astra": [8, 40], "gpt-6.2-sol": [2, 10], "gpt-6-luna": [.1, .5] }, SEARCH = 10;
  var waiting = {}, seq = 0, shot = "", logo = "", plan = null, project = null, used = { input: 0, cached: 0, output: 0, searches: 0, cost: 0 };

  var PLANNER = "You are the director of short vertical videos made from a social post.\n" +
    "Read the post (and screenshot). " +
    "Then pick the ONE style that makes this post most fun to watch. Possibilities, not a limit: character story with a twist, " +
    "funny or chaotic skit, blocky game-world story (\"in this town there is one strange rule\"), anime drama, two friends talking, " +
    "casual sloppy rant about the project, deep emotional story, straight promotion, anything better.\n" +
    "Prefer characters and a story over text cards. Original characters only. Open with a hook in the first line. " +
    "Numbers and claims only from the post or a source you found. Write the lines in the language the post is written in " +
    "(Banglish stays Banglish). 15 to 45 seconds.\n" +
    "Answer with only one JSON object: {\"style\":\"\",\"why\":\"one short Banglish sentence\",\"title\":\"\"," +
    "\"characters\":[{\"name\":\"\",\"look\":\"\"}],\"lines\":[{\"who\":\"name or narrator\",\"text\":\"\",\"action\":\"what we see\"}]," +
    "\"sources\":[\"url\"],\"needs\":[\"Banglish: a logo or fact you still need from the user\"]}\n" +
    "needs is empty unless something would really improve the video. Never guess a missing fact.";

  function reply(id, ok, text) {
    var w = waiting[id]; delete waiting[id];
    if (w) ok ? w[0](text) : w[1](new Error(text));
  }
  function native_(name) {
    var args = [].slice.call(arguments, 1).filter(function (x) { return x !== null; });
    return new Promise(function (ok, no) {
      waiting[++seq] = [ok, no];
      window.Native[name].apply(window.Native, [seq].concat(args));
    });
  }
  function progress(text) { $("status").textContent = text; }

  function count(r) {
    var u = r.usage || {}, price = MODELS[r.model] || MODELS[$("model").value];
    var n = (r.output || []).filter(function (o) { return o.type === "web_search_call" && (!o.action || o.action.type === "search"); }).length;
    used.input += u.input_tokens || 0; used.output += u.output_tokens || 0;
    used.cached += (u.input_tokens_details || {}).cached_tokens || 0; used.searches += n;
    used.cost += ((u.input_tokens || 0) * price[0] + (u.output_tokens || 0) * price[1]) / 1e6 + n * SEARCH / 1000;
    $("usage").textContent = "Tokens: in " + used.input + " (cached " + used.cached + "), out " + used.output +
      " · search " + used.searches + " · ~$" + used.cost.toFixed(3);
  }

  function textOf(r) {
    var out = "";
    (r.output || []).forEach(function (o) { (o.content || []).forEach(function (c) { if (c.type === "output_text") out += c.text; }); });
    return out;
  }
  function parse(s) {
    var a = s.indexOf("{"), b = s.lastIndexOf("}");
    if (a < 0 || b < a) throw new Error("JSON pai nai");
    return JSON.parse(s.slice(a, b + 1));
  }

  function ask(instructions, input, search) {
    var left = window.Native.budgetLeft();
    if (left < 8000) return Promise.reject(new Error("Ajker token budget shesh"));
    var content = [{ type: "input_text", text: input }];
    if (shot) content.push({ type: "input_image", image_url: shot });
    var body = { model: $("model").value, instructions: instructions, input: [{ role: "user", content: content }],
      stream: true, store: false, max_output_tokens: Math.min(20000, left) };
    if (search) body.tools = [{ type: "web_search" }];
    return native_("call", JSON.stringify(body)).then(function (raw) {
      var r = JSON.parse(raw);
      count(r);
      if (r.status !== "completed") throw new Error((r.error && r.error.message) || "uttor purota ashe nai");
      return textOf(r);
    });
  }

  function busy(on) { ["go", "yes", "change"].forEach(function (id) { $(id).disabled = on; }); }
  function run(job) {
    if (!window.Native.hasKey()) return progress("Age Chat settings e OpenAI key dao");
    busy(true); progress("AI bhabche...");
    job().catch(function (e) { progress("Hoy nai: " + e.message); }).then(function () { busy(false); });
  }

  function showPlan() {
    var lines = (plan.lines || []).map(function (l) { return l.who + ": " + l.text + (l.action ? "\n   (" + l.action + ")" : ""); });
    var cast = (plan.characters || []).map(function (c) { return c.name + " — " + c.look; });
    $("plan").textContent = "Style: " + plan.style + "\n" + (plan.why || "") + "\n\n" + plan.title +
      (cast.length ? "\n\n" + cast.join("\n") : "") + "\n\n" + lines.join("\n") +
      (plan.sources && plan.sources.length ? "\n\nSource:\n" + plan.sources.join("\n") : "");
    $("needs").textContent = (plan.needs || []).length ? "Ei gula lagbe (dile bhalo hoy):\n• " + plan.needs.join("\n• ") : "";
    $("review").hidden = false;
  }

  function direct(change) {
    var post = $("post").value.trim();
    if (!post) return progress("Age post lekho");
    run(function () {
      var input = "POST:\n" + post;
      if (change) input += "\n\nCURRENT PLAN:\n" + JSON.stringify(plan) + "\n\nUSER WANTS THIS CHANGED (keep the rest):\n" + change;
      var on = $("search").checked;
      var rule = on ? "Search only for facts you need about a named project or product."
        : "Web search is OFF. Ask the user in needs for every fact you lack; do not invent it.";
      return ask(PLANNER + "\n" + rule, input, on).then(function (s) {
        var next = parse(s);
        if (!next.style || !Array.isArray(next.lines) || !next.lines.length) throw new Error("script pai nai, abar try koro");
        plan = next; showPlan(); $("note").value = "";
        progress("Dekho. Thik thakle Continue, na hole ki bodlabo lekho.");
      });
    });
  }

  // swaps https pictures for embedded ones; a picture that fails is dropped
  function embed(story) {
    var images = story.images || {};
    return Promise.all(Object.keys(images).map(function (k) {
      if (String(images[k]).indexOf("data:image/") === 0) return null;
      return native_("image", String(images[k])).then(function (d) { images[k] = d; }, function () { delete images[k]; });
    })).then(function () { return story; });
  }

  // trial draw on a hidden canvas, middle and end of every scene
  function verify(story) {
    try {
      var t = 0;
      Player.load(document.createElement("canvas"), story);
      story.scenes.forEach(function (sc) { Player.draw(t + sc.dur * .5); Player.draw(t + sc.dur - .01); t += sc.dur; });
    } finally {
      window.restoreStory();
    }
  }

  function animate() {
    run(function () {
      var skill;
      return Promise.resolve($("mode").value === "3d" ? window.SKILL3D : window.SKILL).then(function (s) {
        skill = s;
        var input = "POST:\n" + $("post").value.trim() + "\n\nAPPROVED PLAN (follow its style, characters and lines):\n" + JSON.stringify(plan) +
          (logo ? "\n\nThe user gave a logo (images key \"logo\"): show it where it fits; in a 3d story set \"logo\":true on those scenes." : "");
        return ask(skill, input, false);
      }).then(function (answer) {
        function load(s) { var story = parse(s); if (logo) (story.images = story.images || {}).logo = logo; verify(story); return story; }
        try { return load(answer); } catch (e) {
          progress("Ekta vul ache, thik korchi...");
          return ask(skill, "This story.json failed with: " + e.message + "\nReturn the whole corrected JSON only.\n\n" + answer, false).then(load);
        }
      }).then(embed).then(function (story) {
        window.openStory(story);
        project = project || String(Date.now());
        var data = { post: $("post").value, plan: plan, story: story, used: used };
        window.Native.save(project, JSON.stringify(data));
        window.Voice.attach(project, data);
        saved();
        progress("Ready. Upore ▶ chapo.");
        window.scrollTo(0, 0);
      });
    });
  }

  function saved() {
    var list = JSON.parse(window.Native.list());
    $("saved").innerHTML = "<option value=''>Ager video...</option>";
    list.forEach(function (n) { var o = document.createElement("option"); o.value = n; o.textContent = new Date(+n).toLocaleString(); $("saved").appendChild(o); });
  }

  function pick(file) {
    if (!file) { shot = ""; return; }
    var img = new Image(), r = new FileReader();
    img.onload = function () {
      var k = Math.min(1, 1280 / Math.max(img.width, img.height)), c = document.createElement("canvas");
      c.width = img.width * k; c.height = img.height * k;
      c.getContext("2d").drawImage(img, 0, 0, c.width, c.height);
      shot = c.toDataURL("image/jpeg", .85);
      progress("Screenshot nilam");
    };
    r.onload = function () { img.src = r.result; };
    r.readAsDataURL(file);
  }

  function pickLogo(file) {
    if (!file) { logo = ""; return; }
    var img = new Image(), r = new FileReader();
    img.onload = function () {
      var k = Math.min(1, 400 / Math.max(img.width, img.height)), c = document.createElement("canvas");
      c.width = img.width * k; c.height = img.height * k;
      c.getContext("2d").drawImage(img, 0, 0, c.width, c.height);
      logo = c.toDataURL("image/png");
      progress("Logo nilam");
    };
    r.onload = function () { img.src = r.result; };
    r.readAsDataURL(file);
  }

  if (window.Native) {
    $("search").checked = localStorage.getItem("search") !== "off";
    $("search").onchange = function () { localStorage.setItem("search", this.checked ? "on" : "off"); };
    $("logo").onchange = function () { pickLogo(this.files[0]); };
    Object.keys(MODELS).forEach(function (m) { var o = document.createElement("option"); o.value = m; o.textContent = m + "  $" + MODELS[m][0] + "/" + MODELS[m][1]; $("model").appendChild(o); });
    $("go").onclick = function () { project = null; window.Voice.attach(null, null); logo = ""; $("logo").value = ""; used = { input: 0, cached: 0, output: 0, searches: 0, cost: 0 }; direct(""); };
    $("change").onclick = function () { var n = $("note").value.trim(); if (n) direct(n); else progress("Ki bodlabo lekho"); };
    $("yes").onclick = animate;
    $("shot").onchange = function () { pick(this.files[0]); };
    $("saved").onchange = function () {
      if (!this.value) return;
      var p = JSON.parse(window.Native.open(this.value) || "null");
      if (!p) return progress("Khulte parlam na");
      project = this.value; plan = p.plan; used = p.used || used; $("post").value = p.post || ""; if (plan) showPlan(); window.openStory(p.story); window.Voice.attach(project, p);
    };
    saved();
  }

  return { reply: reply, progress: progress, call: native_, saved: saved };
})();
