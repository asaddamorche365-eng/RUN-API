# Rebuild assets/studio/skill.js from skill/*.md (run after editing them)
import json, pathlib
s = pathlib.Path(__file__).resolve().parents[2] / "app/src/main/assets/studio"
text = (s / "skill/SKILL.md").read_text() + "\n" + (s / "skill/story-format.md").read_text()
(s / "skill.js").write_text("var SKILL = " + json.dumps(text, ensure_ascii=False) + ";\nvar SKILL3D = " + json.dumps((s / "skill/story3d.md").read_text(), ensure_ascii=False) + ";\n")
