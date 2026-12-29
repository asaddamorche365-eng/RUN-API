# Status
- [x] Step 0: plan, skill, examples
- [x] Step 1: player and Studio screen
- [ ] Step 2: premium renderer (next)
- [ ] Step 3: AI generation
- [ ] Step 4: voice, sync, MP4
- [ ] Step 5: 3D blocky style
- [ ] Step 6: more providers, review, sounds

## Notes
- Step 1: `player.js` draws `story.json`; `ui.js` is the screen (paste a story to play it).
- Headless check: load `player.html` in Chromium (Playwright), paste a story, look at the frames.
- CI builds `motion-studio` and uploads the APK as a run artifact; only `main` publishes releases.
- `Player.retime` is still to be added (step 4). Keep network off in the WebView.
