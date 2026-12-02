"""The page's title: "Liquidy" in the app's real glass — drawn by Glass Art (tuning/GlassArtActivity) exactly like the
Notification Center's glass clock (Rounded face, clearest glass) over a light, softly coloured backdrop → site/media/title.webp.
Needs the emulator with a debug build that has the plugins compiled in (see tools/readme/hero.py). Run from the repo root."""
import os, subprocess, sys, tempfile, time
from PIL import Image, ImageDraw, ImageFilter

ADB = os.path.expanduser('~/Library/Android/sdk/platform-tools/adb')
FILES = '/sdcard/Android/data/io.github.janhurn9400.liquidy/files'
W, H = 3200, 1600
GLASS = dict(cx=0.5, cy=0.44, cap=0.30, zone=22.0, glass=1.0, weight=0.62, face=1)
BG = (247, 247, 250)


def backdrop():
    bg = Image.new('RGB', (W, H), BG).convert('RGBA')
    blobs = Image.new('RGBA', (W, H), (0, 0, 0, 0)); d = ImageDraw.Draw(blobs)
    # large, overlapping colour fields blurred far: one smooth, scattered wash behind the letters, no visible discs (user 12-02)
    for (x, y, r), c in [((700, 820, 620), (150, 130, 255)), ((1300, 560, 560), (255, 180, 130)), ((1700, 980, 680), (255, 125, 180)),
                         ((2200, 600, 600), (110, 175, 255)), ((2600, 960, 560), (190, 150, 255))]:
        d.ellipse((x - r, y - r, x + r, y + r), fill=c + (95,))
    blobs = blobs.filter(ImageFilter.GaussianBlur(420))
    bg.alpha_composite(blobs)
    return bg.convert('RGB')


def adb(*a):
    return subprocess.run([ADB, '-e', *a], capture_output=True, text=True)


def render(bg, tmp):
    src, dst = os.path.join(tmp, 'bg.png'), os.path.join(tmp, 'glass.png')
    bg.save(src); adb('push', src, f'{FILES}/bg.png'); adb('shell', 'rm', '-f', f'{FILES}/glass.png')
    adb('shell', 'am', 'force-stop', 'io.github.janhurn9400.liquidy')
    args = ['--ez', 'export', 'true', '--es', 'text', 'Liquidy']
    for k, v in GLASS.items():
        args += ['--ei' if isinstance(v, int) else '--ef', k, str(v)]
    adb('shell', 'am', 'start', '-W', '-n', 'io.github.janhurn9400.liquidy/.tuning.GlassArtActivity', *args)
    for _ in range(60):
        time.sleep(1)
        if adb('shell', 'ls', f'{FILES}/glass.png').returncode == 0: break
    else:
        sys.exit('Glass Art did not export')
    last = None
    for _ in range(20):
        time.sleep(0.7); size = adb('shell', 'stat', '-c', '%s', f'{FILES}/glass.png').stdout.strip()
        if size and size == last: break
        last = size
    adb('pull', f'{FILES}/glass.png', dst)
    return Image.open(dst).convert('RGB').resize((W, H), Image.LANCZOS)


if __name__ == '__main__':
    with tempfile.TemporaryDirectory() as tmp:
        bg = backdrop()
        render(bg, tmp)          # the first export after a start can come out at the wrong size
        out = render(bg, tmp)
    # edges fade into the page background so the picture has no border on the page
    mask = Image.new('L', (W, H), 0); ImageDraw.Draw(mask).ellipse((-W * .12, -H * .25, W * 1.12, H * 1.25), fill=255)
    mask = mask.filter(ImageFilter.GaussianBlur(220))
    page = Image.new('RGB', (W, H), BG); page.paste(out, (0, 0), mask)
    page.resize((1600, 800), Image.LANCZOS).save('site/media/title.webp', 'WEBP', quality=88, method=6)
    print('site/media/title.webp')
