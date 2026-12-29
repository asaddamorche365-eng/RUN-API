// Voice text, audio + SRT import, scene sync, MP4 export and the export pack. Every video has its own files.
var Voice = (function () {
  var $ = function (id) { return document.getElementById(id); };
  var FPS = 30, id = null, data = null, shown = null, busy = false, cancelled = false;
  var audio = $("voice");

  function say(text) { $("vstatus").textContent = text; }
  function text() { return data.story.scenes.map(function (s) { return s.say || ""; }).filter(Boolean).join("\n"); }
  function save() { if (window.Native) window.Native.save(id, JSON.stringify(data)); if (window.Studio.saved) window.Studio.saved(); }
  // a pasted story gets its own project the first time it needs one
  function own() { if (!id) { id = String(Date.now()); save(); } }

  function setAudio(base64) {
    var old = audio.getAttribute("src");
    if (old) URL.revokeObjectURL(old);
    audio.removeAttribute("src");
    if (!base64) return;
    var bin = atob(base64), bytes = new Uint8Array(bin.length);
    for (var i = 0; i < bin.length; i++) bytes[i] = bin.charCodeAt(i);
    audio.src = URL.createObjectURL(new Blob([bytes], { type: data.audioType || "audio/mpeg" }));
  }

  // show the story the way it will be exported: synced when there is an SRT
  function sync() {
    shown = data.story; audio.dataset.on = "1";
    var note = [data.audioType ? "Audio ache" : "Audio dao", data.srt ? "SRT ache" : "SRT dao"].join(" · ");
    if (data.srt) {
      try {
        var r = window.Player.retime(data.story, data.srt, data.length);
        shown = r.story;
        note += " · sync hoyeche (" + Math.round(r.share * 100) + "% word mil)";
        if (r.share < .3) note += " — SRT er lekha mile nai, timing andaje; dekhe nio";
      } catch (e) { note += " · " + e.message; }
    }
    window.openStory(shown);
    // voice is optional, so say nothing until one of the two is added
    say(data.audioType || data.srt ? note : "");
  }

  function attach(project, next) {
    if (busy) return;
    id = project; data = next && next.story ? next : null;
    $("va").hidden = !data; $("watch").hidden = true; say("");
    $("vaudio").value = ""; $("vsrt").value = "";
    if (!data) { setAudio(""); audio.dataset.on = ""; return; }
    setAudio(id && data.audioType && window.Native ? window.Native.getVoice(id) : "");
    $("vtext").textContent = text();
    sync();
  }

  function read(file, how, done) {
    var r = new FileReader();
    r.onload = function () { done(r.result); };
    r[how](file);
  }

  function addAudio(file) {
    if (!file) return;
    if (file.size > 30e6) return say("Audio onek boro (30 MB er kom dao)");
    read(file, "readAsDataURL", function (url) {
      var base64 = url.slice(url.indexOf(",") + 1);
      own();
      if (window.Native && !window.Native.putVoice(id, base64)) return say("Audio save hoy nai");
      data.audioType = file.type || "audio/mpeg"; data.audioName = file.name; data.length = 0;
      setAudio(base64);
      audio.onloadedmetadata = function () {
        if (isFinite(audio.duration)) data.length = audio.duration;
        save(); sync();
      };
      audio.onerror = function () { say("Ei audio chalate parlam na (MP3 dao)"); };
    });
  }

  function addSrt(file) {
    if (!file) return;
    read(file, "readAsText", function (srt) {
      try { window.Player.retime(data.story, srt, data.length); } catch (e) { return say(e.message); }
      own(); data.srt = srt; save(); sync();
    });
  }

  function lock(on) {
    busy = on;
    ["send", "new", "attach", "review2", "model", "export", "pack", "vaudio", "vsrt", "yes", "saved", "load", "play", "seek"].forEach(function (i) { $(i).disabled = on; });
    $("cancel").hidden = !on;
  }

  function exportVideo() {
    if (busy) return;
    // no voice at all is fine (a silent or effects-only video); a voice needs its SRT
    if (data.audioType && !data.srt) return say("Voice er sathe SRT o dao");
    own(); window.stopPlayback(); lock(true); cancelled = false;
    var call = window.Studio.call, canvas = $("c"), total, frames, i = 0;
    say("Audio ready korchi...");
    total = shown.scenes.reduce(function (a, s) { return a + s.dur; }, 0);
    var cues = $("sfx").checked ? window.Player.sounds(shown) : [];
    call("exportStart", id, JSON.stringify(cues), String(total)).then(function () {
      total = window.Player.load(canvas, shown);
      return window.Player.ready();
    }).then(function () {
      frames = Math.round(total * FPS);
      function next() {
        if (cancelled) throw new Error("cancel kora holo");
        if (i >= frames) return call("exportEnd", null);
        window.Player.draw(i / FPS);
        var url = canvas.toDataURL("image/jpeg", .92);
        if (i % 15 === 0) say("Video banacchi " + Math.round(i / frames * 100) + "% — app khola rakho");
        i++;
        return call("exportFrame", url.slice(url.indexOf(",") + 1)).then(next);
      }
      return next();
    }).then(function (name) {
      say("Downloads e save holo: " + name);
      $("watch").hidden = false;
    }).catch(function (e) {
      window.Native.exportCancel();
      say("Export hoy nai: " + e.message);
    }).then(function () { lock(false); window.restoreStory(); });
  }

  function pack() {
    if (busy) return;
    own(); lock(true); say("Zip banacchi...");
    var ext = (/\.([a-z0-9]{2,4})$/i.exec(data.audioName || "") || [0, "mp3"])[1];
    var files = {
      "story.json": JSON.stringify(shown, null, 1), "voice.txt": text(),
      "README.md": "# Finish this video\n\nstory.json is already timed to the voice" + (data.srt ? " (voice.srt)" : " once an SRT is added") +
        ".\n- player/player.html draws it (open in Chromium, paste story.json); Player.draw(t) renders any frame.\n" +
        "- player/skill/ has the rules for the story format.\n- Output: MP4, 30 fps, H.264 + AAC, voice from audio." + ext +
        ".\n\nPost:\n" + (data.post || "") + "\n"
    };
    if (data.srt) files["voice.srt"] = data.srt;
    window.Studio.call("pack", id, JSON.stringify(files), "audio." + ext).then(function (name) {
      say("Downloads e save holo: " + name);
    }, function (e) { say("Zip hoy nai: " + e.message); }).then(function () { lock(false); });
  }

  $("vaudio").onchange = function () { addAudio(this.files[0]); };
  $("vsrt").onchange = function () { addSrt(this.files[0]); };
  $("vcopy").onclick = function () { window.Native.copy(text()); say("Copy holo. ElevenLabs e paste koro."); };
  $("export").onclick = exportVideo;
  $("watch").onclick = function () { if (!window.Native.openVideo()) say("Gallery ba Files app e Downloads folder dekho"); };
  $("pack").onclick = pack;
  $("cancel").onclick = function () { cancelled = true; };

  return { attach: attach, current: function () { return data && !busy ? (own(), { id: id, data: data }) : null; } };
})();
