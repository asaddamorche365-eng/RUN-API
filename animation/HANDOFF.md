# Post Animation — start here (any AI or person)
Read this file, then `PLAN.md`, then only the files listed under the step you are doing.

Goal: the user writes an X post (text or screenshot). The app turns it into a short animated video in the blocky 3D style.
Voice comes from ElevenLabs (the user makes MP3 + SRT by hand).

Rules
- Branch: `post-animation`. Do not use or read any other animation branch.
- One step per session. Finish, commit, tick it below, write 3 lines under "Notes".
- Reply to the user in short Banglish.
- Never commit API keys or tokens. This repo is PUBLIC: never commit the user's posts, voices or videos here.
- Original characters only; no copied artwork. Project logos are used only in posts about that project.

Status
- [ ] Step 1: engine renders on GitHub Actions
- [ ] Step 2: post.json + SRT -> video (CereBree example)
- [ ] Step 3: app screen: post -> voice text + post.json, models, tokens, web search
- [ ] Step 4: app: upload voice + SRT -> render -> download MP4
- [ ] Step 5: export bundle for any AI, quality check

Notes
- (none yet) Nothing has been rendered or tested.
