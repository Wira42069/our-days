"""Draws made-up landscapes to test with, dated the way a real gallery is. No real photos are used."""
import datetime as dt, math, os, random, subprocess, sys
from PIL import Image, ImageDraw, ImageFilter

out = sys.argv[1]
os.makedirs(out, exist_ok=True)
random.seed(7)
now = dt.datetime.now().replace(hour=15, minute=0, second=0, microsecond=0)
SKIES = [((255, 170, 110), (90, 60, 130)), ((250, 215, 170), (70, 140, 190)), ((255, 140, 150), (60, 40, 110)),
         ((190, 230, 220), (30, 110, 120)), ((250, 200, 90), (200, 80, 50)), ((180, 200, 250), (40, 60, 140))]

def scene(w, h, i):
    low, high = SKIES[i % len(SKIES)]
    im = Image.new("RGB", (w, h))
    d = ImageDraw.Draw(im)
    for y in range(h):
        t = y / h
        d.line([(0, y), (w, y)], tuple(int(high[c] + (low[c] - high[c]) * t) for c in range(3)))
    r, sx, sy = w // 9, random.randint(w // 5, 4 * w // 5), random.randint(h // 5, h // 2)
    d.ellipse([sx - r, sy - r, sx + r, sy + r], fill=(255, 240, 205))
    for layer in range(4):
        base, a, b = h * (0.52 + layer * 0.12), random.uniform(1, 3), random.uniform(0, 6)
        shade = tuple(int(high[c] * (0.75 - layer * 0.17)) for c in range(3))
        pts = [(x, base + math.sin(x / w * a * 6 + b) * h * 0.05 + math.sin(x / w * 23 + b) * h * 0.012) for x in range(0, w + 20, 20)]
        d.polygon([(0, h)] + pts + [(w, h)], fill=shade)
    # Two stick-simple figures, so cropping is easy to judge.
    x, y, s = w * random.uniform(0.35, 0.6), h * 0.8, min(w, h) * 0.05
    for k in (0, 1):
        fx = x + k * s * 2.2
        d.ellipse([fx - s / 2, y - s * 4, fx + s / 2, y - s * 3], fill=(20, 15, 25))
        d.polygon([(fx - s * .8, y), (fx + s * .8, y), (fx + s * .4, y - s * 2.9), (fx - s * .4, y - s * 2.9)], fill=(20, 15, 25))
    return im.filter(ImageFilter.GaussianBlur(1))

days = [365, 366, 364, 730, 31, 60, 90, 120, 150, 200, 260, 300, 420, 500, 560, 600, 3, 1]
n = 0
for i, back in enumerate(days):
    day = now - dt.timedelta(days=back)
    for k in range(4 if i % 3 == 0 else 2):
        at = day + dt.timedelta(minutes=70 * k + 3)
        w, h = (1200, 1600) if (i + k) % 3 else (1600, 1200)
        im = scene(w, h, n)
        if n % 4 == 0:  # Like WhatsApp: no camera date, only a name.
            im.save(f"{out}/IMG-{at:%Y%m%d}-WA{n:04d}.jpg", quality=88)
        else:
            exif = Image.Exif()
            exif[0x8769] = {0x9003: f"{at:%Y:%m:%d %H:%M:%S}"}
            im.save(f"{out}/shot_{n:03d}.jpg", quality=88, exif=exif)
            assert Image.open(f"{out}/shot_{n:03d}.jpg").getexif().get_ifd(0x8769).get(0x9003), "no date in sample"
        n += 1
for v, back in enumerate([365, 90, 420]):
    at = now - dt.timedelta(days=back) + dt.timedelta(minutes=20)
    scene(720, 1280, v + 2).save("/tmp/frame.png")
    subprocess.run(["ffmpeg", "-loglevel", "error", "-y", "-loop", "1", "-i", "/tmp/frame.png", "-f", "lavfi", "-i", "sine=440",
                    "-vf", "zoompan=z='1+0.002*on':d=1:s=720x1280:fps=30", "-t", "5", "-c:v", "libx264", "-pix_fmt", "yuv420p",
                    "-c:a", "aac", f"{out}/VID_{at:%Y%m%d_%H%M%S}.mp4"], check=True)
print(n, "photos and 3 videos")
