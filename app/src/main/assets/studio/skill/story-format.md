# story.json (v1)
Canvas 720 x 960, origin top-left. Times are seconds from the scene start.
```
{ "v":1, "title":"", "palette":{"bg":"#..","bg2":"#..","ink":"#..","accent":"#..","accent2":"#.."},
  "backdrop":"none|grid|dots|orbs|waves|rays|stars", "font":"sans|serif|mono|round",
  "captions":true, "images":{"logo":"data:..."},
  "scenes":[ {"dur":3, "say":"sentence", "transition":"cut|fade|slide|zoom|wipe", "els":[ ELEMENT ]} ] }
```
ELEMENT: `type`, `x`, `y` (its centre), optional `color` (a palette name or #hex), `opacity`, `rot` (deg), `scale`,
`at` (appears at), `until`, `in`: `pop|rise|fade|slam|left|right|draw|type|none`,
`loop`: `float|pulse|spin|shake`, `keys`: `[{"t":1,"x":..,"y":..,"scale":..,"rot":..,"opacity":..,"ease":"linear|out|inout|back"}]`.

| type | fields |
|---|---|
| `text` | `text`, `size`, `w` (wrap width), `weight` |
| `number` | `from`, `to`, `secs`, `size`, `prefix`, `suffix`, `decimals` |
| `rect` | `w`, `h`, `r`, `stroke` (line width, omit = filled) |
| `circle` | `r`, `stroke` |
| `line` | `x2`, `y2` (relative to x,y), `stroke`, `arrow` |
| `poly` | `points` [[x,y]...] relative, `stroke` |
| `emoji` | `text`, `size` |
| `image` | `src` (key of images), `w`, `h` |
| `group` | `els` (positions relative to the group); use it to build characters and objects and move them as one |

Order in `els` is draw order.
