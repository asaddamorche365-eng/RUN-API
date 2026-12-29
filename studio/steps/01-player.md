# Step 1 — player and Studio screen
- `assets/studio/player.html`, `player.js`: draws `story.json` (format in `skill/story-format.md`), play/pause, seek, pick an example, paste a story.
- `StudioActivity.java` (WebView), a "Studio" link on the first screen.
- CI builds this branch without publishing a release.
**Done when:** every example renders with no error in a headless browser, and the APK builds in CI.
