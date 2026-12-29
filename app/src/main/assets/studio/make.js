// Post -> style + script (user approves or asks for changes) -> story.json -> preview
var Studio = (function () {
  var $ = function (id) { return document.getElementById(id); };
  var waiting = {}, seq = 0, refs = [], plan = null, project = null, used = { input: 0, cached: 0, output: 0, searches: 0, cost: 0 };

  var PLANNER = "You are the director of short vertical videos made from a social post.\n" +
    "Read the post and the attached images; the user's note under each says what it is for (character look, logo, screenshot...). " +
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
  function progress(text) { $("status").textContent = text; if (text) down(); }
  function down() { $("log").scrollTop = $("log").scrollHeight; }
  // chat pieces sit just above the "typing" line
  function place(node) { $("log").insertBefore(node, $("status")); down(); }
  function bubble(who, text, pics) {
    var d = document.createElement("div"); d.className = "bubble " + who;
    (pics || []).forEach(function (p) { var i = document.createElement("img"); i.src = p.url; d.appendChild(i); });
    d.appendChild(document.createTextNode(text));
    (pics || []).forEach(function (p, k) { if (!p.note) return; var s = document.createElement("small"); s.textContent = "Pic " + (k + 1) + ": " + p.note; d.appendChild(s); });
    place(d);
  }
  function notes() {
    return refs.length ? "\n\nATTACHED IMAGES (in order):\n" + refs.map(function (p, k) { return (k + 1) + ". " + (p.note || "no note"); }).join("\n") : "";
  }

  function count(model, r) {
    var price = AI.MODELS[model];
    used.input += r.input; used.output += r.output; used.cached += r.cached; used.searches += r.searches;
    used.cost += (r.input * price[1] + r.output * price[2]) / 1e6 + r.searches * price[3] / 1000;
    $("usage").textContent = "Tokens: in " + used.input + " (cached " + used.cached + "), out " + used.output +
      " · search " + used.searches + " · ~$" + used.cost.toFixed(3);
  }

  function parse(s) {
    var a = s.indexOf("{"), b = s.lastIndexOf("}");
    if (a < 0 || b < a) throw new Error("JSON pai nai");
    return JSON.parse(s.slice(a, b + 1));
  }

  function provider() { return AI.MODELS[$("model").value][0]; }

  function ask(instructions, input, search, images) {
    var left = window.Native.budgetLeft(), model = $("model").value;
    if (left < 8000) return Promise.reject(new Error("Ajker token budget shesh"));
    var body = AI.body(model, instructions, input, images || refs.map(function (p) { return p.url; }), search, Math.min(20000, left));
    return native_("call", provider(), model, JSON.stringify(body)).then(function (raw) {
      var r = AI.read(model, raw);
      window.Native.spent(r.input + r.output);
      count(model, r);
      if (r.error) throw new Error(r.error);
      return r.text;
    });
  }

  // a reply that does not load goes back once with the error
  function story_(skill, answer, keep) {
    function load(s) { var story = parse(s); if (keep) story.images = Object.assign(story.images || {}, keep); verify(story); return story; }
    try { return Promise.resolve(load(answer)); } catch (e) {
      progress("Ekta vul ache, thik korchi...");
      return ask(skill, "This story.json failed with: " + e.message + "\nReturn the whole corrected JSON only.\n\n" + answer, false, []).then(load);
    }
  }

  // shows a few rendered frames to the model and takes back a fixed story
  function review() {
    var now = window.Voice.current();
    if (!now) return progress("Age ekta video banao");
    run(function () {
      var story = JSON.parse(JSON.stringify(now.data.story)), images = story.images || {};
      var frames = [], big = document.createElement("canvas"), small = document.createElement("canvas"), t = 0;
      small.width = 360; small.height = 480;
      var step = Math.max(1, Math.ceil(story.scenes.length / 8));
      try {
        Player.load(big, story);
        return Player.ready().then(function () {
          story.scenes.forEach(function (sc, i) {
            if (i % step === 0) {
              Player.draw(t + sc.dur * .6);
              small.getContext("2d").drawImage(big, 0, 0, 360, 480);
              frames.push(small.toDataURL("image/jpeg", .8));
            }
            t += sc.dur;
          });
          window.restoreStory();
          // embedded pictures are large and the model does not need them
          delete story.images;
          var skill = story.mode === "3d" ? window.SKILL3D : window.SKILL;
          var input = "These are frames (every " + step + " scene) of the story.json below. Fix what looks wrong or dull: overlapping or cut-off " +
            "text, empty screens, repeated shots, weak hook. Keep every spoken line (say) exactly as it is. Return the whole JSON only.\n\n" + JSON.stringify(story);
          return ask(skill, input, false, frames).then(function (a) { return story_(skill, a); });
        }).then(function (next) {
          if (Object.keys(images).length) next.images = images;
          now.data.story = next; now.data.used = used;
          window.Native.save(now.id, JSON.stringify(now.data));
          window.Voice.attach(now.id, now.data);
          place($("card"));
          progress("Review hoye gese. ▶ diye dekho.");
        });
      } catch (e) { window.restoreStory(); throw e; }
    });
  }

  function busy(on) { ["send", "attach", "new", "saved", "yes", "review2", "export", "pack"].forEach(function (id) { $(id).disabled = on; }); }
  function run(job) {
    if (!window.Native.hasKey(provider())) { keyRow(); return progress("Age niche " + provider() + " API key dao"); }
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
    place($("review"));
  }

  function direct(change) {
    var post = $("post").value.trim();
    if (!post) return progress("Age post lekho");
    run(function () {
      var input = "POST:\n" + post + notes();
      if (change) input += "\n\nCURRENT PLAN:\n" + JSON.stringify(plan) + "\n\nUSER WANTS THIS CHANGED (keep the rest):\n" + change;
      var on = $("search").checked;
      var rule = on ? "Search only for facts you need about a named project or product."
        : "Web search is OFF. Ask the user in needs for every fact you lack; do not invent it.";
      return ask(PLANNER + "\n" + rule, input, on).then(function (s) {
        var next = parse(s);
        if (!next.style || !Array.isArray(next.lines) || !next.lines.length) throw new Error("script pai nai, abar try koro");
        plan = next; showPlan();
        progress("");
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
      var skill, three = $("mode").value === "3d", keep = {};
      return Promise.resolve(three ? window.SKILL3D : window.SKILL).then(function (s) {
        skill = s;
        var extra = "";
        refs.forEach(function (p, k) {
          if (p.logo) keep.logo = p.logo;
          if (!three) keep["ref" + (k + 1)] = p.url;
        });
        if (refs.length) extra += notes() + (three ? "\nMatch the characters' skin, hair and clothes colours to the reference images."
          : "\nYou may show image N in a scene with {\"type\":\"image\",\"src\":\"refN\"}; match colours and characters to the references.");
        if (keep.logo) extra += "\nOne image is a logo (images key \"logo\"): show it where it fits; in a 3d story set \"logo\":true on those scenes.";
        return ask(skill, "POST:\n" + $("post").value.trim() + "\n\nAPPROVED PLAN (follow its style, characters and lines):\n" + JSON.stringify(plan) + extra, false);
      }).then(function (answer) {
        return story_(skill, answer, keep);
      }).then(embed).then(function (story) {
        window.openStory(story);
        project = project || String(Date.now());
        var data = { post: $("post").value, plan: plan, story: story, used: used, refs: refs };
        window.Native.save(project, JSON.stringify(data));
        window.Voice.attach(project, data);
        saved();
        place($("card"));
        progress("Video ready. ▶ diye dekho, tarpor 💾 Video save.");
      });
    });
  }

  function saved() {
    var list = JSON.parse(window.Native.list());
    $("saved").innerHTML = "<option value=''>Ager video...</option>";
    list.forEach(function (n) { var o = document.createElement("option"); o.value = n; o.textContent = new Date(+n).toLocaleString(); $("saved").appendChild(o); });
  }

  function shrink(img, max, type) {
    var k = Math.min(1, max / Math.max(img.width, img.height)), c = document.createElement("canvas");
    c.width = img.width * k; c.height = img.height * k;
    c.getContext("2d").drawImage(img, 0, 0, c.width, c.height);
    return c.toDataURL(type, .85);
  }

  // up to 4 reference pictures, each with the user's note saying what it is
  function showRefs() {
    $("refs").innerHTML = "";
    refs.forEach(function (p, k) {
      var row = document.createElement("div"), img = document.createElement("img"), note = document.createElement("input"), x = document.createElement("button");
      row.className = "ref"; img.src = p.url; note.type = "text"; note.value = p.note; note.placeholder = "Eta ki? (character, logo...)"; x.textContent = "✕";
      note.oninput = function () { p.note = note.value; mark(p); };
      x.onclick = function () { refs.splice(k, 1); showRefs(); };
      row.appendChild(img); row.appendChild(note); row.appendChild(x); $("refs").appendChild(row);
    });
  }
  // a picture whose note says logo is also shown inside the video
  function mark(p) { p.logo = /logo|লোগো/i.test(p.note) ? p.small : ""; }

  function pick(files) {
    [].slice.call(files, 0, 4 - refs.length).forEach(function (file) {
      var img = new Image(), r = new FileReader();
      img.onload = function () {
        if (refs.length >= 4) return;
        refs.push({ url: shrink(img, 1024, "image/jpeg"), small: shrink(img, 400, "image/png"), note: "", logo: "" });
        showRefs();
      };
      r.onload = function () { img.src = r.result; };
      r.readAsDataURL(file);
    });
  }

  function clearChat() {
    [].slice.call($("log").querySelectorAll(".bubble")).forEach(function (b, i) { if (i && b.id !== "review" && b.id !== "status") b.remove(); });
    $("review").hidden = true; $("card").hidden = true; progress("");
  }

  function reset() {
    project = null; plan = null; refs = []; used = { input: 0, cached: 0, output: 0, searches: 0, cost: 0 };
    $("post").value = ""; $("msgin").value = ""; $("usage").textContent = ""; $("saved").value = "";
    window.stopPlayback(); window.Voice.attach(null, null); clearChat(); showRefs();
  }

  // first message is the post; after that a message changes the plan
  function send() {
    var text = $("msgin").value.trim();
    if (!text) return progress("Age kichu lekho");
    if (!window.Native.hasKey(provider())) { keyRow(); return progress("Age niche " + provider() + " API key dao"); }
    if (plan) {
      var old = $("plan").textContent;
      $("review").hidden = true; bubble("ai", old); bubble("me", text, refs); $("msgin").value = ""; direct(text);
    } else {
      $("post").value = text; bubble("me", text, refs); $("msgin").value = ""; direct("");
    }
  }

  // OpenAI's key is the Chat one; Claude and Gemini keys are entered here
  function keyRow() { $("keyrow").hidden = window.Native.hasKey(provider()); }

  if (window.Native) {
    $("search").checked = localStorage.getItem("search") !== "off";
    $("search").onchange = function () { localStorage.setItem("search", this.checked ? "on" : "off"); };
    Object.keys(AI.MODELS).forEach(function (m) { var o = document.createElement("option"); o.value = m; o.textContent = m + "  $" + AI.MODELS[m][1] + "/" + AI.MODELS[m][2]; $("model").appendChild(o); });
    $("model").onchange = keyRow;
    $("keysave").onclick = function () {
      var k = $("key").value.trim();
      if (!k) return progress("Key paste koro");
      window.Native.setKey(provider(), k); $("key").value = ""; keyRow(); progress("Key save holo");
    };
    $("review2").onclick = review;
    keyRow();
    $("send").onclick = send;
    $("new").onclick = reset;
    $("gear").onclick = function () { $("settings").hidden = !$("settings").hidden; };
    $("attach").onclick = function () { $("shot").click(); };
    $("yes").onclick = animate;
    $("shot").onchange = function () { pick(this.files); this.value = ""; };
    $("saved").onchange = function () {
      var name = this.value;
      if (!name) return;
      var p = JSON.parse(window.Native.open(name) || "null");
      if (!p) return progress("Khulte parlam na");
      reset();
      project = name; plan = p.plan || null; used = p.used || used; refs = p.refs || []; $("post").value = p.post || "";
      if (p.post) bubble("me", p.post, refs);
      if (plan) showPlan();
      window.openStory(p.story); window.Voice.attach(project, p); place($("card")); showRefs();
      $("settings").hidden = true;
    };
    saved();
  }

  return { down: down, reply: reply, progress: progress, call: native_, saved: saved };
})();
