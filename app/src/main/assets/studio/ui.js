(function () {
  var $ = function (id) { return document.getElementById(id); };
  var total = 0, now = 0, playing = false, last = 0, current = null, cues = [], heard = 0;
  var voice = $("voice");
  // with a voice loaded it is the clock
  function sound() { return voice.getAttribute("src") && voice.dataset.on === "1"; }
  function stop() { playing = false; $("play").textContent = "▶"; voice.pause(); }
  window.stopPlayback = stop;
  // preview of the sound effects between the last frame and this one
  function effects() {
    var box = $("sfx"), on = !box || box.checked;
    cues.forEach(function (c) {
      if (on && c.t >= heard && c.t < now) { var a = new Audio("sfx/" + c.name + ".wav"); a.volume = .5; a.play().catch(function () {}); }
    });
    heard = now;
  }
  function show() {
    if (!total) return;
    Player.draw(now);
    $("seek").value = Math.round(now / total * 1000);
    $("time").textContent = now.toFixed(1) + "/" + total.toFixed(1) + "s";
  }
  window.openStory = open;
  // Player holds one story: after a trial load or a failed one, put the visible story back
  window.restoreStory = function () {
    if (!current) return;
    Player.load($("c"), current); show(); Player.ready().then(show);
  };
  function open(story) {
    var previous = total;
    try { total = Player.load($("c"), story); now = 0; stop(); $("msg").textContent = ""; $("card").hidden = false; show(); current = story; cues = Player.sounds(story); Player.ready().then(show); }
    catch (e) { total = previous; window.restoreStory(); $("msg").textContent = "Story thik nai: " + e.message; }
  }
  function frame(ms) {
    if (playing) {
      now = sound() && !voice.paused && !voice.ended ? voice.currentTime : now + (last ? (ms - last) / 1000 : 0);
      if (now >= total) { now = total; stop(); }
      try { show(); effects(); } catch (e) { stop(); $("msg").textContent = "Story thik nai: " + e.message; }
    }
    last = ms;
    requestAnimationFrame(frame);
  }
  $("play").onclick = function () {
    if (!total) return;
    if (playing) return stop();
    if (now >= total) now = 0;
    playing = true; this.textContent = "⏸"; heard = now;
    if (sound()) { voice.currentTime = now; voice.play().catch(function () {}); }
  };
  $("seek").oninput = function () { if (!total) return; stop(); now = this.value / 1000 * total; show(); };
  $("load").onclick = function () {
    try { var s = JSON.parse($("json").value); open(s); if (current === s && window.Voice) window.Voice.attach(null, { story: s }); } catch (e) { $("msg").textContent = "JSON vul: " + e.message; }
  };
  $("msg").textContent = "";
  requestAnimationFrame(frame);
})();
