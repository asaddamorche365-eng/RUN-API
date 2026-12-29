# Step 2 — premium renderer
The step 1 player only draws flat shapes; its test videos looked cheap and were rejected. Upgrade it first.
- Add to `player.js` and `story-format.md`: linear/radial gradients, soft shadows, glow, blur, SVG-path shapes, masks,
  a scene camera (push/pan), parallax depth, pseudo-3D card tilt, staggered word-by-word type, particles, light sweeps,
  motion blur on fast moves. Remove anything that only produces a cheap look.
- Bundle 2 or 3 good open-licence fonts (keep licence files; check Bangla coverage).
- Make one private test story to judge the look; do not commit it as an example. Render frames headless and look at them.
- Keep it smooth on a phone.
**Done when:** the user sees rendered frames or a clip and says the look is premium. Ask him before going to step 3.
