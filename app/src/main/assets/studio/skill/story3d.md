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
- Keep the same names and looks throughout. Original characters only.
