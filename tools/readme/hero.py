"""README hero (docs/media/hero-light.webp + hero-dark.webp): a rounded card with a soft gradient, a big "27" in REAL
Liquid Glass — rendered by the app itself (tuning/GlassTextRenderer = the About banner's ShapeGlass shader, so the
refraction is the app's own, not a painted imitation) — the title on the left and the framed home screen on the right.

Needs the emulator running with a debug build installed (tools/emulator-install.sh). Run from the repo root:
    python3 tools/readme/hero.py
"""
import os, subprocess, sys, tempfile, time
from PIL import Image, ImageDraw, ImageFont, ImageFilter

FONT = 'app/src/main/res/font/inter_variable.ttf'
ADB = os.path.expanduser('~/Library/Android/sdk/platform-tools/adb')
FILES = '/sdcard/Android/data/io.github.janhurn9400.liquidy/files'
K = 2                       # render scale
W, H = 1600 * K, 800 * K
R = 56 * K                  # card corner
# the glass digits: centre (share of the card), cap height (share of its height), refraction zone (share of the cap
# height), thickness, weight — 0.10 / 2.4 / 800 bends the gradient visibly; 0.14 / 3.2 already shows a ridge at the 7
GLASS = dict(gx=0.525, gy=0.5, gcap=0.72, grefr=0.10, gthick=2.4, gweight=800)


def font(size, weight, opsz=32):
    f = ImageFont.truetype(FONT, size)
    try:
        axes = f.get_variation_axes()
        f.set_variation_by_axes([weight] if len(axes) == 1 else [opsz, weight])
    except Exception:
        pass
    return f


def background(dark):
    bg = Image.new('RGB', (W, H), (14, 14, 18) if dark else (238, 236, 248))
    blobs = Image.new('RGBA', (W, H), (0, 0, 0, 0))
    d = ImageDraw.Draw(blobs)
    spots = [((1180, 220, 330), (122, 92, 255)), ((1420, 640, 360), (255, 94, 160)),
             ((700, 640, 300), (90, 170, 255)), ((420, 120, 260), (160, 120, 255)), ((930, 420, 170), (255, 170, 90))]
    for (x, y, r), c in spots:
        x, y, r = x * K, y * K, r * K
        d.ellipse((x - r, y - r, x + r, y + r), fill=c + ((170 if dark else 150),))
    blobs = blobs.filter(ImageFilter.GaussianBlur(70 * K))
    bg = bg.convert('RGBA'); bg.alpha_composite(blobs)
    return bg.convert('RGB')


def adb(*a, **kw):
    return subprocess.run([ADB, '-e', *a], capture_output=True, text=True, **kw)


def glass_27(bg, tmp):
    """Pushes [bg], lets the app render the glass digits over it, returns the result."""
    src, dst = os.path.join(tmp, 'bg.png'), os.path.join(tmp, 'glass.png')
    bg.save(src)
    adb('push', src, f'{FILES}/bg.png'); adb('shell', 'rm', '-f', f'{FILES}/glass.png')
    args = ['--es', 'glasstext', '27']
    for k, v in GLASS.items():
        args += ['--ei' if isinstance(v, int) else '--ef', k, str(v)]
    adb('shell', 'am', 'start', '-n', 'io.github.janhurn9400.liquidy/.MainActivity', *args)
    for _ in range(60):
        time.sleep(1)
        if adb('shell', 'ls', f'{FILES}/glass.png').returncode == 0:
            break
    else:
        sys.exit('the app did not render the glass digits (debug build installed? see logcat -s GlassText)')
    time.sleep(1)
    adb('pull', f'{FILES}/glass.png', dst)
    return Image.open(dst).convert('RGBA')


def rr_mask(size, box, r):
    im = Image.new('L', size, 0); ImageDraw.Draw(im).rounded_rectangle(box, r, fill=255); return im


def shadow(im, blur, op):
    pad = blur * 3
    a = im.split()[3].point(lambda v: int(v * op))
    big = Image.new('L', (im.width + 2 * pad, im.height + 2 * pad), 0); big.paste(a, (pad, pad))
    sh = Image.new('RGBA', big.size, (0, 0, 0, 0)); sh.putalpha(big.filter(ImageFilter.GaussianBlur(blur)))
    return sh, pad


def hero(dark, out, tmp):
    bg = glass_27(background(dark), tmp)
    d = ImageDraw.Draw(bg)
    ink = (255, 255, 255) if dark else (12, 12, 16); sub = (172, 172, 180) if dark else (70, 70, 78)
    d.text((96 * K, 150 * K), 'Liquidy', font=font(150 * K, 800), fill=ink)
    d.text((102 * K, 360 * K), 'The iOS 27 home screen,', font=font(46 * K, 500), fill=sub)
    d.text((102 * K, 418 * K), 'rebuilt for Android.', font=font(46 * K, 500), fill=sub)
    chips = ['Liquid Glass', 'Notification Center', 'Control Center', 'Volume']
    x, y = 102 * K, 530 * K
    layer = Image.new('RGBA', (W, H), (0, 0, 0, 0)); ld = ImageDraw.Draw(layer); pos = []
    for c in chips:
        f = font(28 * K, 600); tw = d.textlength(c, font=f)
        if x + tw + 44 * K > 800 * K: x = 102 * K; y += 72 * K
        ld.rounded_rectangle((x, y, x + tw + 44 * K, y + 56 * K), 28 * K,
                             fill=(255, 255, 255, 34) if dark else (255, 255, 255, 170),
                             outline=(255, 255, 255, 60) if dark else (255, 255, 255, 230), width=2 * K)
        pos.append((x, y, c, f)); x += tw + 44 * K + 14 * K
    bg.alpha_composite(layer); d = ImageDraw.Draw(bg)
    for x, y, c, f in pos: d.text((x + 22 * K, y + 11 * K), c, font=f, fill=ink)
    # the framed home screen, fully in view on the right
    dev = Image.open('docs/media/framed/home.webp').convert('RGBA')
    dw = 620 * K; dev = dev.resize((dw, round(dw * dev.height / dev.width)), Image.LANCZOS)
    dx, dy = 920 * K, (H - dev.height) // 2
    sh, pad = shadow(dev, 34 * K, .45 if dark else .30)
    bg.alpha_composite(sh, (dx - pad, dy - pad + 22 * K)); bg.alpha_composite(dev, (dx, dy))
    bg.putalpha(rr_mask((W, H), (0, 0, W - 1, H - 1), R))
    bg.resize((1600, 800), Image.LANCZOS).save(out, 'WEBP', quality=90, method=6)


if __name__ == '__main__':
    with tempfile.TemporaryDirectory() as tmp:
        hero(False, 'docs/media/hero-light.webp', tmp)
        hero(True, 'docs/media/hero-dark.webp', tmp)
    print('docs/media/hero-light.webp, docs/media/hero-dark.webp')
