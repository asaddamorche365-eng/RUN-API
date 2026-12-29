# story.json (v2)
Canvas 720 x 960, origin top-left. Times are seconds from the scene start.
```
{ "v":2, "title":"", "palette":{"bg":"#..","bg2":"#..","ink":"#..","accent":"#..","accent2":"#.."},
  "backdrop":"aurora|stage|bokeh|stars|none", "font":"sans|display|round",
  "captions":true, "images":{"logo":"data:..."},
  "scenes":[ {"dur":3, "say":"sentence", "transition":"fade|zoom|slide|wipe|cut",
    "cam":{"zoom":[1,1.07],"x":[0,0],"y":[0,0]}, "els":[ ELEMENT ]} ] }
```
ELEMENT: `type`, `x`, `y` (its centre), optional:
- `color`: palette name, #hex, `{"linear":[c1,c2],"angle":90}` or `{"radial":[c1,c2]}`
- `opacity`, `rot` (deg), `scale`, `blur` (px), `tilt` (deg, 3D turn; give a group `w` and `h`)
- `at`, `until`, `out`: `fade|rise|zoom`
- `in`: `pop|rise|drop|fade|left|right|zoom|flip|draw|words|type` (`words` and `type` for text)
- `keys`: `[{"t":1,"x":..,"y":..,"scale":..,"rot":..,"opacity":..,"tilt":..,"blur":..,"ease":"linear|out|inout|back"}]`
- `loop`: `float|breathe|sway|spin`
- `depth`: parallax, 0 pinned, 1 normal, 2 near
- `shadow` (blur px), `glow` (true or colour), `edge` (true: lit rim), `sweep` (seconds after `at`), `blend`: `add`
- `id`: the same id on a top-level element in the next scene carries it across the transition

| type | fields |
|---|---|
| `text` | `text` (`*word*` is highlighted), `size`, `w` (wrap width), `weight`, `align`: `left`, `highlight`, `stagger` |
| `number` | `from`, `to`, `secs`, `size`, `prefix`, `suffix`, `decimals` |
| `rect` | `w`, `h`, `r`, `stroke` (line width, omit = filled) |
| `circle` | `r`, `stroke` |
| `path` | `d` (SVG path around 0,0), `w`, `h` (for gradients), `stroke`, `length` (for `draw`) |
| `line` | `x2`, `y2` (relative to x,y), `stroke`, `arrow` |
| `particles` | `mode`: `rise|burst`, `n`, `w`, `h`, `size` |
| `image` | `src` (key of images), `w`, `h`, `r` |
| `group` | `els` (positions relative to the group), `mask`: `{w,h,r}`, `{circle:r}` or `{d}` |

Order in `els` is draw order.

A scene may add `"sfx"`: `whoosh_short|pop_soft|pop_b|money|bell_pop|riser_burst|click|none`. Without it the player picks by what is on screen.
