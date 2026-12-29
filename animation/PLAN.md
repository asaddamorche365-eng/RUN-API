# Plan

## How it works
1. App: paste the post (or a screenshot), pick a model, press Make.
2. AI reads the post, searches the web for the project (name, logo, facts), returns:
   - `voice.txt`: the narration to paste into ElevenLabs
   - `post.json`: the scenes (schema in `skill/SKILL.md`)
3. User makes `voice.mp3` and `voice.srt` in ElevenLabs and uploads both.
4. GitHub Actions renders `post.json` + voice with the engine (Three.js + Remotion). The phone only downloads the MP4.
   Other way: "Export" gives one zip (skill, engine, post.json, voice, srt, assets) for any other AI to finish.

The AI writes DATA, not code. That keeps each video cheap and stops it breaking the engine.

## Before step 4: private storage
Posts and videos must not be in this public repo. The user creates a private repo (suggested `post-videos`) and gives the app token access to it. GitHub gives private repos limited free Actions minutes.

## Models (USD per 1M tokens in / out, third-party price pages, Dec 2026; re-check on openai.com)
| Model | Price | Use in app |
|---|---|---|
| gpt-6.2-sol | 2 / 10 | RECOMMENDED for making post.json |
| gpt-6.1-terra | 1 / 5 | cheaper choice |
| gpt-6-luna | 0.10 / 0.50 | reading the post, pulling names and facts |
| gpt-6.3-astra | 8 / 40 | only for engine code or a hard design |

Rough guess for one video (15k in, 4k out): Sol about $0.07, Astra about $0.28. Web search is billed extra.
The app shows tokens in/out and estimated cost for every call and a total per video, and keeps the 4,000,000 daily cap.

## Steps
### Step 1 — render on GitHub Actions
Files: `skill/engine/**`, new `.github/workflows/render.yml` (manual trigger only, must not affect the APK build).
Do: npm install, render a short silent part of the engine's `projects/example` with `--gl=swangle`, upload the MP4 as an artifact. See `skill/story-original/references/troubleshooting.md`.
Done when: a workflow run produces a playable MP4; note its render time in HANDOFF.

### Step 2 — post to video
Files: `skill/SKILL.md`, `skill/engine/src`, `skill/engine/scripts`, `examples/cerebree-post/`.
Do: `scripts/srt-to-words.ts` (split each SRT line's time over its words by length); `scripts/build-post.ts` (validate post.json); scene templates as overlays on a 3D set: post_card, headline, points, table, logo_reveal, cta.
Done when: the example renders on Actions and a still of every scene has been looked at.

### Step 3 — app screen (Android, `app/`)
Do: "Animation" screen: text/screenshot input, model picker marked Recommended with price, Responses API with the `web_search` tool, shows voice text (Copy) and scenes, tokens and cost.
Done when: a real post gives a post.json that passes the step 2 validator.

### Step 4 — voice and render
Do: pick mp3 + srt, commit to the private repo, start the render workflow, show progress, save the MP4.
Done when: one real video reaches the phone.

### Step 5 — export and check
Do: export zip with a README for another AI; optional review pass where the AI looks at scene stills.

## Licence note
Remotion is free for individuals and very small teams; check remotion.dev/license before commercial use.
