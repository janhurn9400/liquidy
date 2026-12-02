"""Converts the foldable model (a Blender 5 .blend, read without Blender by tools/site/blendread.py) into
site/media/foldable.glb for the page's three.js scene: the two halves (left / right, modelled shut: screens face to
face, hinge along the top edge), the hinge block, and the screen rectangle of each half (printed for the page).
Usage:  python3 tools/site/foldable.py <model.blend>   (the .blend may be zstd-compressed; it is not kept in the repo)"""
import json, math, os, struct, subprocess, sys, tempfile
sys.path.insert(0, os.path.dirname(__file__))
from blendread import Blend, mesh_data

PARTS = {'camera-side': 'left', 'right-side': 'right', 'middle-block': 'hinge', 'screen-foldable': 'screen'}
SMOOTH_DEG = 35
Y_SHIFT = -0.273        # centre the halves on the hinge line (their y runs 0 … 0.551)
SCALE = 1 / 0.551       # device height → 1 unit
# our own materials (the file's are node shaders): aluminium frame / lighter chamfer / black glass (screen side)
MATS = [dict(name='frame', baseColorFactor=[.78, .79, .82, 1], metallicFactor=1, roughnessFactor=.32),
        dict(name='chamfer', baseColorFactor=[.9, .9, .93, 1], metallicFactor=1, roughnessFactor=.18),
        dict(name='glass', baseColorFactor=[.02, .02, .025, 1], metallicFactor=0, roughnessFactor=.08),
        # the inner display (the model's "screen-foldable", flat as when open): the display itself (the page puts the
        # home screen on it), its black border and the slightly lighter ring between them — the model's own slots
        dict(name='display', baseColorFactor=[0, 0, 0, 1], metallicFactor=0, roughnessFactor=.1),
        dict(name='display-border', baseColorFactor=[.005, .005, .006, 1], metallicFactor=0, roughnessFactor=.1),
        dict(name='display-ring', baseColorFactor=[.03, .03, .035, 1], metallicFactor=0, roughnessFactor=.1)]


def load(path):
    raw = open(path, 'rb').read()
    if raw[:4] == b'\x28\xb5\x2f\xfd':
        tmp = tempfile.NamedTemporaryFile(delete=False, suffix='.blend'); tmp.close()
        subprocess.run(['zstd', '-d', '-q', '-f', path, '-o', tmp.name], check=True); path = tmp.name
    B = Blend(path); B.by_ptr = {b['old']: b for b in B.blocks if b['code'] != 'DATA'}
    return B


def geometry(m, shift=True, mat_base=0, mat_max=2):
    nv, nf = m['nv'], m['nf']
    P = [struct.unpack_from('<3f', m['attrs']['position']['raw'], 12 * i) for i in range(nv)]
    ys = Y_SHIFT if shift else 0
    P = [((x) * SCALE, (y + ys) * SCALE, z * SCALE) for x, y, z in P]
    cv = struct.unpack_from('<%di' % m['nl'], m['attrs']['.corner_vert']['raw'])
    fo = m['face_off']
    mi = m['attrs'].get('material_index')
    fm = struct.unpack_from('<%di' % nf, mi['raw']) if mi and mi['raw'] else [0] * nf
    faces = [cv[fo[f]:fo[f + 1]] for f in range(nf)]
    def fnorm(f):
        nx = ny = nz = 0.0
        for i in range(len(f)):
            a, b = P[f[i]], P[f[(i + 1) % len(f)]]
            nx += (a[1] - b[1]) * (a[2] + b[2]); ny += (a[2] - b[2]) * (a[0] + b[0]); nz += (a[0] - b[0]) * (a[1] + b[1])
        l = math.sqrt(nx * nx + ny * ny + nz * nz) or 1
        return (nx / l, ny / l, nz / l)
    FN = [fnorm(f) for f in faces]
    around = [[] for _ in range(nv)]
    for fi, f in enumerate(faces):
        for v in f: around[v].append(fi)
    c = math.cos(math.radians(SMOOTH_DEG))
    prims = {}
    for fi, f in enumerate(faces):
        n0 = FN[fi]; corners = []
        for v in f:
            sx = sy = sz = 0.0
            for g in around[v]:
                n = FN[g]
                if n[0] * n0[0] + n[1] * n0[1] + n[2] * n0[2] >= c: sx += n[0]; sy += n[1]; sz += n[2]
            l = math.sqrt(sx * sx + sy * sy + sz * sz) or 1
            corners.append((P[v], (sx / l, sy / l, sz / l)))
        pr = prims.setdefault(mat_base + min(fm[fi], mat_max), dict(key={}, pos=[], nor=[], idx=[]))
        ids = []
        for p, n in corners:
            k = (round(p[0], 5), round(p[1], 5), round(p[2], 5), round(n[0], 3), round(n[1], 3), round(n[2], 3))
            if k not in pr['key']: pr['key'][k] = len(pr['pos']); pr['pos'].append(p); pr['nor'].append(n)
            ids.append(pr['key'][k])
        for i in range(1, len(ids) - 1): pr['idx'] += [ids[0], ids[i], ids[i + 1]]
    return prims, P, faces, fm


def glb(meshes, out):
    bin_ = bytearray(); views = []; accs = []
    def add(data, fmt, comp, typ, count, target, mn=None, mx=None):
        while len(bin_) % 4: bin_.append(0)
        off = len(bin_); bin_.extend(struct.pack('<%d%s' % (len(data), fmt), *data))
        views.append(dict(buffer=0, byteOffset=off, byteLength=len(bin_) - off, target=target))
        a = dict(bufferView=len(views) - 1, componentType=comp, count=count, type=typ)
        if mn: a['min'] = mn; a['max'] = mx
        accs.append(a); return len(accs) - 1
    gmeshes = []; nodes = []
    for name, prims in meshes:
        ps = []
        for mat, pr in sorted(prims.items()):
            pos = [c for p in pr['pos'] for c in p]; nor = [c for n in pr['nor'] for c in n]
            mn = [min(p[i] for p in pr['pos']) for i in range(3)]; mx = [max(p[i] for p in pr['pos']) for i in range(3)]
            ap = add(pos, 'f', 5126, 'VEC3', len(pr['pos']), 34962, mn, mx)
            an = add(nor, 'f', 5126, 'VEC3', len(pr['nor']), 34962)
            big = len(pr['pos']) > 65535
            ai = add(pr['idx'], 'I' if big else 'H', 5125 if big else 5123, 'SCALAR', len(pr['idx']), 34963)
            ps.append(dict(attributes=dict(POSITION=ap, NORMAL=an), indices=ai, material=mat))
        gmeshes.append(dict(name=name, primitives=ps)); nodes.append(dict(name=name, mesh=len(gmeshes) - 1))
    while len(bin_) % 4: bin_.append(0)
    gltf = dict(asset=dict(version='2.0', generator='liquidy tools/site/foldable.py'), scene=0, scenes=[dict(nodes=list(range(len(nodes))))],
                nodes=nodes, meshes=gmeshes, accessors=accs, bufferViews=views, buffers=[dict(byteLength=len(bin_))],
                materials=[dict(name=m['name'], pbrMetallicRoughness=dict(baseColorFactor=m['baseColorFactor'], metallicFactor=m['metallicFactor'],
                                roughnessFactor=m['roughnessFactor'])) for m in MATS])
    j = json.dumps(gltf, separators=(',', ':')).encode()
    while len(j) % 4: j += b' '
    with open(out, 'wb') as f:
        f.write(struct.pack('<III', 0x46546C67, 2, 12 + 8 + len(j) + 8 + len(bin_)))
        f.write(struct.pack('<II', len(j), 0x4E4F534A)); f.write(j)
        f.write(struct.pack('<II', len(bin_), 0x004E4942)); f.write(bin_)


if __name__ == '__main__':
    B = load(sys.argv[1])
    mes = {b['old']: b for b in B.blocks if b['code'] == 'ME'}
    out = []; info = {}
    for b in B.blocks:
        if b['code'] != 'OB': continue
        o = b['off']; n = B.get(B.get(o, 'Object', 'id'), 'ID', 'name')[2:]
        if n not in PARTS: continue
        scr = PARTS[n] == 'screen'
        prims, P, faces, fm = geometry(mesh_data(B, mes[B.get(o, 'Object', 'data')]), shift=PARTS[n] not in ('hinge', 'screen'),
                                       mat_base=3 if scr else 0)
        out.append((PARTS[n], prims))
        # the screen (glass) side: faces of material 2 lying in the hinge plane x ≈ 0
        gl = [P[v] for fi, f in enumerate(faces) if fm[fi] == 2 for v in f]
        if gl: info.setdefault('glass_x', {})[PARTS[n]] = [min(p[0] for p in gl), max(p[0] for p in gl)]
        if gl:
            info[PARTS[n]] = dict(y=[min(p[1] for p in gl), max(p[1] for p in gl)], z=[min(p[2] for p in gl), max(p[2] for p in gl)])
        xs = [p[0] for p in P]; ys = [p[1] for p in P]; zs = [p[2] for p in P]
        info.setdefault('bounds', {})[PARTS[n]] = dict(x=[min(xs), max(xs)], y=[min(ys), max(ys)], z=[min(zs), max(zs)])
    glb(out, 'site/media/foldable.glb')
    print(json.dumps(info, indent=1)); print('site/media/foldable.glb', os.path.getsize('site/media/foldable.glb') // 1024, 'KB')
