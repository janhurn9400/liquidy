/*
 * Liquid Glass for the page — real refraction in every browser with WebGL.
 *
 * Browsers can't refract the live page behind an element (only Chromium filters the backdrop through SVG), so we do
 * what the app does (glass/WallpaperGlass): we DRAW what lies behind the glass ourselves and refract it in a shader.
 * A scene is one canvas behind a part of the page; its background is procedural (the pastel wash, drifting slowly, or
 * the page control's dots) and every glass shape on it (a DOM element's rounded rect, or a rect we compute, like the
 * page control's lens) bends that background inwards along its rim — a circular lens profile, like the clock glass —
 * with a little frost, saturation, an optional tint, a specular rim lit from --light and a soft shadow underneath.
 * The DOM element stays on top for its text and clicks; its own background is transparent.
 */
(function () {
  var MAX = 8;
  var VS = '#version 300 es\nin vec2 a;void main(){gl_Position=vec4(a,0.,1.);}';
  var FS = [
    '#version 300 es',
    'precision highp float;out vec4 outColor;',
    'uniform vec2 res;uniform float dpr,time,lightA;uniform int mode,count,dotN;',
    'uniform vec4 shp[' + MAX + '],shp2[' + MAX + '],tint[' + MAX + '];uniform float mag[' + MAX + '];',
    'uniform float dotX[8];uniform vec2 dotYR;uniform float dotF;uniform vec3 base;',
    'uniform sampler2D txt;uniform vec4 txtR;uniform vec3 txtP;',      // glass text: rect (host px), alpha, texel size, rim px
    'float blob(vec2 p,vec2 c,float r){vec2 d=p-c;return exp(-dot(d,d)/(r*r));}',
    'vec3 bg(vec2 p){',
    '  vec3 c=base; if(mode==1){',      // page control: page colour + dots (darker the nearer the current card)
    '    for(int k=0;k<8;k++){ if(k>=dotN) break; float a=.28+.72*clamp(1.-abs(dotF-float(k)),0.,1.);',
    '      float d=length(p-vec2(dotX[k],dotYR.x))-dotYR.y; c=mix(c,vec3(.11,.11,.12),a*clamp(.5-d,0.,1.)); }',
    '    return c; }',
    '  vec2 u=p/res; float s=max(res.x,res.y), t=time*.06;',
    '  float k=mode==0?1.:.75;',      // 0: hero wash, 2: calmer wash behind the cards
    '  vec2 o1=vec2(sin(t),cos(t*.8))*.04, o2=vec2(cos(t*.7),sin(t*1.1))*.05, o3=vec2(sin(t*1.3),cos(t*.6))*.04;',
    '  c=mix(c,vec3(.74,.67,1.),.80*k*blob(u*res,(vec2(.26,.40)+o1)*res,.34*s));',
    '  c=mix(c,vec3(1.,.66,.82),.72*k*blob(u*res,(vec2(.76,.50)+o2)*res,.32*s));',
    '  c=mix(c,vec3(.64,.80,1.),.70*k*blob(u*res,(vec2(.48,.78)+o3)*res,.34*s));',
    '  c=mix(c,vec3(1.,.80,.62),.45*k*blob(u*res,(vec2(.62,.22)-o1)*res,.22*s));',
    '  c=mix(c,vec3(.80,.70,1.),.50*k*blob(u*res,(vec2(.10,.85)-o2)*res,.26*s));',
    '  return c; }',
    'uniform float grp[' + MAX + '],gk[' + MAX + '];',
    'float sdI(vec2 p,int i){vec4 s=shp[i];float r=shp2[i].x;vec2 q=abs(p-s.xy-s.zw*.5)-(s.zw*.5-r);return length(max(q,0.))+min(max(q.x,q.y),0.)-r;}',
    'float smin(float a,float b,float k){float h=clamp(.5+.5*(b-a)/k,0.,1.);return mix(b,a,h)-k*h*(1.-h);}',
    'bool lead(int i){for(int j=0;j<' + MAX + ';j++){ if(j>=i) break; if(grp[j]==grp[i]) return false; } return true;}',
    'float sdG(vec2 p,int i){float d=1e5; for(int j=0;j<' + MAX + ';j++){ if(j>=count) break; if(grp[j]!=grp[i]) continue;',
    '  float dj=sdI(p,j); d=d>9e4?dj:smin(d,dj,max(gk[i],.001)); } return d;}',
    'vec4 gtint(vec2 p,int i){vec4 t=vec4(0.);float ws=0.; for(int j=0;j<' + MAX + ';j++){ if(j>=count) break; if(grp[j]!=grp[i]) continue;',
    '  float w=exp(-max(sdI(p,j),0.)/max(gk[i],1.))*shp2[j].w; t+=vec4(tint[j].rgb*tint[j].a,tint[j].a)*w; ws+=w; }',
    '  return ws>0.&&t.a>0.?vec4(t.rgb/t.a,t.a/ws):tint[i];}',      // a fading tint (alpha → 0) leaves no colour behind
    'vec3 sat(vec3 c,float s){float l=dot(c,vec3(.2126,.7152,.0722));return mix(vec3(l),c,s);}',
    'void main(){',
    '  vec2 p=vec2(gl_FragCoord.x,res.y*dpr-gl_FragCoord.y)/dpr;',
    '  vec3 col=bg(p); vec2 L=vec2(cos(lightA),-sin(lightA));',
    // shapes with the same group id melt into one body (smooth union, like drops of liquid: the morphing menu)
    '  for(int i=0;i<' + MAX + ';i++){ if(i>=count) break; if(!lead(i)) continue;',      // shadows first
    '    float sd=sdG(p-vec2(0.,6.),i);',
    '    col*=1.-.10*shp2[i].w*exp(-max(sd,0.)/6.)*step(0.,sd); }',
    // glass text (the title): R = the letters, G = a blurred copy used as the height of the glass. Its slope is the
    // surface normal: strongest at the edges, flat inside, so the background bends inwards at the rim
    '  if(txtP.x>0.){ vec2 uv=(p-txtR.xy)/txtR.zw;',
    '    if(uv.x>0.&&uv.y>0.&&uv.x<1.&&uv.y<1.){ float m=texture(txt,uv).r;',
    '      if(m>0.){ vec2 e=vec2(txtP.y,txtP.y*txtR.z/txtR.w);',
    '        vec2 gr=vec2(texture(txt,uv+vec2(e.x,0.)).g-texture(txt,uv-vec2(e.x,0.)).g, texture(txt,uv+vec2(0.,e.y)).g-texture(txt,uv-vec2(0.,e.y)).g);',
    '        float hgt=texture(txt,uv).g, sl=clamp(length(gr)*txtP.z,0.,1.); vec2 n=-gr/max(length(gr),1e-5);',
    '        vec2 sp=p-n*(1.-sqrt(1.-sl*sl))*txtP.z*1.6;',
    '        vec3 gc=(bg(sp)*2.+bg(sp+vec2(1.5,0.))+bg(sp-vec2(1.5,0.))+bg(sp+vec2(0.,1.5))+bg(sp-vec2(0.,1.5)))/6.;',
    '        gc=sat(gc,1.4); gc=mix(gc,vec3(1.),.10); gc+=.03;',
    '        float spec=pow(max(dot(n,L),0.),2.), back=pow(max(-dot(n,L),0.),2.), edge=smoothstep(.58,.46,hgt);',
    '        gc+=edge*(.10+.42*spec+.16*back)+sl*(.10*spec); gc-=.04*edge*(1.-spec);',
    '        col=mix(col,gc,m*txtP.x); } } }',
    '  for(int i=0;i<' + MAX + ';i++){ if(i>=count) break; if(!lead(i)) continue;',
    '    vec4 s=shp[i]; vec4 g=shp2[i]; float zone=g.y, bend=g.z; vec2 c=s.xy+s.zw*.5;',
    '    float sd=sdG(p,i); if(sd>1.) continue;',
    '    vec2 e=vec2(.5,0.); vec2 n=vec2(sdG(p+e.xy,i)-sdG(p-e.xy,i),sdG(p+e.yx,i)-sdG(p-e.yx,i)); n/=max(length(n),1e-5);',
    '    vec4 tn=gtint(p,i);',
    '    float aa=clamp(.5-sd*dpr,0.,1.)*g.w; if(aa<=0.) continue;',
    '    float depth=max(-sd,0.), t=clamp(1.-depth/zone,0.,1.), m=1.-sqrt(1.-t*t);',
    '    vec2 sp=c+(p-n*m*bend-c)/mag[i];',      // mag > 1: the whole lens magnifies (the page control's lens)      // sample further in: a convex edge pulls the background inwards
    '    vec3 gc=(bg(sp)*2.+bg(sp+vec2(1.5,0.))+bg(sp-vec2(1.5,0.))+bg(sp+vec2(0.,1.5))+bg(sp-vec2(0.,1.5)))/6.;',
    '    gc=sat(gc,1.35); gc=mix(gc,tn.rgb,tn.a); gc+=.035;',
    '    float spec=pow(max(dot(n,L),0.),2.), back=pow(max(-dot(n,L),0.),2.);',
    '    float rim=smoothstep(1.6,0.,depth);',
    '    gc+=rim*(.22+.65*spec+.30*back)+exp(-depth/4.)*(.18*spec+.08*back);',
    '    gc-=.05*exp(-depth/1.2)*(1.-spec);',      // a hair of darker edge where the light doesn't hit
    '    col=mix(col,gc,aa); }',
    '  outColor=vec4(col,1.); }'
  ].join('\n');

  function compile(gl, type, src) {
    var s = gl.createShader(type); gl.shaderSource(s, src); gl.compileShader(s);
    if (!gl.getShaderParameter(s, gl.COMPILE_STATUS)) throw new Error(gl.getShaderInfoLog(s));
    return s;
  }

  var busyUntil = 0, scenes = [], light = 135 * Math.PI / 180, t0 = performance.now();

  /**
   * opts: host (element the canvas fills, behind its content), mode (0 hero wash, 1 page control, 2 calm wash),
   * base ([r,g,b] page colour), shapes: () => [{ el | rect:{x,y,w,h} (host px), r, zone, bend, tint:[r,g,b,a], alpha }],
   * dots: () => { x:[…], y, r, f } (mode 1), animate (drift the wash while visible)
   */
  function scene(opts) {
    var cv = document.createElement('canvas');
    cv.className = 'lg-canvas'; cv.setAttribute('aria-hidden', 'true');
    opts.host.insertBefore(cv, opts.host.firstChild);
    var gl = cv.getContext('webgl2', { antialias: false, premultipliedAlpha: false });   // WebGL 2: shapes are indexed in loops
    if (!gl) { cv.remove(); opts.host.classList.add('lg-fallback'); return null; }
    var pr = gl.createProgram();
    gl.attachShader(pr, compile(gl, gl.VERTEX_SHADER, VS)); gl.attachShader(pr, compile(gl, gl.FRAGMENT_SHADER, FS));
    gl.linkProgram(pr); gl.useProgram(pr);
    var b = gl.createBuffer(); gl.bindBuffer(gl.ARRAY_BUFFER, b);
    gl.bufferData(gl.ARRAY_BUFFER, new Float32Array([-1, -1, 3, -1, -1, 3]), gl.STATIC_DRAW);
    var al = gl.getAttribLocation(pr, 'a'); gl.enableVertexAttribArray(al); gl.vertexAttribPointer(al, 2, gl.FLOAT, false, 0, 0);
    var U = {}; ['grp', 'gk', 'mag', 'txt', 'txtR', 'txtP', 'res', 'dpr', 'time', 'lightA', 'mode', 'count', 'dotN', 'shp', 'shp2', 'tint', 'dotX', 'dotYR', 'dotF', 'base']
      .forEach(function (k) { U[k] = gl.getUniformLocation(pr, k); });
    var sc = { opts: opts, cv: cv, gl: gl, U: U, visible: true, dirty: true };
    if ('IntersectionObserver' in window) new IntersectionObserver(function (es) {
      sc.visible = es[0].isIntersecting; if (sc.visible) kick();
    }).observe(opts.host);
    scenes.push(sc); kick();
    return { redraw: function () { sc.dirty = true; kick(); }, canvas: cv };
  }

  function draw(sc) {
    var o = sc.opts, gl = sc.gl, host = sc.cv.getBoundingClientRect();   // the canvas may reach past its host (page control)
    var dpr = Math.min(window.devicePixelRatio || 1, 2), w = Math.round(host.width), h = Math.round(host.height);
    if (!w || !h) return;
    if (sc.cv.width !== Math.round(w * dpr) || sc.cv.height !== Math.round(h * dpr)) {
      sc.cv.width = Math.round(w * dpr); sc.cv.height = Math.round(h * dpr);
    }
    gl.viewport(0, 0, sc.cv.width, sc.cv.height);
    var sh = (o.shapes ? o.shapes() : []).slice(0, MAX), A = [], B = [], C = [], M = [], G = [], K = [];
    sh.forEach(function (s) {
      var r = s.rect;
      if (!r && s.el) { var e = s.el.getBoundingClientRect(); r = { x: e.left - host.left, y: e.top - host.top, w: e.width, h: e.height }; }
      var rad = s.r != null ? s.r : Math.min(r.w, r.h) / 2;
      rad = Math.min(rad, r.w / 2, r.h / 2);
      var zone = s.zone || Math.min(16, Math.min(r.w, r.h) * .3);
      A.push(r.x, r.y, r.w, r.h); B.push(rad, zone, s.bend != null ? s.bend : zone * 1.1, s.alpha != null ? s.alpha : 1);
      C.push.apply(C, s.tint || [1, 1, 1, .08]); M.push(s.mag || 1);
      G.push(s.group != null ? s.group : 100 + G.length); K.push(s.melt || 0);
    });
    while (A.length < MAX * 4) { A.push(0, 0, 0, 0); B.push(1, 1, 0, 0); C.push(0, 0, 0, 0); }
    while (M.length < MAX) M.push(1);
    while (G.length < MAX) { G.push(200 + G.length); K.push(0); }
    gl.uniform1fv(sc.U.grp, G); gl.uniform1fv(sc.U.gk, K);
    gl.uniform1fv(sc.U.mag, M);
    gl.uniform2f(sc.U.res, w, h); gl.uniform1f(sc.U.dpr, dpr);
    gl.uniform1f(sc.U.time, (performance.now() - t0) / 1000); gl.uniform1f(sc.U.lightA, light);
    gl.uniform1i(sc.U.mode, o.mode || 0); gl.uniform1i(sc.U.count, sh.length);
    gl.uniform4fv(sc.U.shp, A); gl.uniform4fv(sc.U.shp2, B); gl.uniform4fv(sc.U.tint, C);
    gl.uniform3fv(sc.U.base, o.base || [.96, .96, .97]);
    if (o.dots) {
      var d = o.dots(), xs = d.x.slice(0, 8); while (xs.length < 8) xs.push(-99);
      gl.uniform1i(sc.U.dotN, Math.min(8, d.x.length)); gl.uniform1fv(sc.U.dotX, xs);
      gl.uniform2f(sc.U.dotYR, d.y, d.r); gl.uniform1f(sc.U.dotF, d.f);
    } else gl.uniform1i(sc.U.dotN, 0);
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
    gl.bindTexture(gl.TEXTURE_2D, sc.tex);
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
    scenes.forEach(function (sc) {
      if (!sc.visible) return;
      if (sc.dirty || sc.opts.animate) draw(sc);
      if (sc.opts.animate && !matchMedia('(prefers-reduced-motion: reduce)').matches) again = true;
    });
    if (again || performance.now() < busyUntil) { if (!again) redrawAll(); else kick(); }
  }
  function redrawAll() { scenes.forEach(function (s) { s.dirty = true; }); kick(); }
  /** keep redrawing for a while (an element is animating with CSS, e.g. a pressed button springing back) */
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

  window.LiquidGlass = { scene: scene, press: press, redrawAll: redrawAll, follow: follow };
})();
