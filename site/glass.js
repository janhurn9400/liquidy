/*
 * Liquid Glass for the page — real refraction in every browser (WebGL 2).
 *
 * Browsers can't refract the live page behind an element (only Chromium filters the backdrop through SVG), so we give
 * the shader the picture behind the glass ourselves, like the app does (glass/WallpaperGlass samples the wallpaper):
 *  - scenes with a procedural background (the hero's pastel wash, the drifting colour orbs behind the cards) draw it in
 *    the shader;
 *  - scenes over the normal page (the nav capsule, the features tab bar) get a copy of the page under them, drawn by a
 *    small rasteriser (Backdrop below) from the live DOM every frame: boxes, text, images, the playing videos and the
 *    other canvases (the 3D foldable, the glass scenes) — so they bend whatever scrolls underneath.
 * Every glass shape bends its background inwards along its rim (a circular lens profile, like the clock glass), adds
 * a little frost, saturation, an optional tint, a specular rim lit from the pointer and a soft shadow. Shapes with the
 * same group melt together (smooth union: the download menu flowing out of its button). Layer-1 shapes (the tab
 * bar's bubble) refract everything below them, layer-0 glass and the icon layer included.
 * The DOM element stays on top for its text and clicks.
 */
(function () {
  var MAX = 8;
  var VS = '#version 300 es\nin vec2 a;void main(){gl_Position=vec4(a,0.,1.);}';

  /** GLSL for the glass of one layer: blends every group of that layer into `col` at p, sampling the background
   *  through `sample` (a function name) */
  function glassLoop(layer, sample) {
    return [
      '  for(int i=0;i<' + MAX + ';i++){ if(i>=count) break; if(lay[i]!=' + layer + '||!lead(i)) continue;',
      '    vec4 s=shp[i]; vec4 g=shp2[i]; float zone=g.y, bend=g.z; vec2 c=s.xy+s.zw*.5;',
      '    float sd=sdG(p,i); if(sd>1.) continue;',
      '    vec2 e=vec2(.5,0.); vec2 n=vec2(sdG(p+e.xy,i)-sdG(p-e.xy,i),sdG(p+e.yx,i)-sdG(p-e.yx,i)); n/=max(length(n),1e-5);',
      '    vec4 tn=gtint(p,i);',
      '    float aa=clamp(.5-sd*dpr,0.,1.)*g.w; if(aa<=0.) continue;',
      '    float depth=max(-sd,0.), t=clamp(1.-depth/zone,0.,1.), m=1.-sqrt(1.-t*t);',
      '    vec2 sp=c+(p-n*m*bend-c)/mag[i]; float fr=frost[i];',      // sample further in; mag > 1 magnifies
      '    vec3 gc=(' + sample + '(sp)*2.+' + sample + '(sp+vec2(fr,0.))+' + sample + '(sp-vec2(fr,0.))+' + sample + '(sp+vec2(0.,fr))+' + sample + '(sp-vec2(0.,fr)))/6.;',
      '    gc=sat(gc,1.35); gc=mix(gc,tn.rgb,tn.a); gc+=.03;',
      '    float spec=pow(max(dot(n,L),0.),2.), back=pow(max(-dot(n,L),0.),2.);',
      '    float rim=smoothstep(1.6,0.,depth);',
      '    gc+=rim*(.20+.60*spec+.28*back)+exp(-depth/4.)*(.16*spec+.07*back);',
      '    gc-=.05*exp(-depth/1.2)*(1.-spec);',
      '    col=mix(col,gc,aa); cov=max(cov,aa); }'
    ].join('\n');
  }
  function shadowLoop(layer) {
    return '  for(int i=0;i<' + MAX + ';i++){ if(i>=count) break; if(lay[i]!=' + layer + '||!lead(i)) continue;' +
      ' float sd=sdG(p-vec2(0.,6.),i); float k=.10*shp2[i].w*exp(-max(sd,0.)/7.)*step(0.,sd); col*=1.-k; shade=max(shade,k); }';
  }

  var FS = [
    '#version 300 es',
    'precision highp float;out vec4 outColor;',
    'uniform vec2 res;uniform float dpr,time,lightA;uniform int mode,count;uniform vec3 base;',
    'uniform vec4 shp[' + MAX + '],shp2[' + MAX + '],tint[' + MAX + '];',
    'uniform float mag[' + MAX + '],grp[' + MAX + '],gk[' + MAX + '],frost[' + MAX + '];uniform int lay[' + MAX + '];',
    'uniform sampler2D txt;uniform vec4 txtR;uniform vec3 txtP;',      // glass text: rect, alpha, texel size, rim px
    'uniform sampler2D bgTex;uniform sampler2D icoTex;uniform float icoOn;',
    'vec2 L;',
    'float orb(vec2 p,vec2 c,float r){return smoothstep(r,r*.86,length(p-c));}',
    'vec3 bgc(vec2 p){',
    '  if(mode==3) return texture(bgTex,clamp(p/res,0.,1.)).rgb;',      // a copy of the page under the glass
    '  vec3 c=base; vec2 u=p/res; float s=max(res.x,res.y), t=time*.06;',
    '  vec2 o1=vec2(sin(t),cos(t*.8))*.04, o2=vec2(cos(t*.7),sin(t*1.1))*.05, o3=vec2(sin(t*1.3),cos(t*.6))*.04;',
    '  if(mode==2){',      // behind the cards: colour orbs with clear edges, so the glass visibly bends them
    '    float m=min(res.x,res.y);',
    '    c=mix(c,vec3(.80,.74,1.),orb(p,(vec2(.18,.30)+o1)*res,.30*m));',
    '    c=mix(c,vec3(1.,.78,.88),orb(p,(vec2(.80,.22)+o2)*res,.26*m));',
    '    c=mix(c,vec3(.74,.86,1.),orb(p,(vec2(.55,.62)+o3)*res,.34*m));',
    '    c=mix(c,vec3(1.,.87,.74),orb(p,(vec2(.30,.82)-o2)*res,.22*m));',
    '    c=mix(c,vec3(.86,.78,1.),orb(p,(vec2(.88,.80)-o1)*res,.24*m));',
    '    c=mix(c,vec3(.70,.66,.98),orb(p,(vec2(.45,.12)+o3*.5)*res,.12*m));',
    '    c=mix(c,vec3(1.,.70,.80),orb(p,(vec2(.68,.42)-o3*.6)*res,.09*m));',
    '    return c; }',
    '  c=mix(c,vec3(.74,.67,1.),.80*exp(-dot(u*res-(vec2(.26,.40)+o1)*res,u*res-(vec2(.26,.40)+o1)*res)/pow(.34*s,2.)));',
    '  c=mix(c,vec3(1.,.66,.82),.72*exp(-dot(u*res-(vec2(.76,.50)+o2)*res,u*res-(vec2(.76,.50)+o2)*res)/pow(.32*s,2.)));',
    '  c=mix(c,vec3(.64,.80,1.),.70*exp(-dot(u*res-(vec2(.48,.78)+o3)*res,u*res-(vec2(.48,.78)+o3)*res)/pow(.34*s,2.)));',
    '  c=mix(c,vec3(1.,.80,.62),.45*exp(-dot(u*res-(vec2(.62,.22)-o1)*res,u*res-(vec2(.62,.22)-o1)*res)/pow(.22*s,2.)));',
    '  c=mix(c,vec3(.80,.70,1.),.50*exp(-dot(u*res-(vec2(.10,.85)-o2)*res,u*res-(vec2(.10,.85)-o2)*res)/pow(.26*s,2.)));',
    '  return c; }',
    'vec3 sat(vec3 c,float s){float l=dot(c,vec3(.2126,.7152,.0722));return mix(vec3(l),c,s);}',
    'float sdI(vec2 p,int i){vec4 s=shp[i];float r=shp2[i].x;vec2 q=abs(p-s.xy-s.zw*.5)-(s.zw*.5-r);return length(max(q,0.))+min(max(q.x,q.y),0.)-r;}',
    'float smin(float a,float b,float k){float h=clamp(.5+.5*(b-a)/k,0.,1.);return mix(b,a,h)-k*h*(1.-h);}',
    'bool lead(int i){for(int j=0;j<' + MAX + ';j++){ if(j>=i) break; if(grp[j]==grp[i]) return false; } return true;}',
    'float sdG(vec2 p,int i){float d=1e5; for(int j=0;j<' + MAX + ';j++){ if(j>=count) break; if(grp[j]!=grp[i]) continue;',
    '  float dj=sdI(p,j); d=d>9e4?dj:smin(d,dj,max(gk[i],.001)); } return d;}',
    'vec4 gtint(vec2 p,int i){vec4 t=vec4(0.);float ws=0.; for(int j=0;j<' + MAX + ';j++){ if(j>=count) break; if(grp[j]!=grp[i]) continue;',
    '  float w=exp(-max(sdI(p,j),0.)/max(gk[i],1.))*shp2[j].w; t+=vec4(tint[j].rgb*tint[j].a,tint[j].a)*w; ws+=w; }',
    '  return ws>0.&&t.a>0.?vec4(t.rgb/t.a,t.a/ws):tint[i];}',
    // layer 0: background + glass text + layer-0 glass
    'vec3 base0(vec2 p){ vec3 col=bgc(p); float cov=0., shade=0.;',
    shadowLoop(0),
    '  if(txtP.x>0.){ vec2 uv=(p-txtR.xy)/txtR.zw;',
    '    if(uv.x>0.&&uv.y>0.&&uv.x<1.&&uv.y<1.){ float m=texture(txt,uv).r;',
    '      if(m>0.){ vec2 e=vec2(txtP.y,txtP.y*txtR.z/txtR.w);',
    '        vec2 gr=vec2(texture(txt,uv+vec2(e.x,0.)).g-texture(txt,uv-vec2(e.x,0.)).g, texture(txt,uv+vec2(0.,e.y)).g-texture(txt,uv-vec2(0.,e.y)).g);',
    '        float hgt=texture(txt,uv).g, sl=clamp(length(gr)*txtP.z,0.,1.); vec2 n=-gr/max(length(gr),1e-5);',
    '        vec2 sp=p-n*(1.-sqrt(1.-sl*sl))*txtP.z*1.6;',
    '        vec3 gc=(bgc(sp)*2.+bgc(sp+vec2(1.5,0.))+bgc(sp-vec2(1.5,0.))+bgc(sp+vec2(0.,1.5))+bgc(sp-vec2(0.,1.5)))/6.;',
    '        gc=sat(gc,1.4); gc=mix(gc,vec3(1.),.10); gc+=.03;',
    '        float spec=pow(max(dot(n,L),0.),2.), back=pow(max(-dot(n,L),0.),2.), edge=smoothstep(.58,.46,hgt);',
    '        gc+=edge*(.10+.42*spec+.16*back)+sl*(.10*spec); gc-=.04*edge*(1.-spec);',
    '        col=mix(col,gc,m*txtP.x); } } }',
    glassLoop(0, 'bgc'),
    '  return col; }',
    // the icon layer sits on layer-0 glass (the tab bar's symbols), under layer 1
    'vec3 base1(vec2 p){ vec3 col=base0(p); if(icoOn>0.){ vec4 ic=texture(icoTex,clamp(p/res,0.,1.)); col=mix(col,ic.rgb/max(ic.a,1e-4),ic.a); } return col; }',
    'float cover0(vec2 p){ float c=0.; for(int i=0;i<' + MAX + ';i++){ if(i>=count) break; if(lay[i]!=0||!lead(i)) continue;',
    '  c=max(c,clamp(.5-sdG(p,i)*dpr,0.,1.)*shp2[i].w); } return c; }',
    'float shade0(vec2 p){ float k=0.; for(int i=0;i<' + MAX + ';i++){ if(i>=count) break; if(!lead(i)) continue;',
    '  float sd=sdG(p-vec2(0.,6.),i); k=max(k,.10*shp2[i].w*exp(-max(sd,0.)/7.)*step(0.,sd)); } return k; }',
    'void main(){',
    '  vec2 p=vec2(gl_FragCoord.x,res.y*dpr-gl_FragCoord.y)/dpr; L=vec2(cos(lightA),-sin(lightA));',
    '  vec3 col=base1(p); float cov=cover0(p), shade=0.;',
    shadowLoop(1),
    glassLoop(1, 'base1'),
    '  if(mode==3){',      // over the real page: only the glass (and its shadow) is drawn, the rest stays the page
    '    float a=max(cov, icoOn>0.?texture(icoTex,clamp(p/res,0.,1.)).a:0.); float sh=shade0(p);',
    '    outColor=vec4(col*a,a+sh*(1.-a)); return; }      // premultiplied',
    '  outColor=vec4(col,1.); }'
  ].join('\n');

  function compile(gl, type, src) {
    var s = gl.createShader(type); gl.shaderSource(s, src); gl.compileShader(s);
    if (!gl.getShaderParameter(s, gl.COMPILE_STATUS)) throw new Error(gl.getShaderInfoLog(s));
    return s;
  }

  var busyUntil = 0, scenes = [], light = 135 * Math.PI / 180, t0 = performance.now();

  // ── Backdrop: a copy of the page under a rect, drawn from the live DOM ──────────────────────────────────────────
  var Backdrop = (function () {
    var list = null, frameId = 0, rectCache = new Map(), opCache = new Map(), posters = new Map();
    function skip(el) { return el.matches('script,style,noscript,template,[data-lg-self],.nav,.hint'); }
    function build() {
      list = [];
      (function walk(el) {
        if (skip(el)) return;
        var st = getComputedStyle(el);
        if (st.display === 'none' || st.visibility === 'hidden') return;
        var tag = el.tagName, r = el.getBoundingClientRect();
        if (tag === 'CANVAS') { list.push({ k: 'canvas', el: el }); return; }
        if (tag === 'VIDEO') { list.push({ k: 'video', el: el, fit: st.objectFit, rad: parseFloat(st.borderTopLeftRadius) || 0 }); return; }
        if (tag === 'IMG') { list.push({ k: 'img', el: el, rad: parseFloat(st.borderTopLeftRadius) || 0 }); return; }
        if (tag === 'svg' || tag === 'SVG') return;
        var bg = st.backgroundColor, steel = el.classList.contains('screen');
        if (steel || (bg && !/rgba\(.*,\s*0\)$/.test(bg) && bg !== 'transparent')) {
          list.push({ k: 'box', el: el, color: steel ? '#0a0a0b' : bg, ring: steel ? parseFloat(st.borderTopWidth) || 3 : 0,
            rad: parseFloat(st.borderTopLeftRadius) || 0 });
        }
        var words = [];
        for (var n = el.firstChild; n; n = n.nextSibling) {
          if (n.nodeType === 3 && /\S/.test(n.data)) {
            var re = /\S+/g, m;
            while ((m = re.exec(n.data))) {
              var rg = document.createRange(); rg.setStart(n, m.index); rg.setEnd(n, m.index + m[0].length);
              var wr = rg.getBoundingClientRect();
              if (wr.width) words.push({ t: m[0], dx: wr.left - r.left, dy: wr.top - r.top, h: wr.height });
            }
          } else if (n.nodeType === 1) walk(n);
        }
        if (words.length) {
          var col = st.color; if (/rgba\(.*,\s*0\)$/.test(col)) col = '#8f72f2';   // gradient text
          list.push({ k: 'text', el: el, words: words, w0: r.width || 1, size: parseFloat(st.fontSize), color: col,
            font: st.fontStyle + ' ' + st.fontWeight + ' {s}px ' + st.fontFamily, ls: parseFloat(st.letterSpacing) || 0 });
        }
      })(document.body);
    }
    function rect(el) { var r = rectCache.get(el); if (!r) { r = el.getBoundingClientRect(); rectCache.set(el, r); } return r; }
    function opacity(el) {
      if (!el || el === document.documentElement) return 1;
      var o = opCache.get(el); if (o != null) return o;
      o = (+getComputedStyle(el).opacity) * opacity(el.parentElement); opCache.set(el, o); return o;
    }
    function rr(g, x, y, w, h, r) { g.beginPath(); if (g.roundRect) g.roundRect(x, y, w, h, Math.min(r, w / 2, h / 2)); else g.rect(x, y, w, h); }
    /** draws the page inside the viewport rect R into g (already scaled to css px, origin at R); returns whether
     *  something live (video / canvas) was drawn */
    function draw(g, R) {
      if (!list) build();
      frameId++; rectCache.clear(); opCache.clear();
      var live = false;
      g.save(); g.fillStyle = getComputedStyle(document.body).backgroundColor || '#fff'; g.fillRect(0, 0, R.w, R.h);
      g.translate(-R.x, -R.y);
      for (var i = 0; i < list.length; i++) {
        var it = list[i], r = rect(it.el);
        if (r.right < R.x || r.left > R.x + R.w || r.bottom < R.y || r.top > R.y + R.h || !r.width) continue;
        var o = opacity(it.el); if (o <= .01) continue;
        g.globalAlpha = o;
        if (it.k === 'box') {
          if (it.ring) { g.fillStyle = '#c8cad0'; rr(g, r.left, r.top, r.width, r.height, it.rad); g.fill();
            g.fillStyle = it.color; rr(g, r.left + it.ring, r.top + it.ring, r.width - 2 * it.ring, r.height - 2 * it.ring, it.rad - it.ring); g.fill(); }
          else { g.fillStyle = it.color; rr(g, r.left, r.top, r.width, r.height, it.rad); g.fill(); }
        } else if (it.k === 'text') {
          var k = r.width / it.w0, size = it.size * k;
          g.font = it.font.replace('{s}', size.toFixed(2)); g.fillStyle = it.color; g.textBaseline = 'middle';
          if ('letterSpacing' in g) g.letterSpacing = (it.ls * k) + 'px';
          for (var j = 0; j < it.words.length; j++) {
            var w = it.words[j]; g.fillText(w.t, r.left + w.dx * k, r.top + (w.dy + w.h / 2) * k);
          }
        } else {
          var src = it.el;
          if (it.k === 'video' && src.readyState < 2) {
            var pu = src.getAttribute('poster'); if (!pu) continue;
            var pi = posters.get(pu); if (!pi) { pi = new Image(); pi.src = pu; posters.set(pu, pi); }
            if (!pi.complete || !pi.naturalWidth) continue; src = pi;
          } else if (it.k === 'video' || it.k === 'canvas') live = true;
          try {
            g.save();
            if (it.rad) { rr(g, r.left, r.top, r.width, r.height, it.rad); g.clip(); }
            var sw = src.videoWidth || src.naturalWidth || src.width, sh = src.videoHeight || src.naturalHeight || src.height;
            if (it.fit === 'cover' && sw && sh) {   // object-fit: cover
              var s = Math.max(r.width / sw, r.height / sh), cw = r.width / s, ch = r.height / s;
              g.drawImage(src, (sw - cw) / 2, (sh - ch) / 2, cw, ch, r.left, r.top, r.width, r.height);
            } else g.drawImage(src, r.left, r.top, r.width, r.height);
            g.restore();
          } catch (e) { g.restore(); }
        }
      }
      g.restore(); g.globalAlpha = 1;
      return live;
    }
    var rebuild = function () { list = null; };
    addEventListener('resize', rebuild);
    if (document.fonts) document.fonts.ready.then(rebuild);
    addEventListener('load', rebuild);
    return { draw: draw, rebuild: rebuild };
  })();

  /**
   * opts: host (element the canvas fills, behind its content), mode (0 hero wash, 2 orbs, 3 the page underneath),
   * base ([r,g,b]), margin (px the canvas reaches past the host, for shadows / a growing bubble),
   * shapes: () => [{ el | rect:{x,y,w,h} (canvas px), r, zone, bend, tint:[r,g,b,a], alpha, mag, group, melt,
   *   layer, frost }], text: () => {…} (glass text), icons: (g, w, h) => draw the icon layer (mode 3), animate
   */
  function scene(opts) {
    var cv = document.createElement('canvas');
    cv.className = 'lg-canvas'; cv.setAttribute('aria-hidden', 'true');
    if (opts.margin) cv.style.cssText = 'inset:' + -opts.margin + 'px;width:calc(100% + ' + 2 * opts.margin + 'px);height:calc(100% + ' + 2 * opts.margin + 'px)';
    opts.host.insertBefore(cv, opts.host.firstChild);
    opts.host.style.isolation = 'isolate';   // the canvas (z-index −1) stays behind the host's content, inside it
    if (opts.mode === 3) opts.host.setAttribute('data-lg-self', '');   // never copied into its own backdrop
    var gl = cv.getContext('webgl2', { antialias: false, premultipliedAlpha: opts.mode === 3, preserveDrawingBuffer: true, alpha: opts.mode === 3 });
    if (!gl) { cv.remove(); opts.host.classList.add('lg-fallback'); return null; }
    var pr = gl.createProgram();
    gl.attachShader(pr, compile(gl, gl.VERTEX_SHADER, VS)); gl.attachShader(pr, compile(gl, gl.FRAGMENT_SHADER, FS));
    gl.linkProgram(pr); gl.useProgram(pr);
    var b = gl.createBuffer(); gl.bindBuffer(gl.ARRAY_BUFFER, b);
    gl.bufferData(gl.ARRAY_BUFFER, new Float32Array([-1, -1, 3, -1, -1, 3]), gl.STATIC_DRAW);
    var al = gl.getAttribLocation(pr, 'a'); gl.enableVertexAttribArray(al); gl.vertexAttribPointer(al, 2, gl.FLOAT, false, 0, 0);
    var U = {};
    ['res', 'dpr', 'time', 'lightA', 'mode', 'count', 'base', 'shp', 'shp2', 'tint', 'mag', 'grp', 'gk', 'frost', 'lay',
     'txt', 'txtR', 'txtP', 'bgTex', 'icoTex', 'icoOn'].forEach(function (k) { U[k] = gl.getUniformLocation(pr, k); });
    gl.uniform1i(U.txt, 0); gl.uniform1i(U.bgTex, 1); gl.uniform1i(U.icoTex, 2);
    var empty = function () { var t = gl.createTexture(); gl.bindTexture(gl.TEXTURE_2D, t);
      gl.texImage2D(gl.TEXTURE_2D, 0, gl.RGBA, 1, 1, 0, gl.RGBA, gl.UNSIGNED_BYTE, new Uint8Array(4)); return t; };
    var sc = { opts: opts, cv: cv, gl: gl, U: U, visible: true, dirty: true, live: false, bgTex: empty(), icoTex: empty() };
    if (opts.mode === 3) { sc.bc = document.createElement('canvas'); sc.ic = document.createElement('canvas'); }
    if ('IntersectionObserver' in window) new IntersectionObserver(function (es) {
      sc.visible = es[0].isIntersecting; if (sc.visible) kick();
    }).observe(opts.host);
    scenes.push(sc); kick();
    return { redraw: function () { sc.dirty = true; kick(); }, canvas: cv };
  }

  function upload(gl, unit, tex, src) {
    gl.activeTexture(gl.TEXTURE0 + unit); gl.bindTexture(gl.TEXTURE_2D, tex);
    gl.pixelStorei(gl.UNPACK_PREMULTIPLY_ALPHA_WEBGL, false);
    gl.texImage2D(gl.TEXTURE_2D, 0, gl.RGBA, gl.RGBA, gl.UNSIGNED_BYTE, src);
    gl.texParameteri(gl.TEXTURE_2D, gl.TEXTURE_MIN_FILTER, gl.LINEAR); gl.texParameteri(gl.TEXTURE_2D, gl.TEXTURE_MAG_FILTER, gl.LINEAR);
    gl.texParameteri(gl.TEXTURE_2D, gl.TEXTURE_WRAP_S, gl.CLAMP_TO_EDGE); gl.texParameteri(gl.TEXTURE_2D, gl.TEXTURE_WRAP_T, gl.CLAMP_TO_EDGE);
  }

  function draw(sc) {
    var o = sc.opts, gl = sc.gl, host = sc.cv.getBoundingClientRect();
    var dpr = Math.min(window.devicePixelRatio || 1, 2), w = Math.round(host.width), h = Math.round(host.height);
    if (!w || !h) return;
    if (sc.cv.width !== Math.round(w * dpr) || sc.cv.height !== Math.round(h * dpr)) {
      sc.cv.width = Math.round(w * dpr); sc.cv.height = Math.round(h * dpr);
    }
    gl.viewport(0, 0, sc.cv.width, sc.cv.height);
    var sh = (o.shapes ? o.shapes() : []).slice(0, MAX);   // first: the shapes may advance animations the icons follow
    if (o.mode === 3) {   // the page under the canvas, and the icon layer
      var k = Math.min(dpr, 1.5), bc = sc.bc;
      if (bc.width !== Math.round(w * k) || bc.height !== Math.round(h * k)) { bc.width = Math.round(w * k); bc.height = Math.round(h * k); }
      var g = bc.getContext('2d'); g.setTransform(k, 0, 0, k, 0, 0);
      sc.live = Backdrop.draw(g, { x: host.left, y: host.top, w: w, h: h });
      upload(gl, 1, sc.bgTex, bc);
      if (o.icons) {
        var ic = sc.ic; if (ic.width !== sc.cv.width || ic.height !== sc.cv.height) { ic.width = sc.cv.width; ic.height = sc.cv.height; }
        var ig = ic.getContext('2d'); ig.setTransform(dpr, 0, 0, dpr, 0, 0); ig.clearRect(0, 0, w, h);
        o.icons(ig, w, h, host); upload(gl, 2, sc.icoTex, ic);
      }
    }
    var A = [], B = [], C = [], M = [], G = [], K = [], F = [], Y = [];
    sh.forEach(function (s) {
      var r = s.rect;
      if (!r && s.el) { var e = s.el.getBoundingClientRect(); r = { x: e.left - host.left, y: e.top - host.top, w: e.width, h: e.height }; }
      var rad = s.r != null ? s.r : Math.min(r.w, r.h) / 2;
      rad = Math.min(rad, r.w / 2, r.h / 2);
      var zone = s.zone || Math.min(16, Math.min(r.w, r.h) * .3);
      A.push(r.x, r.y, r.w, r.h); B.push(rad, zone, s.bend != null ? s.bend : zone * 1.1, s.alpha != null ? s.alpha : 1);
      C.push.apply(C, s.tint || [1, 1, 1, .08]); M.push(s.mag || 1);
      G.push(s.group != null ? s.group : 100 + G.length); K.push(s.melt || 0); F.push(s.frost != null ? s.frost : 1.5); Y.push(s.layer || 0);
    });
    while (A.length < MAX * 4) { A.push(0, 0, 0, 0); B.push(1, 1, 0, 0); C.push(0, 0, 0, 0); }
    while (M.length < MAX) { M.push(1); G.push(200 + M.length); K.push(0); F.push(1.5); Y.push(9); }
    gl.useProgram(gl.getParameter(gl.CURRENT_PROGRAM));
    gl.uniform2f(sc.U.res, w, h); gl.uniform1f(sc.U.dpr, dpr);
    gl.uniform1f(sc.U.time, (performance.now() - t0) / 1000); gl.uniform1f(sc.U.lightA, light);
    gl.uniform1i(sc.U.mode, o.mode || 0); gl.uniform1i(sc.U.count, sh.length);
    gl.uniform4fv(sc.U.shp, A); gl.uniform4fv(sc.U.shp2, B); gl.uniform4fv(sc.U.tint, C);
    gl.uniform1fv(sc.U.mag, M); gl.uniform1fv(sc.U.grp, G); gl.uniform1fv(sc.U.gk, K); gl.uniform1fv(sc.U.frost, F);
    gl.uniform1iv(sc.U.lay, Y);
    gl.uniform3fv(sc.U.base, o.base || [.96, .96, .97]);
    gl.uniform1f(sc.U.icoOn, o.icons ? 1 : 0);
    var tx = o.text && o.text(), on = 0;
    if (tx && tx.el) {
      var e = tx.el.getBoundingClientRect();
      if (e.width > 0 && textTexture(sc, tx, e.width, e.height, dpr)) {
        gl.uniform4f(sc.U.txtR, e.left - host.left, e.top - host.top, e.width, e.height);
        gl.uniform3f(sc.U.txtP, tx.alpha != null ? tx.alpha : 1, 1 / sc.txtW, sc.txtRim * e.width / sc.txtCss);
        on = 1;
      }
    }
    if (!on) gl.uniform3f(sc.U.txtP, 0, 0, 0);
    gl.activeTexture(gl.TEXTURE0); gl.bindTexture(gl.TEXTURE_2D, sc.tex || sc.bgTex);
    gl.activeTexture(gl.TEXTURE1); gl.bindTexture(gl.TEXTURE_2D, sc.bgTex);
    gl.activeTexture(gl.TEXTURE2); gl.bindTexture(gl.TEXTURE_2D, sc.icoTex);
    gl.clearColor(0, 0, 0, 0); gl.clear(gl.COLOR_BUFFER_BIT);
    gl.drawArrays(gl.TRIANGLES, 0, 3);
    sc.dirty = false;
  }

  /** The text's mask (R) and height (G = the mask blurred over the rim width) as a texture, rebuilt when the layout
   *  width changes (not for the title's scroll scale). */
  function textTexture(sc, tx, w, h, dpr) {
    var css = Math.round(tx.el.offsetWidth); if (!css) return false;
    if (sc.txtCss === css && sc.tex) return true;
    if (!document.fonts || document.fonts.check(tx.font.replace(/\d+px/, '100px'))) {} else {
      document.fonts.load(tx.font.replace(/\d+px/, '100px')).then(function () { sc.txtCss = 0; sc.dirty = true; kick(); });
    }
    var cw = Math.round(css * Math.min(dpr, 1.5)), ch = Math.round(cw * tx.el.offsetHeight / css), k = cw / css;
    var c = document.createElement('canvas'); c.width = cw; c.height = ch;
    var g = c.getContext('2d'), size = 100; g.font = tx.font.replace(/\d+px/, size + 'px');
    size = size * cw * tx.share / g.measureText(tx.text).width;
    g.font = tx.font.replace(/\d+px/, size + 'px'); g.textAlign = 'center'; g.textBaseline = 'alphabetic';
    if ('letterSpacing' in g && tx.spacing) g.letterSpacing = (tx.spacing * size) + 'px';
    var m = g.measureText(tx.text), asc = m.actualBoundingBoxAscent || size * .72, des = m.actualBoundingBoxDescent || size * .2;
    g.fillStyle = '#fff'; g.fillText(tx.text, cw / 2, ch * tx.cy + (asc - des) / 2);
    var img = g.getImageData(0, 0, cw, ch), d = img.data, n = cw * ch, a = new Float32Array(n), b = new Float32Array(n);
    for (var i = 0; i < n; i++) a[i] = d[i * 4 + 3] / 255;
    var rim = Math.max(2, Math.round(tx.rim * size * k / 100));   // rim width ∝ letter size
    var blur = function (src, dst, r) {   // three box passes each way ≈ gaussian
      for (var pass = 0; pass < 3; pass++) {
        for (var y = 0; y < ch; y++) { var acc = 0, row = y * cw;
          for (var x = -r; x < cw + r; x++) {
            acc += (x + r < cw ? src[row + Math.min(cw - 1, x + r)] : 0) - (x - r - 1 >= 0 ? src[row + x - r - 1] : 0);
            if (x >= 0 && x < cw) dst[row + x] = acc / (2 * r + 1);
          } }
        for (var x = 0; x < cw; x++) { var acc = 0;
          for (var y = -r; y < ch + r; y++) {
            acc += (y + r < ch ? dst[Math.min(ch - 1, y + r) * cw + x] : 0) - (y - r - 1 >= 0 ? dst[(y - r - 1) * cw + x] : 0);
            if (y >= 0 && y < ch) src[y * cw + x] = acc / (2 * r + 1);
          } }
      }
    };
    b.set(a); blur(b, new Float32Array(n), Math.max(1, Math.round(rim / 2.5)));
    for (var i = 0; i < n; i++) { d[i * 4] = a[i] * 255; d[i * 4 + 1] = Math.min(1, b[i]) * 255; d[i * 4 + 2] = 0; d[i * 4 + 3] = 255; }
    var gl = sc.gl; if (!sc.tex) sc.tex = gl.createTexture();
    gl.activeTexture(gl.TEXTURE0); gl.bindTexture(gl.TEXTURE_2D, sc.tex);
    gl.pixelStorei(gl.UNPACK_PREMULTIPLY_ALPHA_WEBGL, false);
    gl.texImage2D(gl.TEXTURE_2D, 0, gl.RGBA, gl.RGBA, gl.UNSIGNED_BYTE, img);
    gl.texParameteri(gl.TEXTURE_2D, gl.TEXTURE_MIN_FILTER, gl.LINEAR); gl.texParameteri(gl.TEXTURE_2D, gl.TEXTURE_MAG_FILTER, gl.LINEAR);
    gl.texParameteri(gl.TEXTURE_2D, gl.TEXTURE_WRAP_S, gl.CLAMP_TO_EDGE); gl.texParameteri(gl.TEXTURE_2D, gl.TEXTURE_WRAP_T, gl.CLAMP_TO_EDGE);
    gl.uniform1i(sc.U.txt, 0);
    sc.txtCss = css; sc.txtW = cw; sc.txtRim = rim / k;
    if (tx.onReady) tx.onReady();
    return true;
  }

  var pending = false;
  function kick() { if (!pending) { pending = true; requestAnimationFrame(loop); } }
  function loop() {
    pending = false; var again = false;
    var reduce = matchMedia('(prefers-reduced-motion: reduce)').matches;
    // procedural scenes first: the page copies read their canvases
    scenes.slice().sort(function (a, b) { return (a.opts.mode === 3) - (b.opts.mode === 3); }).forEach(function (sc) {
      if (!sc.visible) return;
      if (sc.dirty || sc.opts.animate || sc.live) draw(sc);
      if ((sc.opts.animate && !reduce) || sc.live) again = true;
    });
    if (again || performance.now() < busyUntil) { if (!again) redrawAll(); else kick(); }
  }
  function redrawAll() { scenes.forEach(function (s) { s.dirty = true; }); kick(); }
  /** keep redrawing for a while (something under or in the glass is animating) */
  function follow(ms) { busyUntil = Math.max(busyUntil, performance.now() + ms); redrawAll(); }
  addEventListener('scroll', redrawAll, { passive: true });
  addEventListener('resize', redrawAll);

  // the light moves with the pointer, like turning the glass under a lamp
  addEventListener('pointermove', function (e) {
    var lx = e.clientX / innerWidth - .5, ly = e.clientY / innerHeight - .5;
    var deg = 135 + lx * 80 - ly * 50; light = deg * Math.PI / 180; redrawAll();
    document.documentElement.style.setProperty('--light', deg.toFixed(1) + 'deg');   // the clips' steel frames too
  }, { passive: true });

  // a springy press on glass controls (scale up while held, like the app's glass buttons)
  function press(el) {
    var up = function () { if (el.classList.contains('held')) { el.classList.remove('held'); follow(700); } };
    el.addEventListener('pointerdown', function () { el.classList.add('held'); follow(700); });
    ['pointerup', 'pointerleave', 'pointercancel'].forEach(function (k) { el.addEventListener(k, up); });
  }

  window.LiquidGlass = { scene: scene, press: press, redrawAll: redrawAll, follow: follow, rebuildBackdrop: Backdrop.rebuild };
})();
