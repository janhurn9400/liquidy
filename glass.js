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
      '    if(near(p,i)>2.+gk[i]) continue;',      // far from the shape: skip the costly group distance
      '    float sd=sdG(p,i); if(sd>1.) continue;',
      '    vec2 e=vec2(.5,0.); vec2 n=vec2(sdG(p+e.xy,i)-sdG(p-e.xy,i),sdG(p+e.yx,i)-sdG(p-e.yx,i)); n/=max(length(n),1e-5);',
      '    vec4 tn=gtint(p,i);',
      '    float aa=clamp(.5-sd*dpr,0.,1.)*g.w; if(aa<=0.) continue;',
      '    float depth=max(-sd,0.), t=clamp(1.-depth/zone,0.,1.), m=1.-sqrt(1.-t*t);',
      '    vec2 sp=c+(p-n*m*bend-c)/mag[i]; float fr=frost[i];',      // sample further in; mag > 1 magnifies
      '    vec3 gc=(' + sample + '(sp)*2.+' + sample + '(sp+vec2(fr,0.))+' + sample + '(sp-vec2(fr,0.))+' + sample + '(sp+vec2(0.,fr))+' + sample + '(sp-vec2(0.,fr)))/6.;',
      '    if(blurOn>0.&&lay[i]==0){ vec3 gb=texture(bgBlur,clamp(sp/res,0.,1.)).rgb; gc=mix(gc,gb,blurOn*smoothstep(0.,zone*.9,depth)); }',   // frosted inside, sharp and bent at the rim
      '    gc=sat(gc,1.35); gc=mix(gc,tn.rgb,tn.a); gc+=.03;',
      '    float spec=pow(max(dot(n,L),0.),2.), back=pow(max(-dot(n,L),0.),2.);',
      '    float rim=smoothstep(1.6,0.,depth);',
      '    float rk=rimk[i]; gc+=rk*(rim*(.20+.60*spec+.28*back)+exp(-depth/4.)*(.16*spec+.07*back));',
      '    gc-=rk*.05*exp(-depth/1.2)*(1.-spec);',
      '    col=mix(col,gc,aa); cov=max(cov,aa); }'
    ].join('\n');
  }
  function shadowLoop(layer) {
    return '  for(int i=0;i<' + MAX + ';i++){ if(i>=count) break; if(lay[i]!=' + layer + '||!lead(i)) continue;' +
      ' float k=shadowK(p,i); col*=1.-k; shade=max(shade,k); }';
  }

  var FS = [
    '#version 300 es',
    'precision highp float;out vec4 outColor;',
    'uniform vec2 res;uniform float dpr,time,lightA;uniform int mode,count;uniform vec3 base;',
    'uniform vec4 shp[' + MAX + '],shp2[' + MAX + '],tint[' + MAX + '];',
    'uniform float mag[' + MAX + '],grp[' + MAX + '],gk[' + MAX + '],frost[' + MAX + '],rimk[' + MAX + '];uniform int lay[' + MAX + '];',
    'uniform sampler2D txt;uniform vec4 txtR;uniform vec3 txtP,txtS;',      // glass text: rect; alpha, -, zone px; distance scale, texel
    'uniform sampler2D bgTex;uniform sampler2D icoTex;uniform sampler2D bgBlur;uniform float icoOn,blurOn;',
    'vec2 L;',
    'float orb(vec2 p,vec2 c,float r){return smoothstep(r,r*.86,length(p-c));}',
    'vec3 bgc(vec2 p){',
    '  if(mode==3) return texture(bgTex,clamp(p/res,0.,1.)).rgb;',      // a copy of the page under the glass
    '  vec3 c=base; vec2 u=p/res; float s=max(res.x,res.y), t=time*.06;',
    '  vec2 o1=vec2(sin(t),cos(t*.8))*.04, o2=vec2(cos(t*.7),sin(t*1.1))*.05, o3=vec2(sin(t*1.3),cos(t*.6))*.04;',
    '  if(mode==2){',      // behind the cards: a calm, wide pastel wash drifting slowly
    '    vec2 q=p/max(res.x,res.y); float a=res.y/max(res.x,res.y);',
    '    c=mix(c,vec3(.86,.82,1.),.55*exp(-dot(q-vec2(.20,.30*a)-o1,q-vec2(.20,.30*a)-o1)/.10));',
    '    c=mix(c,vec3(1.,.86,.92),.50*exp(-dot(q-vec2(.82,.25*a)-o2,q-vec2(.82,.25*a)-o2)/.09));',
    '    c=mix(c,vec3(.84,.91,1.),.55*exp(-dot(q-vec2(.55,.75*a)-o3,q-vec2(.55,.75*a)-o3)/.12));',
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
    // a cheap lower bound: the nearest plain rect of the group
    'float near(vec2 p,int i){float d=1e5; for(int j=0;j<' + MAX + ';j++){ if(j>=count) break; if(grp[j]==grp[i]) d=min(d,sdI(p,j)); } return d;}',
    'float sdG(vec2 p,int i){float d=1e5; for(int j=0;j<' + MAX + ';j++){ if(j>=count) break; if(grp[j]!=grp[i]) continue;',
    '  float dj=sdI(p,j); d=d>9e4?dj:smin(d,dj,max(gk[i],.001)); } return d;}',
    // a soft drop shadow: a wide blur of the shape a little lower, faded out under the glass itself
    'float shadowK(vec2 p,int i){ if(near(p,i)>22.+gk[i]) return 0.; float sd=sdG(p-vec2(0.,3.),i); return .075*shp2[i].w*(1.-smoothstep(-10.,16.,sd))*smoothstep(-1.,1.5,sdG(p,i)); }',
    'vec4 gtint(vec2 p,int i){vec4 t=vec4(0.);float ws=0.; for(int j=0;j<' + MAX + ';j++){ if(j>=count) break; if(grp[j]!=grp[i]) continue;',
    '  float w=exp(-max(sdI(p,j),0.)/max(gk[i],1.))*shp2[j].w; t+=vec4(tint[j].rgb*tint[j].a,tint[j].a)*w; ws+=w; }',
    '  return ws>0.&&t.a>0.?vec4(t.rgb/t.a,t.a/ws):tint[i];}',
    // layer 0: background + glass text + layer-0 glass
    'vec3 base0(vec2 p){ vec3 col=bgc(p); float cov=0., shade=0.;',
    shadowLoop(0),
    '  if(txtP.x>0.){ vec2 uv=(p-txtR.xy)/txtR.zw;',
    '    if(uv.x>0.&&uv.y>0.&&uv.x<1.&&uv.y<1.){ float sd=texture(txt,uv).r*txtS.x, m=clamp(.5+sd*dpr,0.,1.);',   // css px inside
    '      if(m>0.){ vec2 e=txtS.yz;',
    '        vec2 gr=vec2(texture(txt,uv+vec2(e.x,0.)).r-texture(txt,uv-vec2(e.x,0.)).r, texture(txt,uv+vec2(0.,e.y)).r-texture(txt,uv-vec2(0.,e.y)).r);',
    '        vec2 n=-gr/max(length(gr),1e-5); float zone=txtP.z, depth=max(sd,0.), t=clamp(1.-depth/zone,0.,1.), mm=1.-sqrt(1.-t*t);',
    '        vec2 sp=p-n*mm*zone*1.4;',
    '        vec3 gc=(bgc(sp)*2.+bgc(sp+vec2(1.5,0.))+bgc(sp-vec2(1.5,0.))+bgc(sp+vec2(0.,1.5))+bgc(sp-vec2(0.,1.5)))/6.;',
    '        gc=sat(gc,1.4); gc=mix(gc,vec3(1.),.12); gc+=.03;',
    '        float spec=pow(max(dot(n,L),0.),2.), back=pow(max(-dot(n,L),0.),2.), rim=smoothstep(1.6,0.,depth);',
    '        gc+=rim*(.18+.55*spec+.22*back)+exp(-depth/4.)*(.14*spec+.06*back); gc-=.04*exp(-depth/1.2)*(1.-spec);',
    '        col=mix(col,gc,m*txtP.x); } } }',
    glassLoop(0, 'bgc'),
    '  return col; }',
    // the icon layer sits on layer-0 glass (the tab bar's symbols), under layer 1
    'vec3 base1(vec2 p){ vec3 col=base0(p); if(icoOn>0.){ vec4 ic=texture(icoTex,clamp(p/res,0.,1.)); col=mix(col,ic.rgb,ic.a); } return col; }',
    'float cover0(vec2 p){ float c=0.; for(int i=0;i<' + MAX + ';i++){ if(i>=count) break; if(lay[i]!=0||!lead(i)) continue;',
    '  if(near(p,i)>2.+gk[i]) continue; c=max(c,clamp(.5-sdG(p,i)*dpr,0.,1.)*shp2[i].w); } return c; }',
    'float shade0(vec2 p){ float k=0.; for(int i=0;i<' + MAX + ';i++){ if(i>=count) break; if(!lead(i)) continue;',
    '  k=max(k,shadowK(p,i)); } return k; }',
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
        if (tag === 'CANVAS') { if (!/[?&]copy=0/.test(location.search)) list.push({ k: 'canvas', el: el }); return; }   // ?copy=0: no canvases in the copy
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
          var col = st.color; if (/rgba\(.*,\s*0\)$/.test(col)) col = el.classList.contains('logo') ? 'rgba(255,255,255,.85)' : '#8f72f2';   // gradient text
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
    ['res', 'dpr', 'time', 'lightA', 'mode', 'count', 'base', 'shp', 'shp2', 'tint', 'mag', 'grp', 'gk', 'frost', 'rimk', 'lay',
     'txt', 'txtR', 'txtP', 'txtS', 'bgTex', 'icoTex', 'icoOn', 'bgBlur', 'blurOn'].forEach(function (k) { U[k] = gl.getUniformLocation(pr, k); });
    gl.uniform1i(U.txt, 0); gl.uniform1i(U.bgTex, 1); gl.uniform1i(U.icoTex, 2); gl.uniform1i(U.bgBlur, 3);
    var empty = function () { var t = gl.createTexture(); gl.bindTexture(gl.TEXTURE_2D, t);
      gl.texImage2D(gl.TEXTURE_2D, 0, gl.RGBA, 1, 1, 0, gl.RGBA, gl.UNSIGNED_BYTE, new Uint8Array(4)); return t; };
    var sc = { opts: opts, cv: cv, gl: gl, U: U, visible: true, dirty: true, live: false, bgTex: empty(), icoTex: empty(), blurTex: empty() };
    if (opts.mode === 3) { sc.bc = document.createElement('canvas'); sc.ic = document.createElement('canvas'); sc.b1 = document.createElement('canvas'); sc.b2 = document.createElement('canvas'); }
    if ('IntersectionObserver' in window) new IntersectionObserver(function (es) {
      sc.visible = es[0].isIntersecting; if (sc.visible) { sc.dirty = true; kick(); }
    }).observe(opts.host);
    scenes.push(sc); kick();
    return { redraw: function () { sc.dirty = true; kick(); }, keep: function () { sc.keep = true; }, canvas: cv };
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
    var dpr = Math.min(window.devicePixelRatio || 1, o.mode === 3 ? 2 : 1.5), w = sc.cv.clientWidth, h = sc.cv.clientHeight;
    if (!w || !h) return;
    if (sc.cv.width !== Math.round(w * dpr) || sc.cv.height !== Math.round(h * dpr)) {
      sc.cv.width = Math.round(w * dpr); sc.cv.height = Math.round(h * dpr);
    }
    gl.viewport(0, 0, sc.cv.width, sc.cv.height);
    var sh = (o.shapes ? o.shapes() : []).slice(0, MAX);   // first: the shapes may advance animations the icons follow
    if (o.mode === 3) {   // the page under the canvas, and the icon layer
      var k = dpr, bc = sc.bc;
      if (bc.width !== Math.round(w * k) || bc.height !== Math.round(h * k)) { bc.width = Math.round(w * k); bc.height = Math.round(h * k); }
      var g = bc.getContext('2d'); g.setTransform(k, 0, 0, k, 0, 0);
      sc.live = Backdrop.draw(g, { x: host.left, y: host.top, w: w, h: h });
      upload(gl, 1, sc.bgTex, bc);
      if (o.blur) {   // a frosted copy: shrunk in two steps, the texture's filtering spreads it out again
        var s1 = Math.max(2, o.blur / 3), w1 = Math.max(1, Math.round(w / s1)), h1 = Math.max(1, Math.round(h / s1));
        var w2 = Math.max(1, Math.round(w / o.blur)), h2 = Math.max(1, Math.round(h / o.blur));
        if (sc.b1.width !== w1 || sc.b1.height !== h1) { sc.b1.width = w1; sc.b1.height = h1; }
        if (sc.b2.width !== w2 || sc.b2.height !== h2) { sc.b2.width = w2; sc.b2.height = h2; }
        var g1 = sc.b1.getContext('2d'), g2 = sc.b2.getContext('2d');
        g1.imageSmoothingQuality = g2.imageSmoothingQuality = 'high';
        g1.drawImage(bc, 0, 0, w1, h1); g2.drawImage(sc.b1, 0, 0, w2, h2);
        upload(gl, 3, sc.blurTex, sc.b2);
      }
      if (o.icons) {
        var ic = sc.ic; if (ic.width !== sc.cv.width || ic.height !== sc.cv.height) { ic.width = sc.cv.width; ic.height = sc.cv.height; }
        var ig = ic.getContext('2d'); ig.setTransform(dpr, 0, 0, dpr, 0, 0); ig.clearRect(0, 0, w, h);
        o.icons(ig, w, h, host); upload(gl, 2, sc.icoTex, ic);
      }
    }
    var A = [], B = [], C = [], M = [], G = [], K = [], F = [], Y = [], RK = [];
    sh.forEach(function (s) {
      var r = s.rect;
      if (!r && s.el) { var e = s.el.getBoundingClientRect(); r = { x: e.left - host.left, y: e.top - host.top, w: e.width, h: e.height }; }
      var rad = s.r != null ? s.r : Math.min(r.w, r.h) / 2;
      rad = Math.min(rad, r.w / 2, r.h / 2);
      var zone = s.zone || Math.min(16, Math.min(r.w, r.h) * .3);
      A.push(r.x, r.y, r.w, r.h); B.push(rad, zone, s.bend != null ? s.bend : zone * 1.1, s.alpha != null ? s.alpha : 1);
      C.push.apply(C, s.tint || [1, 1, 1, .08]); M.push(s.mag || 1);
      G.push(s.group != null ? s.group : 100 + G.length); K.push(s.melt || 0); F.push(s.frost != null ? s.frost : 1.5); Y.push(s.layer || 0); RK.push(s.rim != null ? s.rim : 1);
    });
    while (A.length < MAX * 4) { A.push(0, 0, 0, 0); B.push(1, 1, 0, 0); C.push(0, 0, 0, 0); }
    while (RK.length < MAX) RK.push(1);
    while (M.length < MAX) { M.push(1); G.push(200 + M.length); K.push(0); F.push(1.5); Y.push(9); }
    gl.useProgram(gl.getParameter(gl.CURRENT_PROGRAM));
    gl.uniform2f(sc.U.res, w, h); gl.uniform1f(sc.U.dpr, dpr);
    gl.uniform1f(sc.U.time, (performance.now() - t0) / 1000); gl.uniform1f(sc.U.lightA, light);
    gl.uniform1i(sc.U.mode, o.mode || 0); gl.uniform1i(sc.U.count, sh.length);
    gl.uniform4fv(sc.U.shp, A); gl.uniform4fv(sc.U.shp2, B); gl.uniform4fv(sc.U.tint, C);
    gl.uniform1fv(sc.U.mag, M); gl.uniform1fv(sc.U.grp, G); gl.uniform1fv(sc.U.gk, K); gl.uniform1fv(sc.U.frost, F); gl.uniform1fv(sc.U.rimk, RK);
    gl.uniform1iv(sc.U.lay, Y);
    gl.uniform3fv(sc.U.base, o.base || [.96, .96, .97]);
    gl.uniform1f(sc.U.icoOn, o.icons ? 1 : 0); gl.uniform1f(sc.U.blurOn, o.blur ? (o.frosted != null ? o.frosted : 1) : 0);
    var tx = o.text && o.text(), on = 0;
    if (tx && tx.el) {
      var e = tx.el.getBoundingClientRect();
      if (e.width > 0 && textTexture(sc, tx, e.width, e.height, dpr)) {
        gl.uniform4f(sc.U.txtR, e.left - host.left, e.top - host.top, e.width, e.height);
        var ks = e.width / sc.txtCss;   // the title's scroll scale
        gl.uniform3f(sc.U.txtP, tx.alpha != null ? tx.alpha : 1, 0, sc.txtRim * ks);
        gl.uniform3f(sc.U.txtS, ks, 1 / sc.txtW, 1 / sc.txtH);
        on = 1;
      }
    }
    if (!on) gl.uniform3f(sc.U.txtP, 0, 0, 0);
    gl.activeTexture(gl.TEXTURE0); gl.bindTexture(gl.TEXTURE_2D, sc.tex || sc.bgTex);
    gl.activeTexture(gl.TEXTURE1); gl.bindTexture(gl.TEXTURE_2D, sc.bgTex);
    gl.activeTexture(gl.TEXTURE2); gl.bindTexture(gl.TEXTURE_2D, sc.icoTex);
    gl.activeTexture(gl.TEXTURE3); gl.bindTexture(gl.TEXTURE_2D, sc.blurTex);
    gl.clearColor(0, 0, 0, 0); gl.clear(gl.COLOR_BUFFER_BIT);
    gl.drawArrays(gl.TRIANGLES, 0, 3);
    sc.dirty = !!sc.keep; sc.keep = false; if (sc.dirty) kick();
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
    var d = g.getImageData(0, 0, cw, ch).data, n = cw * ch, a = new Float32Array(n);
    for (var i = 0; i < n; i++) a[i] = d[i * 4 + 3] / 255;
    // distance inside the letters, then an opening (erode by R, grow back by R) rounds their corners like the app's
    // Rounded clock face; the result is the signed distance to the rounded outline
    var INF = 1e20, f = new Float64Array(n);
    for (var i = 0; i < n; i++) f[i] = a[i] < .5 ? 0 : INF;
    edt(f, cw, ch);
    var din = new Float32Array(n);
    for (var i = 0; i < n; i++) din[i] = a[i] < .5 ? a[i] - .5 : (f[i] <= 1 ? a[i] - .5 : Math.sqrt(f[i]) - .5);
    var R = Math.max(1, (tx.round || 0) * size);
    for (var i = 0; i < n; i++) f[i] = din[i] > R ? 0 : INF;
    edt(f, cw, ch);
    var sd = new Float32Array(n);
    for (var i = 0; i < n; i++) sd[i] = (din[i] > R ? din[i] : R - Math.sqrt(f[i])) / k;   // css px
    var gl = sc.gl; if (!sc.tex) sc.tex = gl.createTexture();
    gl.activeTexture(gl.TEXTURE0); gl.bindTexture(gl.TEXTURE_2D, sc.tex);
    gl.pixelStorei(gl.UNPACK_ALIGNMENT, 1);
    gl.texImage2D(gl.TEXTURE_2D, 0, gl.R16F, cw, ch, 0, gl.RED, gl.FLOAT, sd);
    gl.texParameteri(gl.TEXTURE_2D, gl.TEXTURE_MIN_FILTER, gl.LINEAR); gl.texParameteri(gl.TEXTURE_2D, gl.TEXTURE_MAG_FILTER, gl.LINEAR);
    gl.texParameteri(gl.TEXTURE_2D, gl.TEXTURE_WRAP_S, gl.CLAMP_TO_EDGE); gl.texParameteri(gl.TEXTURE_2D, gl.TEXTURE_WRAP_T, gl.CLAMP_TO_EDGE);
    gl.uniform1i(sc.U.txt, 0);
    sc.txtCss = css; sc.txtW = cw; sc.txtH = ch; sc.txtRim = tx.rim * size / k / 100;
    if (tx.onReady) tx.onReady();
    return true;
  }

  /** squared euclidean distance transform (Felzenszwalb & Huttenlocher), in place: 0 = feature, 1e20 = elsewhere */
  function edt(f, w, h) {
    var L = Math.max(w, h), d = new Float64Array(L), v = new Int32Array(L), z = new Float64Array(L + 1), line = new Float64Array(L);
    function one(n) {
      var k = 0; v[0] = 0; z[0] = -1e20; z[1] = 1e20;
      for (var q = 1; q < n; q++) {
        var s = ((line[q] + q * q) - (line[v[k]] + v[k] * v[k])) / (2 * q - 2 * v[k]);
        while (s <= z[k]) { k--; s = ((line[q] + q * q) - (line[v[k]] + v[k] * v[k])) / (2 * q - 2 * v[k]); }
        k++; v[k] = q; z[k] = s; z[k + 1] = 1e20;
      }
      for (var q = 0, k2 = 0; q < n; q++) { while (z[k2 + 1] < q) k2++; d[q] = (q - v[k2]) * (q - v[k2]) + line[v[k2]]; }
    }
    for (var x = 0; x < w; x++) { for (var y = 0; y < h; y++) line[y] = f[y * w + x]; one(h); for (var y = 0; y < h; y++) f[y * w + x] = d[y]; }
    for (var y = 0; y < h; y++) { for (var x = 0; x < w; x++) line[x] = f[y * w + x]; one(w); for (var x = 0; x < w; x++) f[y * w + x] = d[x]; }
  }

  var pending = false;
  function kick() { if (!pending) { pending = true; requestAnimationFrame(loop); } }
  var frameNo = 0;
  function loop() {
    pending = false; var again = false; frameNo++;
    var reduce = matchMedia('(prefers-reduced-motion: reduce)').matches;
    // procedural scenes first: the page copies read their canvases. A drifting wash only needs every second frame, a
    // copy that is only "live" (a video / canvas under it, nothing moved) every fourth — copying WebGL canvases is costly
    scenes.slice().sort(function (a, b) { return (a.opts.mode === 3) - (b.opts.mode === 3); }).forEach(function (sc) {
      if (!sc.visible) return;
      if (sc.dirty || (sc.opts.animate && !reduce && frameNo % 2 === 0) || (sc.live && frameNo % 4 === 0)) draw(sc);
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

  /**
   * A glass bar like the original's tab bars: the bar, its items (drawn into the glass, so the bubble really bends
   * them) and a glass bubble that springs to the current item. While it travels it lifts — bigger, clear, magnifying
   * what's under it — and stretches with its speed; at rest it's a faint, sharp pill. It can be grabbed and dragged
   * along the bar; let go, it snaps to the nearest item (cfg.pick).
   * cfg: host, items (elements), margin, target(hover) → float index or null (no bubble), pick(k),
   *   draw(g, k, cx, cy, a, rect) (a = how much the bubble sits on item k), bubble(it) → {w, h},
   *   barShape: shape fields for the bar (or false), extra(geo) → more layer-0 shapes, rest (bubble tint at rest)
   */
  function bar(cfg) {
    var M = cfg.margin || 26, host = cfg.host;
    var b = { x: 0, v: 0, lift: 0, lv: 0, a: 0, av: 0, t: performance.now(), init: false };
    var press = null, drag = null, hold = null, holdUntil = 0, hover = null, swallow = false, sc = null;
    function geo() {
      var h = host.getBoundingClientRect(), o = { left: h.left - M, top: h.top - M };
      var it = cfg.items.map(function (el) { var r = el.getBoundingClientRect();
        return { x: r.left - o.left, y: r.top - o.top, w: r.width, h: r.height, cx: r.left - o.left + r.width / 2, cy: r.top - o.top + r.height / 2 }; });
      return { o: o, it: it, bar: { x: M, y: M, w: h.width, h: h.height } };
    }
    function at(it, f) {
      var n = it.length; if (n < 2) return it[0];
      var i = Math.max(0, Math.min(n - 2, Math.floor(f))), t = f - i, A = it[i], B = it[i + 1];
      return { cx: A.cx + (B.cx - A.cx) * t, cy: A.cy + (B.cy - A.cy) * t, w: A.w + (B.w - A.w) * Math.max(0, Math.min(1, t)), h: A.h + (B.h - A.h) * Math.max(0, Math.min(1, t)) };
    }
    function index(it, x) {   // canvas x → float index (a little rubber band past the ends)
      var n = it.length;
      if (x <= it[0].cx) return -Math.min(.25, (it[0].cx - x) / it[0].w * .25);
      for (var k = 0; k < n - 1; k++) if (x <= it[k + 1].cx) return k + (x - it[k].cx) / (it[k + 1].cx - it[k].cx);
      return n - 1 + Math.min(.25, (x - it[n - 1].cx) / it[n - 1].w * .25);
    }
    function nearest(it, x) { var f = index(it, x); return Math.max(0, Math.min(it.length - 1, Math.round(f))); }
    function shapes() {
      var now = performance.now(), dt = Math.min(.5, (now - b.t) / 1000); b.t = now;
      var target = cfg.target(hover);
      if (hold != null && !drag && ((target != null && Math.abs(target - hold) < .02) || now > holdUntil)) hold = null;
      var tg = drag ? drag.f : hold != null ? hold : target;
      if (!b.init && tg != null) { b.x = tg; b.init = true; }
      var tx = tg != null ? tg : b.x, show = tg != null ? 1 : 0, k1 = drag ? 900 : 260, c1 = drag ? 55 : 25;
      for (var t = 0; t < dt; t += 1 / 240) { var hh = Math.min(1 / 240, dt - t);
        b.v += (-k1 * (b.x - tx) - c1 * b.v) * hh; b.x += b.v * hh;
        var lt = drag ? 1 : Math.min(1, Math.abs(b.v) / 2.2 + 2 * Math.abs(tx - Math.round(tx)));
        b.lv += (-220 * (b.lift - lt) - 20 * b.lv) * hh; b.lift += b.lv * hh;
        b.av += (-300 * (b.a - show) - 32 * b.av) * hh; b.a += b.av * hh; }
      if (Math.abs(b.x - tx) > .002 || Math.abs(b.v) > .01 || Math.abs(b.lift - (drag ? 1 : 0)) > .004 || Math.abs(b.lv) > .01 ||
          Math.abs(b.a - show) > .004 || Math.abs(b.av) > .01) sc.keep();
      var G = geo(), out = [];
      if (cfg.barShape !== false) out.push(Object.assign({ rect: G.bar, tint: [1, 1, 1, .58], zone: 16, bend: 20, frost: 3 }, cfg.barShape || {}));
      if (cfg.extra) out = out.concat(cfg.extra(G));
      var A = Math.max(0, Math.min(1, b.a));
      if (A > .003) {
        var s = at(G.it, b.x), sz = cfg.bubble ? cfg.bubble(s) : { w: s.w, h: s.h };
        var L = Math.max(0, Math.min(1.2, b.lift)), Lc = Math.min(1, L), sp = Math.min(1, Math.abs(b.v) / 4), grow = .7 + .3 * A;
        var bw = (sz.w + 14 * L + 26 * sp) * grow, bh = (sz.h + 16 * L - 6 * sp) * grow, rest = cfg.rest || [0, 0, .02, .075];
        out.push({ rect: { x: s.cx - bw / 2, y: s.cy - bh / 2, w: bw, h: bh }, layer: 1, alpha: A, frost: .9 * Lc,
          tint: [rest[0], rest[1], rest[2], rest[3] * (1 - Lc)], zone: 4 + 16 * Lc, bend: 2 + 20 * Lc, mag: 1 + .22 * Lc, rim: .12 + .88 * Lc });
      }
      return out;
    }
    function icons(g, w, h) {
      var G = geo();
      for (var k = 0; k < G.it.length; k++) {
        var a = Math.max(0, 1 - Math.abs(b.x - k)) * Math.max(0, Math.min(1, b.a)), r = G.it[k]; if (!r.w) continue;
        g.save(); cfg.draw(g, k, r.cx, r.cy, a, r); g.restore();
      }
    }
    sc = scene({ host: host, mode: 3, margin: M, shapes: shapes, icons: icons, blur: cfg.blur, frosted: cfg.frosted });
    if (!sc) return null;
    host.classList.add('lg-on'); host.style.touchAction = 'pan-y';
    host.addEventListener('pointerdown', function (e) {
      if (e.button) return; press = { x: e.clientX, id: e.pointerId };
      var G = geo(); drag = { f: index(G.it, e.clientX - G.o.left) };   // pressed: it lifts and heads for the finger
      try { host.setPointerCapture(e.pointerId); } catch (er) {} sc.redraw();
    });
    host.addEventListener('pointermove', function (e) {
      var G = geo(), x = e.clientX - G.o.left;
      if (drag) drag.f = index(G.it, x);
      else if (e.pointerType === 'mouse' && cfg.hover) { var hk = null;
        for (var k = 0; k < G.it.length; k++) { var r = G.it[k]; if (x >= r.x - 8 && x <= r.x + r.w + 8) hk = k; }
        if (hk === hover) return; hover = hk; }
      else return;
      sc.redraw();
    });
    function up(e) {
      if (drag) {
        var G = geo(), k = nearest(G.it, e.clientX - G.o.left);
        drag = null; hold = k; holdUntil = performance.now() + 1500; cfg.pick(k);
        swallow = true; setTimeout(function () { swallow = false; }, 0); sc.redraw();
      }
      press = null;
    }
    host.addEventListener('pointerup', up); host.addEventListener('pointercancel', function () { press = null; if (drag) { drag = null; sc.redraw(); } });
    host.addEventListener('pointerleave', function (e) { if (!drag && hover != null) { hover = null; sc.redraw(); } });
    host.addEventListener('click', function (e) { if (swallow) { e.preventDefault(); e.stopPropagation(); swallow = false; } }, true);
    return { redraw: sc.redraw, hold: function (k) { hold = k; holdUntil = performance.now() + 1500; sc.redraw(); } };
  }

  window.LiquidGlass = { scene: scene, bar: bar, press: press, redrawAll: redrawAll, follow: follow, rebuildBackdrop: Backdrop.rebuild };
})();
