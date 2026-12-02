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
from PIL import Image, ImageChops, ImageDraw, ImageFont, ImageFilter

FONT = 'app/src/main/res/font/inter_variable.ttf'
ADB = os.path.expanduser('~/Library/Android/sdk/platform-tools/adb')
FILES = '/sdcard/Android/data/io.github.janhurn9400.liquidy/files'
K = 2                       # render scale
W, H = 1600 * K, 800 * K
R = 56 * K                  # card corner
# Glass Art options (see GlassArtActivity): centre, digit height, refraction zone (pt), clear ↔ frosted
# a big, thin 27 in the background behind the title and the device, over the plain white / dark gradient (user 12-02)
GLASS = dict(cx=0.5, cy=0.5, cap=0.80, zone=26.0, glass=1.12, weight=0.42)  # centred; wider zone = more visible bending
GRAIN = 0.45    # film grain over the card (after the glass)
BLOB_BLUR = 60   # pt: colour fields that fade out softly (26 pt showed round blurry discs, user 12-02)
DEVICE = dict(x=885, w=680, dy=45)   # framed home screen in front, on the right, a little low (card pt)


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
    blobs = blobs.filter(ImageFilter.GaussianBlur(BLOB_BLUR * K))
    bg = bg.convert('RGBA'); bg.alpha_composite(blobs)
    return bg.convert('RGB')


def grain(bg, dark):
    """Film grain over the card: grey gaussian noise in overlay mode (128 = neutral). Added AFTER the glass — refracted
    by the digits, the noise turned into rings."""
    g = Image.effect_noise((W, H), 64).point(lambda v: int(128 + (v - 128) * GRAIN * (1.25 if dark else 1.0)))
    out = ImageChops.overlay(bg.convert('RGB'), Image.merge('RGB', (g, g, g))).convert('RGBA')
    out.putalpha(bg.split()[3]); return out


def device(bg, dark):
    """The framed home screen in front, on the right."""
    dev = Image.open('docs/media/framed/home.webp').convert('RGBA')
    dw = DEVICE['w'] * K; dev = dev.resize((dw, round(dw * dev.height / dev.width)), Image.LANCZOS)
    dx, dy = DEVICE['x'] * K, (H - dev.height) // 2 + DEVICE['dy'] * K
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
    # wait until the app has finished writing it (same size twice)
    last = None
    for _ in range(20):
        time.sleep(0.7)
        size = adb('shell', 'stat', '-c', '%s', f'{FILES}/glass.png').stdout.strip()
        if size and size == last:
            break
        last = size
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
    bg = grain(glass_27(back, tmp), dark)
    device(bg, dark)
    d = ImageDraw.Draw(bg)
    ink = (255, 255, 255) if dark else (12, 12, 16); sub = (172, 172, 180) if dark else (70, 70, 78)
    d.text((96 * K, 295 * K), 'Liquidy', font=font(150 * K, 800), fill=ink)
    d.text((102 * K, 505 * K), 'The iOS 27 home screen,', font=font(46 * K, 500), fill=sub)
    d.text((102 * K, 563 * K), 'rebuilt for Android.', font=font(46 * K, 500), fill=sub)
    bg.putalpha(rr_mask((W, H), (0, 0, W - 1, H - 1), R))
    bg.resize((1600, 800), Image.LANCZOS).save(out, 'WEBP', quality=90, method=6)


if __name__ == '__main__':
    with tempfile.TemporaryDirectory() as tmp:
        hero(False, 'docs/media/hero-light.webp', tmp)
        hero(True, 'docs/media/hero-dark.webp', tmp)
    print('docs/media/hero-light.webp, docs/media/hero-dark.webp')
