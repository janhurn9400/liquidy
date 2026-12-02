"""Media for the GitHub Pages site (site/): the README clips as small MP4s without their frame (the page draws the
device in CSS and plays only the clip in view) and the home screen halves for the unfolding foldable.
Run from the repo root:  python3 tools/site/media.py <home.png 2854×2007, default icons>"""
import glob, os, subprocess, sys, tempfile
from PIL import Image

OUT = 'site/media'
# framed clips: the screen sits at (40, 40), 640 × 450 inside the 720 × 530 canvas (tools: fr/mk.sh); volume clips: 380 wide at (24, 24)
CLIPS = {'nc': 'screen', 'cc': 'screen', 'folder': 'screen', 'edit': 'screen', 'library-category': 'screen', 'pages': 'screen',
         'vol-buttons': 'zoom', 'vol-drag': 'zoom'}
FRAME_MS = 33


def clip(name, kind):
    im = Image.open(f'docs/media/framed/{name}.webp')
    with tempfile.TemporaryDirectory() as tmp:
        k = 0
        for i in range(im.n_frames):
            im.seek(i)
            f = im.convert('RGBA')
            box = (40, 40, 680, 490) if kind == 'screen' else (24, 24, 404, 24 + round(380 * 520 / 330))
            fr = Image.new('RGB', (box[2] - box[0], box[3] - box[1]), (0, 0, 0))
            c = f.crop(box); fr.paste(c, (0, 0), c)
            # the pauses at the ends are the page's job (it waits between plays): keep those frames short
            d = im.info.get('duration', FRAME_MS) or FRAME_MS
            reps = 1 if i in (0, im.n_frames - 1) else max(1, round(d / FRAME_MS))
            for _ in range(reps):
                fr.save(os.path.join(tmp, f'{k:05d}.png')); k += 1
        w, h = fr.size
        scale = 'scale=1280:-2' if kind == 'screen' else 'scale=-2:900'
        subprocess.run(['ffmpeg', '-v', 'error', '-y', '-framerate', str(1000 / FRAME_MS), '-i', os.path.join(tmp, '%05d.png'),
                        '-vf', f'{scale}:flags=lanczos,format=yuv420p', '-c:v', 'libx264', '-preset', 'slow', '-crf', '24',
                        '-movflags', '+faststart', '-an', f'{OUT}/{name}.mp4'], check=True)
        # poster: the first frame
        Image.open(os.path.join(tmp, '00000.png')).save(f'{OUT}/{name}.jpg', quality=82)


def home(src):
    h = Image.open(src).convert('RGB')
    W, H = h.size
    left, right = h.crop((0, 0, W // 2, H)), h.crop((W // 2, 0, W, H))
    for n, im in (('home-left', left), ('home-right', right)):
        im.resize((im.width * 3 // 4, im.height * 3 // 4), Image.LANCZOS).save(f'{OUT}/{n}.jpg', quality=84, optimize=True, progressive=True)



if __name__ == '__main__':
    os.makedirs(OUT, exist_ok=True)
    home(sys.argv[1])
    for n, k in CLIPS.items():
        clip(n, k)
    for f in sorted(glob.glob(f'{OUT}/*')):
        print(f, os.path.getsize(f) // 1024, 'KB')
