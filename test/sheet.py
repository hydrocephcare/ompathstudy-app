import glob
from PIL import Image
f = []
for n in sorted(glob.glob("screens/*.png")):
    try: m = Image.open(n).convert("RGB"); m.thumbnail((330, 720)); f.append(m)
    except Exception: print("unreadable", n)
s = Image.new("RGB", (9 * 340, 730 * -(-len(f) // 9)), "red")
for i, m in enumerate(f): s.paste(m, (i % 9 * 340, i // 9 * 730))
s.save("sheet.jpg", quality=80)
