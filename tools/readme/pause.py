"""Gives every animated clip in docs/media/framed a calm moment before it starts and after it ends (the README felt
restless with many loops running at once, user 12-02): the first frame stays HOLD_START ms, the last HOLD_END ms.
Idempotent — run it after adding or re-recording a clip:  python3 tools/readme/pause.py"""
import glob
from PIL import Image

HOLD_START = 600
HOLD_END = 1800

for path in sorted(glob.glob('docs/media/framed/*.webp')):
    im = Image.open(path)
    n = getattr(im, 'n_frames', 1)
    if n < 2:
        continue
    frames, durations = [], []
    for i in range(n):
        im.seek(i)
        frames.append(im.convert('RGBA').copy())
        durations.append(im.info.get('duration', 33) or 33)
    durations[0] = HOLD_START
    durations[-1] = HOLD_END
    frames[0].save(path, save_all=True, append_images=frames[1:], duration=durations, loop=0, quality=80, method=6)
    print(f'{path}: {n} frames, {sum(durations) / 1000:.1f} s per loop')
