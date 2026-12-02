"""Minimal reader for Blender 5 .blend files (header BLENDER17-01): blocks + SDNA, read structs by name."""
import struct, sys

class Blend:
    def __init__(self, path):
        d = self.d = open(path, 'rb').read()
        assert d[:7] == b'BLENDER'
        hs = int(d[7:9]); self.ver = d[9:hs]
        p = hs
        self.blocks = []; self.by_ptr = {}
        while p < len(d):
            code = d[p:p+4]; sdna, = struct.unpack_from('<i', d, p+4); old, length, nr = struct.unpack_from('<Qqq', d, p+8)
            p += 32
            b = dict(code=code.rstrip(b'\0').decode('latin1'), sdna=sdna, old=old, len=length, nr=nr, off=p)
            self.blocks.append(b); 
            if old: self.by_ptr[old] = b
            p += length
            if code == b'ENDB': break
        dna = next(b for b in self.blocks if b['code'] == 'DNA1'); self.parse_dna(d[dna['off']:dna['off']+dna['len']])

    def parse_dna(self, s):
        p = 4
        def align(p): return (p + 3) & ~3
        assert s[p:p+4] == b'NAME'; p += 4; n, = struct.unpack_from('<i', s, p); p += 4
        names = []
        for _ in range(n):
            e = s.index(b'\0', p); names.append(s[p:e].decode()); p = e + 1
        p = align(p); assert s[p:p+4] == b'TYPE'; p += 4; n, = struct.unpack_from('<i', s, p); p += 4
        types = []
        for _ in range(n):
            e = s.index(b'\0', p); types.append(s[p:e].decode()); p = e + 1
        p = align(p); assert s[p:p+4] == b'TLEN'; p += 4
        tlen = list(struct.unpack_from('<%dh' % len(types), s, p)); p += 2 * len(types)
        p = align(p); assert s[p:p+4] == b'STRC'; p += 4; n, = struct.unpack_from('<i', s, p); p += 4
        self.structs = []; self.struct_by_name = {}
        for _ in range(n):
            t, nf = struct.unpack_from('<hh', s, p); p += 4
            fields = []; off = 0
            for _ in range(nf):
                ft, fn = struct.unpack_from('<hh', s, p); p += 4
                name = names[fn]; size = self.field_size(types[ft], tlen[ft], name)
                fields.append((types[ft], name, off, size)); off += size
            st = dict(name=types[t], fields=fields, size=tlen[t])
            self.structs.append(st); self.struct_by_name[types[t]] = st
        self.types, self.tlen = types, tlen

    @staticmethod
    def field_size(tname, tl, name):
        n = 1
        import re
        for m in re.findall(r'\[(\d+)\]', name): n *= int(m)
        if name.startswith('*') or name.startswith('(*'): return 8 * n
        return tl * n

    def fields(self, sname):
        return {f[1].split('[')[0].lstrip('*'): f for f in self.struct_by_name[sname]['fields']}

    def get(self, b_off, sname, field, base=0):
        f = self.fields(sname)[field]; t, name, off, size = f
        o = b_off + off
        if name.startswith('*') or name.startswith('(*'): return struct.unpack_from('<Q', self.d, o)[0]
        fmt = {'float': 'f', 'int': 'i', 'short': 'h', 'char': 'b', 'double': 'd', 'uchar': 'B', 'int64_t': 'q', 'uint64_t': 'Q',
               'int8_t': 'b', 'uint8_t': 'B', 'int16_t': 'h', 'int32_t': 'i', 'uint32_t': 'I', 'ushort': 'H'}.get(t)
        if fmt is None: return o  # sub-struct: return its offset
        cnt = size // struct.calcsize(fmt)
        if t == 'char' and cnt > 1: return self.d[o:o+size].split(b'\0')[0].decode('latin1', 'replace')
        v = struct.unpack_from('<%d%s' % (cnt, fmt), self.d, o)
        return v if cnt > 1 else v[0]

    def blocks_of(self, sname):
        i = self.types.index(sname)
        idx = [k for k, st in enumerate(self.structs) if st['name'] == sname][0]
        return [b for b in self.blocks if b['sdna'] == idx and b['code'] not in ('DATA',)] + []

    def sdna_name(self, b): return self.structs[b['sdna']]['name']

if __name__ == '__main__':
    B = Blend(sys.argv[1]); print('version', B.ver, 'blocks', len(B.blocks))
    from collections import Counter
    print(Counter(b['code'] for b in B.blocks).most_common(20))
    for b in B.blocks:
        if b['code'] == 'OB':
            o = b['off']; ID = B.get(o, 'Object', 'id')
            name = B.get(ID, 'ID', 'name'); typ = B.get(o, 'Object', 'type'); data = B.get(o, 'Object', 'data'); par = B.get(o, 'Object', 'parent')
            print('OB', name, 'type', typ, 'data', hex(data), 'parent', hex(par))
    for b in B.blocks:
        if b['code'] == 'ME':
            o = b['off']; ID = B.get(o, 'Mesh', 'id'); print('ME', B.get(ID, 'ID', 'name'), 'verts', B.get(o, 'Mesh', 'verts_num'), 'faces', B.get(o, 'Mesh', 'faces_num'), 'corners', B.get(o, 'Mesh', 'corners_num'), 'ptr', hex(b['old']))
    for b in B.blocks:
        if b['code'] == 'MA':
            o = b['off']; ID = B.get(o, 'Material', 'id'); print('MA', B.get(ID, 'ID', 'name'), 'rgb', [round(x,2) for x in (B.get(o,'Material','r'),B.get(o,'Material','g'),B.get(o,'Material','b'))])
    for b in B.blocks:
        if b['code'] == 'IM':
            o = b['off']; ID = B.get(o, 'Image', 'id'); print('IM', B.get(ID, 'ID', 'name'), B.get(o, 'Image', 'filepath'))

def mesh_data(B, me_block):
    """positions, face offsets, corner verts, uv (corner), per-vertex group weights, material index per face"""
    o = me_block['off']; g = lambda f: B.get(o, 'Mesh', f)
    # pointers are unique only within one ID's run of DATA blocks
    i0 = B.blocks.index(me_block); local = {}
    for bb in B.blocks[i0 + 1:]:
        if bb['code'] != 'DATA': break
        local[bb['old']] = bb
    class _L(dict):
        def get(self, k, d=None): return local.get(k, d)
        def __getitem__(self, k): return local[k]
    by = _L()
    nv, nf, nl = g('totvert'), g('totpoly'), g('totloop')
    def data(ptr):
        b = by.get(ptr); return b
    out = dict(name=B.get(g('id'), 'ID', 'name')[2:], nv=nv, nf=nf, nl=nl, attrs={})
    st = B.get(o, 'Mesh', 'attribute_storage')
    arr = B.get(st, 'AttributeStorage', 'dna_attributes'); n = B.get(st, 'AttributeStorage', 'dna_attributes_num')
    ab = by.get(arr)
    asz = B.struct_by_name['Attribute']['size']
    for i in range(n):
        ao = ab['off'] + i * asz
        name = B.d[by[B.get(ao, 'Attribute', 'name')]['off']:].split(b'\0')[0].decode()
        dt, dom, stt = B.get(ao, 'Attribute', 'data_type'), B.get(ao, 'Attribute', 'domain'), B.get(ao, 'Attribute', 'storage_type')
        dp = B.get(ao, 'Attribute', 'data')
        arrb = by.get(dp)
        if arrb is None: continue
        if stt == 0:   # array
            dptr = B.get(arrb['off'], 'AttributeArray', 'data'); size = B.get(arrb['off'], 'AttributeArray', 'size')
            db = by.get(dptr)
            out['attrs'][name] = dict(dt=dt, dom=dom, size=size, raw=B.d[db['off']:db['off'] + db['len']] if db else None)
        else:
            out['attrs'][name] = dict(dt=dt, dom=dom, single=True, raw=B.d[arrb['off']:arrb['off'] + arrb['len']])
    po = by.get(g('poly_offset_indices'))
    out['face_off'] = struct.unpack_from('<%di' % (nf + 1), B.d, po['off']) if po else None
    # vertex groups
    dv = by.get(g('dvert'))
    if dv:
        dvs = B.struct_by_name['MDeformVert']['size']; mws = B.struct_by_name['MDeformWeight']['size']
        groups = []
        for i in range(nv):
            vo = dv['off'] + i * dvs
            wp = B.get(vo, 'MDeformVert', 'dw'); tw = B.get(vo, 'MDeformVert', 'totweight')
            ws = []
            if wp and tw:
                wb = by[wp]
                for k in range(tw):
                    wo = wb['off'] + k * mws; ws.append((B.get(wo, 'MDeformWeight', 'def_nr'), B.get(wo, 'MDeformWeight', 'weight')))
            groups.append(ws)
        out['weights'] = groups
    names = []
    lb = B.get(o, 'Mesh', 'vertex_group_names')
    first = B.get(lb, 'ListBase', 'first')
    while first:
        bb = by[first]; names.append(B.get(bb['off'], 'bDeformGroup', 'name')); first = B.get(bb['off'], 'bDeformGroup', 'next')
    out['group_names'] = names
    return out
