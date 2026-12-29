# Status
- [x] Step 0: plan, skill, examples
- [x] Step 1: player and Studio screen
- [ ] Step 2: AI generation
- [ ] Step 3: voice, sync, MP4
- [ ] Step 4: 3D blocky style
- [ ] Step 5: more providers, review, sounds

## Notes
- Step 1: `player.js` draws `story.json`; `ui.js` is the screen; examples are copied into `examples.js` (regenerate it if `studio/examples` changes).
- Headless check: load `player.html` in Chromium (Playwright) and draw every example.
- CI builds `motion-studio` and uploads the APK as a run artifact; only `main` publishes releases.
- Next: step 2. Add `Player.retime` in step 3. `ui.js`/`StudioActivity` get the AI and file bridges there; keep network off in the WebView.
