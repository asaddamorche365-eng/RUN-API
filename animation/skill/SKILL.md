---
name: post-to-animation
description: Turn an X (Twitter) post of any kind (promotion, project, opinion, news, thread, giveaway) into a short narrated blocky-3D animation. Use when the user gives a post or screenshot and wants a video.
---
# Post to animation
Same look as `story-original/` (blocky toy avatar, hazy 3D world, big captions), but the source is the user's post, not an invented story. The story pipeline's titles, 12-part structure and sample-length rules do NOT apply.

## Stages (stop for approval after 1 and 2)
1. Understand: post type, project, key facts, numbers, the one point. Search the web for the official name, handle, site and logo. Keep the source URL for each fact. Never invent numbers; if unsure, ask.
2. Voice script: plain spoken English unless the user asks otherwise, 15 to 45 s (about 3 words per second), hook in the first sentence, the user's own opinion and tone kept. Then `post.json`.
3. User returns voice.mp3 + voice.srt. Scene timing comes from SRT line numbers.
4. Render, look at one still per scene, fix, deliver MP4.

## post.json
```json
{"width":1080,"height":1350,"author":{"name":"","handle":""},
 "brand":{"name":"","logo":"assets/logo.png","colour":"#19c58a"},
 "sources":["https://..."],
 "scenes":[{"lines":[1,2],"template":"headline","set":"townStreet","avatar":"wave","data":{}}]}
```
- `lines`: first and last SRT line of the scene; scenes are in order and cover every line.
- `template` and its `data`:
  - `post_card` {text} the post as a floating card
  - `headline` {text, accent}
  - `points` {items: [max 3 short strings]}
  - `table` {columns: [], rows: [[]], highlight: row}  (max 6 rows on screen; group the rest)
  - `logo_reveal` {caption}
  - `cta` {text, handle}
- `set`: an id from `story-original/references/catalogue.md`. `avatar`: a gesture from the same file.

## Quality rules
- Something moves in every scene; a new visual at least every 4 s.
- One idea per scene, at most 12 words of on-screen text besides tables.
- Keep text inside the middle 90% of the frame.
- Money, dates and rewards are copied exactly from the post or an official source.
