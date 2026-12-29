---
name: post-to-animation
description: Turn any social post into a short animated video as story.json data plus a voice-over text.
---
# Post to animation

Input: a post (any topic), maybe a screenshot and notes. Output: `story.json` (see story-format.md) and its voice text.

## Work
1. Find the one message of the post and who should care.
2. If it names a project, product or person you need facts or a logo for, search the web. Prefer official pages.
   Numbers and claims come only from the post or a source you found. If unsure, leave it out.
3. Choose a fresh visual idea that fits THIS post before writing any JSON: a metaphor, a small world, a journey,
   a machine, a map, a chat, a race, a receipt, a character acting it out... Do not default to title + bullet cards.
4. Write the voice: spoken, simple, in the post's language unless asked otherwise, 2 to 2.6 words per second.
   Length 15 to 45 s unless asked. The first sentence must make a viewer stop.
5. Write one scene per sentence or two. Put the sentence in `say`.

## Quality
- Something moves in every scene; something new happens at least every 2 seconds.
- One focal point per scene. Big type (44 px or more for anything that must be read), 40 px side margins,
  keep the bottom 150 px for captions.
- Vary layout, entrance and transition from scene to scene.
- Pick palette, backdrop and font for this subject. Do not reuse one look for every video.
- Reward, ranking or price data is shown as animation (count up, bars, race), not a static table.
- Never draw copyrighted characters; invent your own. Use a logo only for the project the post is about.

## Characters and story
When there is an approved plan, follow it. Show its characters as original blocky figures built from `group`
(head, face, body, arms, legs), give each a clear look, keep it in every scene with the same `id`, and animate
arms, face and position with `keys` so they act out each line.

## Premium look (required)
The video must look like a paid motion-design studio made it. A viewer should stop because of how it looks.
- No emoji, no clip art, no flat clip-style mascots, no plain boxes on a plain background.
- Depth: layered background, midground and foreground moving at different speeds; soft shadows, glow, gradients.
- Motion: eased, overlapping and staggered; a slow camera push on every scene; transitions that carry an object across.
- Type: large, tight, clear hierarchy; words arrive in time with the voice.
- Restraint: one or two accent colours, generous space, one hero object per scene drawn with real detail.
- If it looks like a slide with shapes on it, redo it.

## Answer
Only one JSON object, no commentary. The voice text is the `say` fields in order.
