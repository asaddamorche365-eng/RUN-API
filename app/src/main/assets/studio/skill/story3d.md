# 3D character story
Turn the approved plan into blocky 3D scenes. Answer with only one JSON object:
```
{ "mode":"3d", "title":"", "captions":true,
  "cast":{ "Name":{"skin":"#rrggbb","shirt":"#rrggbb","pants":"#rrggbb","hair":"sidePart","hairColor":"#rrggbb"} },
  "scenes":[ {"say":"the spoken line","who":"Name or narrator","dur":2.5,"set":"kitchen","look":"DAY_SUN",
    "shot":"medium","shake":false,"actors":[{"id":"Name","face":"neutralTalk","gesture":"rest","walk":false}]} ] }
```
- One line per scene, 1.5 to 4 s (2 to 2.6 words per second). 1 to 3 actors, always at least one.
- hair: sidePart bob long ponytail tufts bun curly spikyTop bald beanie rainHat
- set: fireStreet waterStreet kitchen fireCourtyard waterCourtyard volcano nightField
- look: DAY_SUN DAY_COOL DUSK_MAGENTA NIGHT_EMBER RAIN_OVERCAST FIRE_WARM PEACH_HIGHKEY INTERIOR_NEUTRAL
- shot: medium wide close whip. Change it often. `shake` for impacts.
- face: neutralTalk laugh bigHappy angryTalk angryFrown smug hollowShock deadpan blank worried disgust scream nervous grittedAngry happyArcs dotSmile
- gesture: rest shrugOut wave handUpQuick pointUp armsUp castForward castUpBoth reachForward presentPlate cheerLoop
- Act the line: face and gesture must change with the story. `walk` true to enter the scene.
## Three engines in one video
A scene is a character scene (three.js) by default. It can instead be, with no actors:
- `"engine":"babylon","kind":"galaxy|portal|burst"`: glowing effects (hook, reveal, mind-blown, transition moment)
- `"engine":"playcanvas","kind":"coins|tower|cube|crash"`: money rain, growing bars (`"values":[..]`, real numbers only), spinning logo cube, physics tower smash
- `"engine":"pixi","kind":"speedlines|confetti|shock"`: anime speed lines, celebration, impact rings (great as overlay)
- `"engine":"ogl","kind":"plasma|tunnel|custom"`: shader background. With `custom`, `"glsl"` is your own `void main(){...}`
  using `t` (seconds), `vUv`, `c1`, `c2` (vec3 colours); no loops over 32 steps
- `"titleEase"`: a GSAP ease for the title, e.g. `back.out`, `elastic.out`, `bounce.out`
Any scene may add a second engine on top: `"overlay":{"engine":"babylon","kind":"burst"}` (never the same engine as the scene).
`"title":"short words"` puts big text on a scene. Characters carry the story; use effects where they add fun.
- Keep the same names and looks throughout. Original characters only.
- A scene may add `"sfx"`: `whoosh_short|pop_soft|pop_b|money|bell_pop|riser_burst|click|none`, when the moment calls for one.
