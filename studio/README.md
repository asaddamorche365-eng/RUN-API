# Motion Studio — read this first

Turns a social post into a short animated video inside this Android app, using the user's own API key.

**Resuming this work? You need no other context.**
1. Read `PLAN.md` (goal, rules, design).
2. Read `STATUS.md` (what is done, what is next).
3. Do **one** step from `steps/`, commit, update `STATUS.md`, then stop and tell the user.

Work only on branch `motion-studio`. Do not open or reuse the branch `animation-video` (an earlier attempt that did not work).

| Path | What it is |
|---|---|
| `PLAN.md` | goal, user rules, architecture |
| `STATUS.md` | progress |
| `steps/` | one file per step, each with its done-check |
| `examples/` | sample post → story pairs (format only, never a style to copy) |
| `reference/blocky-3d-story-video/` | the user's original 3D story skill (desktop: Node + Remotion) |
| `../app/src/main/assets/studio/` | player, and the upgraded skill shipped inside the APK |
