(function () {
  var $ = function (id) { return document.getElementById(id); };
  var total = 0, now = 0, playing = false, last = 0, current = null;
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
    try { total = Player.load($("c"), story); now = 0; playing = false; $("play").textContent = "▶"; $("msg").textContent = ""; show(); current = story; Player.ready().then(show); }
    catch (e) { total = previous; window.restoreStory(); $("msg").textContent = "Story thik nai: " + e.message; }
  }
  function frame(ms) {
    if (playing) {
      now += last ? (ms - last) / 1000 : 0;
      if (now >= total) { now = total; playing = false; $("play").textContent = "▶"; }
      try { show(); } catch (e) { playing = false; $("play").textContent = "▶"; $("msg").textContent = "Story thik nai: " + e.message; }
    }
    last = ms;
    requestAnimationFrame(frame);
  }
  $("play").onclick = function () { if (!total) return; if (now >= total) now = 0; playing = !playing; this.textContent = playing ? "⏸" : "▶"; };
  $("seek").oninput = function () { if (!total) return; playing = false; $("play").textContent = "▶"; now = this.value / 1000 * total; show(); };
  $("load").onclick = function () {
    try { open(JSON.parse($("json").value)); } catch (e) { $("msg").textContent = "JSON vul: " + e.message; }
  };
  $("msg").textContent = "";
  requestAnimationFrame(frame);
})();
