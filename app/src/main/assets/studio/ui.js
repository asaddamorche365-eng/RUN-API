(function () {
  var $ = function (id) { return document.getElementById(id); };
  var total = 0, now = 0, playing = false, last = 0;
  function show() {
    Player.draw(now);
    $("seek").value = Math.round(now / total * 1000);
    $("time").textContent = now.toFixed(1) + "/" + total.toFixed(1) + "s";
  }
  function open(story) {
    var previous = total;
    try { total = Player.load($("c"), story); now = 0; playing = false; $("play").textContent = "▶"; $("msg").textContent = ""; show(); }
    catch (e) { total = previous; $("msg").textContent = "Story thik nai: " + e.message; }
  }
  function frame(ms) {
    if (playing) {
      now += last ? (ms - last) / 1000 : 0;
      if (now >= total) { now = total; playing = false; $("play").textContent = "▶"; }
      show();
    }
    last = ms;
    requestAnimationFrame(frame);
  }
  Object.keys(EXAMPLES).forEach(function (k) { $("ex").add(new Option(k, k)); });
  var copy = function () { return JSON.parse(JSON.stringify(EXAMPLES[$("ex").value])); };
  $("ex").onchange = function () { open(copy()); };
  $("play").onclick = function () { if (now >= total) now = 0; playing = !playing; this.textContent = playing ? "⏸" : "▶"; };
  $("seek").oninput = function () { playing = false; $("play").textContent = "▶"; now = this.value / 1000 * total; show(); };
  $("load").onclick = function () {
    try { open(JSON.parse($("json").value)); } catch (e) { $("msg").textContent = "JSON vul: " + e.message; }
  };
  open(copy());
  requestAnimationFrame(frame);
})();
