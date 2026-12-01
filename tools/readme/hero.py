"""README hero (docs/media/hero-light.webp + hero-dark.webp): a rounded card with a soft gradient, a big "27" in real
glass — drawn by the app's "Glass Art" tool (tuning/GlassArtActivity) exactly like the Notification Center's glass clock
(Rounded face, the clearest glass, a wide refraction zone), so the refraction is the app's own — the title on the left
a big thin glass 27 in the
background (over a plain white / dark colour gradient) and the framed home screen in front on the right.

Needs the emulator with a debug build that has the plugins compiled in (Glass Art uses the clock's code):
    ./gradlew :app:assembleDebug && adb install -r app/build/outputs/apk/debug/app-debug.apk
    python3 tools/readme/hero.py
(afterwards tools/emulator-install.sh puts the usual download-plugins build back)
"""
import os, subprocess, sys, tempfile, time
from PIL import Image, ImageDraw, ImageFont, ImageFilter

FONT = 'app/src/main/res/font/inter_variable.ttf'
ADB = os.path.expanduser('~/Library/Android/sdk/platform-tools/adb')
FILES = '/sdcard/Android/data/io.github.janhurn9400.liquidy/files'
K = 2                       # render scale
W, H = 1600 * K, 800 * K
R = 56 * K                  # card corner
# Glass Art options (see GlassArtActivity): centre, digit height, refraction zone (pt), clear ↔ frosted
# a big, thin 27 in the background behind the title and the device, over the plain white / dark gradient (user 12-02)
GLASS = dict(cx=0.60, cy=0.5, cap=0.80, zone=16.0, glass=1.0, weight=0.3)
DEVICE = dict(x=930, w=610)   # framed home screen in front, on the right (card pt)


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


def device(bg, dark):
    """The framed home screen in front, on the right."""
    dev = Image.open('docs/media/framed/home.webp').convert('RGBA')
    dw = DEVICE['w'] * K; dev = dev.resize((dw, round(dw * dev.height / dev.width)), Image.LANCZOS)
    dx, dy = DEVICE['x'] * K, (H - dev.height) // 2
    sh, pad = shadow(dev, 34 * K, .45 if dark else .30)
    bg.alpha_composite(sh, (dx - pad, dy - pad + 22 * K)); bg.alpha_composite(dev, (dx, dy))


def adb(*a, **kw):
    return subprocess.run([ADB, '-e', *a], capture_output=True, text=True, **kw)


def glass_27(bg, tmp):
    """Pushes [bg], lets Glass Art draw the glass "27" over it, returns the card at the render size."""
    src, dst = os.path.join(tmp, 'bg.png'), os.path.join(tmp, 'glass.png')
    bg.save(src)
    adb('push', src, f'{FILES}/bg.png'); adb('shell', 'rm', '-f', f'{FILES}/glass.png')
    adb('shell', 'am', 'force-stop', 'io.github.janhurn9400.liquidy')
    args = ['--ez', 'export', 'true']
    for k, v in GLASS.items():
        args += ['--ef', k, str(v)]
    adb('shell', 'am', 'start', '-W', '-n', 'io.github.janhurn9400.liquidy/.tuning.GlassArtActivity', *args)
    for _ in range(60):
        time.sleep(1)
        if adb('shell', 'ls', f'{FILES}/glass.png').returncode == 0:
            break
    else:
        sys.exit('Glass Art did not export (debug build with plugins installed? see logcat -s GlassArt)')
    time.sleep(1)
    adb('pull', f'{FILES}/glass.png', dst)
    return Image.open(dst).convert('RGBA').resize((W, H), Image.LANCZOS)


def rr_mask(size, box, r):
    im = Image.new('L', size, 0); ImageDraw.Draw(im).rounded_rectangle(box, r, fill=255); return im


def shadow(im, blur, op):
    pad = blur * 3
    a = im.split()[3].point(lambda v: int(v * op))
    big = Image.new('L', (im.width + 2 * pad, im.height + 2 * pad), 0); big.paste(a, (pad, pad))
    sh = Image.new('RGBA', big.size, (0, 0, 0, 0)); sh.putalpha(big.filter(ImageFilter.GaussianBlur(blur)))
    return sh, pad


def hero(dark, out, tmp):
    back = background(dark)
    glass_27(back, tmp)   # the first export after a start sometimes comes out at the wrong size: render twice
    bg = glass_27(back, tmp)
    device(bg, dark)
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
    bg.putalpha(rr_mask((W, H), (0, 0, W - 1, H - 1), R))
    bg.resize((1600, 800), Image.LANCZOS).save(out, 'WEBP', quality=90, method=6)


if __name__ == '__main__':
    with tempfile.TemporaryDirectory() as tmp:
        hero(False, 'docs/media/hero-light.webp', tmp)
        hero(True, 'docs/media/hero-dark.webp', tmp)
    print('docs/media/hero-light.webp, docs/media/hero-dark.webp')
