# Status
- [x] Step 0: plan and skill
- [x] Step 1: player and Studio screen
- [x] Step 2: premium renderer (code done; **user's "premium" approval pending, ask before step 3**)
- [x] Step 3: AI generation (user made a video on the phone, 2026-12-29)
- [ ] Step 4: voice, sync, MP4
- [ ] Step 5: 3D blocky style (preview done; export comes with step 4; not tried on a phone)
- [ ] Step 6: more providers, review, sounds

## Notes
- Step 1: `player.js` draws `story.json`; `ui.js` is the screen (paste a story to play it).
- Headless check: load `player.html` in Chromium (Playwright), paste a story, look at the frames.
- CI builds `motion-studio` and uploads the APK as a run artifact; only `main` publishes releases.
- `Player.retime` is still to be added (step 4). Keep network off in the WebView.
- Step 2: `player.js` + `story-format.md` are now v2: gradients, shadow, glow, blur, SVG paths, masks, camera, depth,
  3D tilt, word-by-word type, particles, light sweep, motion blur, `id` carries an object across scenes.
  Removed: flat pattern backdrops, slam/shake/pulse, serif/mono/comic fonts, `poly`, stroked captions.
- Fonts (OFL, licences beside them): Anek Bangla, Baloo Da 2, Sora; in `assets/studio/fonts/`. Bangla checked.
- `studio/tools/render.py story.json out [30]` renders check frames or a clip.
- Headless desktop draw time: median 22 ms, p95 29 ms per frame. Not yet tried on a phone.
- Step 3: `make.js` (post -> style+script -> Continue/change -> story.json, one auto-fix, projects, cost),
  `StudioActivity` does the network (Responses API, streaming, logo download). Run `studio/tools/skill.py` after editing skill/*.md.
- Characters are only 2D groups for now. User has not approved the step 2 look; he asked for character stories,
  so ask whether step 5 (3D blocky characters) should come before step 4.
- Added: web search on/off; the plan lists `needs` (facts or logo the user can supply); logo upload.
- Step 5: `studio/blocky/host.ts` turns a `"mode":"3d"` story (skill/story3d.md) into the reference engine's shots;
  CI bundles it to `assets/studio/blocky.js` (not committed). Motion blur off, 540x720.
  Next: step 4 (voice, SRT sync, MP4 export) for both styles.
- Three engines: `studio/blocky/fx.ts` (Babylon.js glow effects, PlayCanvas objects) + `host.ts` (Three.js characters).
  A 3d story picks `engine` per scene and may add one `overlay` from another engine. Bundled by CI into `assets/studio/engines/`
  (about 4.4 MB). Babylon needs `FX.warm` or its first frame is empty. User's phone is an S24 Ultra; not tried on it yet.
- Added GSAP (title eases), Cannon-es (`crash`), PixiJS (speed lines, confetti, shock), OGL + GLSL (backgrounds, model-written shader).
  `engines/fx.js` is now 4.4 MB. Left: GLB/VRM model upload (covers Mixamo/Sketchfab downloads). Rive needs user-made .riv files.
- Step 3 check (2026-12-29): `studio/tools/flow.py outdir` runs the whole flow in Chromium with a fake API (14/14 pass;
  build the engines first: `cd studio/blocky && npm ci && npm run build`).
  Fixed: a story that failed in the trial draw left the preview frozen (`restoreStory` in `ui.js`; `verify` now draws the end of
  each scene too). Still unticked: no run on the phone with a real key yet.
- Step 4 (2026-12-29): `voice.js` (voice text, audio + SRT, sync, export, pack), `Player.retime`, `Exporter.java`.
  Checked on an Android 14 emulator by the `Studio device check` workflow (2d + 3d, MP3 + SRT -> 720x960 30 fps H.264 + AAC
  in Downloads, and the zip). Its `studio-check` artifact holds the exported files. Still unticked: not tried on the phone
  (real ElevenLabs audio + SRT, long video, whether it plays in sync).
- Step 6 (2026-12-29): `ai.js` holds all three providers (bodies + stream reading); `call` in Java only moves bytes.
  Claude/Gemini keys are typed in Studio. "AI review" sends up to 8 frames back. Effects: `Player.sounds` cues from
  `assets/studio/sfx/` (copied from the reference pack, **licence unconfirmed**), mixed in `Exporter`.
  Export works without a voice. 3D titles moved above the head. Claude and Gemini are only tested with fake replies:
  unticked until a real key makes a playing story with each.
- Chat screen (user request, 2026-12-29): composer + bubbles in `player.html`, model/mode/saved under ⚙. Up to 4 reference
  pictures, each with the user's note (`refs` in the project); a note containing "logo" also puts it in the video.
  "Video save" is on the video card, with a button to open the saved file.
