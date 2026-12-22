"""Builds app/src/main/assets/glyphs.txt: 24x24 coverage masks of each tile letter.

Usage: python tools/make_templates.py C:/Windows/Fonts/COOPBL.TTF
Line format: <label> <aspect = width/height> <576 hex digits, 0 = empty, f = solid>
"""
import pathlib, sys
from PIL import Image, ImageDraw, ImageFont

N = 24
font = ImageFont.truetype(sys.argv[1], 400)
lines = []
for label in [chr(c) for c in range(65, 91)] + ["Qu", "?"]:
    im = Image.new("L", (1200, 800), 0)
    ImageDraw.Draw(im).text((100, 100), label, font=font, fill=255)
    g = im.crop(im.getbbox())
    px = g.resize((N, N), Image.BOX).tobytes()
    lines.append(f"{label.upper()} {g.width / g.height:.4f} " + "".join(f"{round(p / 17):x}" for p in px))
out = pathlib.Path(__file__).parent.parent / "app/src/main/assets/glyphs.txt"
out.write_text("\n".join(lines) + "\n", newline="\n")
print(len(lines), "templates")
