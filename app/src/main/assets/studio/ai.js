// The three providers: request body and reading the streamed reply. The network itself is StudioActivity.call.
var AI = (function () {
  // [provider, USD per 1M in, per 1M out, per 1000 web searches] (seen 2026-12-29; re-check when a price looks off)
  var MODELS = {
    "gpt-6.3-astra": ["openai", 8, 40, 10], "gpt-6.2-sol": ["openai", 2, 10, 10], "gpt-6-luna": ["openai", .1, .5, 10],
    "claude-opus-5-6": ["claude", 4, 20, 10], "claude-sonnet-5-6": ["claude", 2, 10, 10],
    "gemini-helium": ["gemini", 1.5, 7.5, 14], "gemini-4-carbon": ["gemini", 4, 20, 14]
  };

  // images: data: URLs
  function body(model, system, text, images, search, max) {
    var who = MODELS[model][0];
    function part(url) { return { type: url.slice(5, url.indexOf(";")), data: url.slice(url.indexOf(",") + 1) }; }
    if (who === "openai") {
      var content = [{ type: "input_text", text: text }].concat(images.map(function (u) { return { type: "input_image", image_url: u }; }));
      var o = { model: model, instructions: system, input: [{ role: "user", content: content }], stream: true, store: false, max_output_tokens: max };
      if (search) o.tools = [{ type: "web_search" }];
      return o;
    }
    if (who === "claude") {
      var c = { model: model, system: system, max_tokens: max, stream: true, messages: [{ role: "user", content: images.map(function (u) {
        return { type: "image", source: { type: "base64", media_type: part(u).type, data: part(u).data } };
      }).concat([{ type: "text", text: text }]) }] };
      if (search) c.tools = [{ type: "web_search_20250305", name: "web_search", max_uses: 5 }];
      return c;
    }
    var g = { systemInstruction: { parts: [{ text: system }] }, generationConfig: { maxOutputTokens: max },
      contents: [{ role: "user", parts: [{ text: text }].concat(images.map(function (u) { return { inlineData: { mimeType: part(u).type, data: part(u).data } }; })) }] };
    if (search) g.tools = [{ google_search: {} }];
    return g;
  }

  // raw: the "data:" payloads of the stream, one per line
  function read(model, raw) {
    var who = MODELS[model][0], out = { text: "", input: 0, cached: 0, output: 0, searches: 0, error: "" }, done = false;
    String(raw).split("\n").forEach(function (line) {
      var e; try { e = JSON.parse(line); } catch (x) { return; }
      if (e.error || e.type === "error") { out.error = (e.error && e.error.message) || e.message || "API error"; return; }
      if (who === "openai") {
        if (!/^response\.(completed|incomplete|failed)$/.test(e.type)) return;
        var r = e.response, u = r.usage || {};
        done = r.status === "completed";
        if (r.error) out.error = r.error.message;
        out.input = u.input_tokens || 0; out.output = u.output_tokens || 0;
        out.cached = (u.input_tokens_details || {}).cached_tokens || 0;
        (r.output || []).forEach(function (item) {
          if (item.type === "web_search_call" && (!item.action || item.action.type === "search")) out.searches++;
          (item.content || []).forEach(function (c) { if (c.type === "output_text") out.text += c.text; });
        });
      } else if (who === "claude") {
        var use = e.type === "message_start" ? e.message.usage : e.type === "message_delta" ? e.usage : null;
        if (use) {
          if (use.input_tokens !== undefined) {
            out.input = use.input_tokens + (use.cache_read_input_tokens || 0) + (use.cache_creation_input_tokens || 0);
            out.cached = use.cache_read_input_tokens || 0;
          }
          out.output = use.output_tokens || out.output;
          if (use.server_tool_use) out.searches = use.server_tool_use.web_search_requests || 0;
        }
        if (e.type === "content_block_delta" && e.delta.type === "text_delta") out.text += e.delta.text;
        if (e.type === "message_delta" && e.delta.stop_reason) done = e.delta.stop_reason === "end_turn";
      } else {
        var cand = (e.candidates || [])[0] || {}, m = e.usageMetadata;
        ((cand.content || {}).parts || []).forEach(function (p) { if (p.text && !p.thought) out.text += p.text; });
        if (cand.groundingMetadata && cand.groundingMetadata.webSearchQueries) out.searches = cand.groundingMetadata.webSearchQueries.length;
        if (cand.finishReason) done = cand.finishReason === "STOP";
        if (m) {
          out.input = m.promptTokenCount || 0; out.cached = m.cachedContentTokenCount || 0;
          out.output = (m.candidatesTokenCount || 0) + (m.thoughtsTokenCount || 0);
        }
      }
    });
    if (!done && !out.error) out.error = "uttor purota ashe nai";
    return out;
  }

  return { MODELS: MODELS, body: body, read: read };
})();
