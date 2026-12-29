# Plan

## Goal
The user writes posts on X (project promotion, news, tips, anything). Everyone posts text; he wants to post the same
message as an animation. He pastes a post, the app makes the animation with his API key.

## User flow
1. Paste the post (optional: screenshot). Pick a model.
2. AI reads it (web search when needed), picks the style that suits it best and writes the script. Styles are open:
   character story, funny/chaotic/deep, blocky game-world story, anime drama, conversation, casual project talk, promo...
   The user presses Continue, or says what to change. Only after Continue does the AI return `story.json`.
3. User makes the voice in ElevenLabs from that text and gets an SRT.
4. User adds the audio + SRT of this video in the app. Every video has its own files.
5. App syncs scenes to the SRT and exports an MP4.
6. Other route: export one zip (story, voice text, audio, SRT, player, skill) that any AI can finish into the final video.
The app always shows tokens used and the approximate cost.

## Rules from the user
- Videos should be characters + story that are fun to watch (Roblox-style story shorts are a reference for the feel,
  not a template to copy).
- He talks in Banglish; app messages are short Banglish. He works only from a phone.
- Animation must suit any kind of post and be creative. Two videos should not look alike.
- No example stories: the user does not want them, because AIs copy them.
- Premium look is required (see "Premium look" in the skill). The first test videos (flat shapes, emoji) were rejected as cheap.
- Big work is split into steps; after each step: commit, update `STATUS.md`, stop.

## Design
- App: plain Java, no AndroidX, minSdk 29 (see `app/src/main/java/com/zcode/app/`). Keep it that way.
- The model writes **data** (`story.json`), not code: cheaper and it cannot break the player.
- Player: `assets/studio/player.js`, canvas 2D, draws any time `t` purely, so preview and export match.
  It offers primitives (text, number, shape, group, image...) with motion keyframes, not fixed templates.
- 3D blocky style (step 4): bundle the reference skill's Three.js engine (`template/src/engine`) with esbuild in CI.
  Remotion, Python and faster-whisper do not run on the phone; the SRT replaces the aligner.
- Reuse `Budget.java` (daily token cap) and the saved API key (`prefs "chat"`, `key`).

## Models (USD per 1M tokens in / out, seen in web search on 2026-12-29; re-check, keep editable)
| Model | Price | Use |
|---|---|---|
| `gpt-6.3-astra` (the user calls it "Asta 6.3") | 8 / 40 | best, recommended |
| `gpt-6.2-sol` | 2 / 10 | good value, recommended |
| `gpt-6-luna` | 0.10 / 0.50 | cheap drafts |
| `claude-opus-5-6` | 4 / 20 | step 5, needs Claude key |
| `claude-sonnet-5-6` | 2 / 10 | step 5, needs Claude key |
| Gemini (check the current id) | - | step 5, needs Gemini key |
OpenAI web search needs the Responses API (`web_search` tool), about $10 per 1,000 calls plus tokens.
The app's existing chat uses Chat Completions; leave it alone.

## Safety
- Never commit API keys or tokens.
- Numbers and claims on screen come from the post or a named web source; never invent them.
- The repo held user-supplied sound files when this was written; their licences are unconfirmed.
