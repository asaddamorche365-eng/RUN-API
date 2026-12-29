# Step 4 — voice, sync, MP4
- Show the voice text with copy. Import audio and SRT with the system file picker.
- Match each scene's `say` to SRT cues and set scene durations (`Player.retime`).
- Export MP4: frames from the player, H.264 + AAC with MediaCodec/MediaMuxer, save to Downloads.
- Export pack (zip): story.json, voice.txt, audio, SRT, player files, skill, and a README for another AI.
- Sound: ElevenLabs does voice. SRT: ElevenLabs Speech to Text can export it from the finished audio.
**Done when:** an MP4 with voice in sync plays on the phone.
