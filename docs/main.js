/* Lume — site de apresentação
   Celular 3D procedural (Three.js) + capítulos com ScrollTrigger (GSAP).
   - Palco sticky atrás dos capítulos (.js-ready)
   - O celular gira e escala em cada capítulo; a tela muda por data-screen
   - Fallback CSS sem WebGL, respeita prefers-reduced-motion
   - Render pausa fora da viewport e com a aba oculta */
(function () {
  "use strict";

  var reduced = window.matchMedia("(prefers-reduced-motion: reduce)").matches;
  var motionQuery = window.matchMedia("(prefers-reduced-motion: reduce)");

  var canvas = document.getElementById("phone3d");
  var fallback = document.getElementById("phoneFallback");
  var stage = document.getElementById("stage");

  /* Pose compartilhada entre o scroll (GSAP) e o render (Three.js) */
  var pose = { x: 2.6, y: 0.0, s: 0.95, ry: -0.55, rx: 0.08 };
  var setScreen = function () {};   /* trocado quando o 3D sobe */
  var onPoseChange = function () {}; /* render sob demanda (reduced motion) */

  function isMobile() { return window.innerWidth <= 820; }

  var POSES = {
    desktop: {
      hero:       { x: 2.6,  y:  0.0, s: 0.95, ry: -0.55, rx: 0.08 },
      biblioteca: { x: 2.0,  y:  0.0, s: 0.98, ry: -0.62, rx: 0.06 },
      fundo:      { x: -2.0, y:  0.1, s: 1.02, ry:  0.55, rx: -0.04 },
      vidro:      { x: 2.0,  y: -0.05, s: 1.0, ry: -0.42, rx: 0.10 },
      live:       { x: -2.0, y:  0.0, s: 1.0, ry:  0.50, rx: 0.04 },
      capas:      { x: 2.0,  y:  0.0, s: 1.0, ry: -0.60, rx: -0.03 },
      finale:     { x: 0.0,  y: -1.05, s: 0.86, ry: 0.35, rx: 0.08 }
    },
    mobile: {
      hero:       { x: 0, y: -2.34, s: 0.58, ry: -0.45, rx: 0.08 },
      biblioteca: { x: 0, y: -1.55, s: 0.62, ry: -0.50, rx: 0.05 },
      fundo:      { x: 0, y: -1.55, s: 0.62, ry:  0.48, rx: -0.04 },
      vidro:      { x: 0, y: -1.55, s: 0.62, ry: -0.38, rx: 0.08 },
      live:       { x: 0, y: -1.55, s: 0.62, ry:  0.44, rx: 0.04 },
      capas:      { x: 0, y: -1.55, s: 0.62, ry: -0.48, rx: -0.03 },
      finale:     { x: 0, y: -1.75, s: 0.60, ry: 0.30, rx: 0.06 }
    }
  };

  function poseFor(view) {
    var table = isMobile() ? POSES.mobile : POSES.desktop;
    var p = table[view] || POSES.desktop.hero;
    return { x: p.x, y: p.y, s: p.s, ry: p.ry, rx: p.rx };
  }

  /* ---------- ScrollTrigger: capítulos sobrepostos ao palco sticky ---------- */
  var hasScroll = !!(window.gsap && window.ScrollTrigger);

  if (hasScroll && !reduced) {
    gsap.registerPlugin(ScrollTrigger);
    document.documentElement.classList.add("js-ready");

    var mm = gsap.matchMedia();
    [["(min-width: 821px)", "desktop"], ["(max-width: 820px)", "mobile"]].forEach(function (pair) {
      mm.add(pair[0], function () {
        var table = POSES[pair[1]];
        var chapters = gsap.utils.toArray(".chapters .chapter");
        var first = table.hero;
        Object.assign(pose, first);
        onPoseChange();

        chapters.forEach(function (ch, i) {
          var view = ch.dataset.view;
          var to = table[view] || table.hero;
          var prevView = i > 0 ? chapters[i - 1].dataset.view : view;
          var from = i > 0 ? (table[prevView] || table.hero) : to;

          gsap.fromTo(pose, from, {
            x: to.x, y: to.y, s: to.s, ry: to.ry, rx: to.rx,
            ease: "none", immediateRender: false,
            scrollTrigger: {
              trigger: ch, start: "top 60%", end: "bottom 60%", scrub: 0.5
            }
          });

          ScrollTrigger.create({
            trigger: ch, start: "top 60%", end: "bottom 60%",
            onToggle: function (self) { if (self.isActive) setScreen(ch.dataset.screen); },
            onRefresh: function (self) { if (self.isActive) setScreen(ch.dataset.screen); }
          });
        });

        /* Entrada do hero: curta, uma vez, sem prender a rolagem */
        gsap.from(".hero-copy > *", {
          y: 24, opacity: 0, duration: 0.8, ease: "power3.out",
          stagger: 0.07, clearProps: "transform,opacity"
        });

        return function () { /* matchMedia desfaz tweens e triggers */ };
      });
    });

    setScreen("player");

    window.addEventListener("load", function () { ScrollTrigger.refresh(); });
    if (document.fonts && document.fonts.ready) {
      document.fonts.ready.then(function () { ScrollTrigger.refresh(); });
    }
  } else {
    /* Sem GSAP ou com movimento reduzido: pose estática no hero */
    Object.assign(pose, poseFor("hero"));
    if (hasScroll) {
      /* Sem animação: só troca a tela conforme o capítulo ativo */
      setScreen("player");
      if ("IntersectionObserver" in window) {
        var io = new IntersectionObserver(function (entries) {
          entries.forEach(function (e) {
            if (e.isIntersecting) setScreen(e.target.dataset.screen);
          });
        }, { rootMargin: "-40% 0px -40% 0px" });
        document.querySelectorAll(".chapters .chapter").forEach(function (ch) { io.observe(ch); });
      }
    }
  }

  /* Movimento reduzido muda no meio da sessão: recarrega o estado limpo */
  if (motionQuery.addEventListener) {
    motionQuery.addEventListener("change", function () { window.location.reload(); });
  }

  /* ---------- Fallback sem WebGL ---------- */
  function showFallback(reason) {
    if (window.console && console.warn) console.warn("[lume] 3D indisponível:", reason);
    if (stage) stage.dataset.fallbackReason = String(reason || "desconhecido");
    if (canvas) canvas.hidden = true;
    if (fallback) fallback.hidden = false;
  }

  if (!window.THREE || !canvas || !stage) {
    showFallback(window.THREE ? "sem canvas/palco" : "Three.js não carregou");
    return;
  }

  /* Criação permissiva: tenta antialias + GPU primeiro, depois
     antialias:false + low-power. Fallback CSS só se todas falharem. */
  var RENDERER_ATTEMPTS = [
    { antialias: true,  alpha: true, powerPreference: "high-performance", failIfMajorPerformanceCaveat: false },
    { antialias: false, alpha: true, powerPreference: "low-power",      failIfMajorPerformanceCaveat: false },
    { antialias: false, alpha: true, powerPreference: "default",        failIfMajorPerformanceCaveat: false }
  ];
  var renderer = null;
  var lastError = null;
  for (var ai = 0; ai < RENDERER_ATTEMPTS.length; ai++) {
    try {
      var cfg = RENDERER_ATTEMPTS[ai];
      var candidate = new THREE.WebGLRenderer({
        canvas: canvas,
        antialias: cfg.antialias,
        alpha: cfg.alpha,
        powerPreference: cfg.powerPreference,
        failIfMajorPerformanceCaveat: cfg.failIfMajorPerformanceCaveat
      });
      if (!candidate.getContext()) throw new Error("contexto WebGL nulo");
      renderer = candidate;
      break;
    } catch (e) {
      lastError = e;
    }
  }
  if (!renderer) {
    showFallback(lastError && lastError.message || "WebGL indisponível");
    return;
  }
  if (fallback) fallback.hidden = true;
  if (canvas) canvas.hidden = false;
  renderer.setPixelRatio(Math.min(window.devicePixelRatio || 1, 2));
  renderer.outputColorSpace = THREE.SRGBColorSpace;

  /* Contexto perdido: pausa o render e espera a restauração.
     Só cai no fallback CSS se o contexto não voltar a tempo. */
  var contextLost = false;
  var restoreTimer = 0;
  canvas.addEventListener("webglcontextlost", function (e) {
    e.preventDefault();
    contextLost = true;
    clearTimeout(restoreTimer);
    restoreTimer = setTimeout(function () {
      if (contextLost) showFallback("contexto WebGL não foi restaurado");
    }, 12000);
  });
  canvas.addEventListener("webglcontextrestored", function () {
    clearTimeout(restoreTimer);
    contextLost = false;
    if (fallback) fallback.hidden = true;
    canvas.hidden = false;
    if (typeof screenTex !== "undefined" && screenTex) screenTex.needsUpdate = true;
    if (typeof resize === "function") resize();
    else if (reduced || !hasScroll) { /* renderStatic será chamado abaixo */ }
  });

  var scene = new THREE.Scene();
  var camera = new THREE.PerspectiveCamera(34, 1, 0.1, 100);
  camera.position.set(0, 0, 11.5);

  /* Luzes: ambiente + chave quente + recorte âmbar + preenchimento frio */
  scene.add(new THREE.AmbientLight(0xffffff, 0.55));
  var key = new THREE.DirectionalLight(0xffe3c2, 1.6);
  key.position.set(4, 6, 7); scene.add(key);
  var rim = new THREE.PointLight(0xf2a65a, 26, 30);
  rim.position.set(-5, -2, 4); scene.add(rim);
  var fill = new THREE.DirectionalLight(0xbfd4ff, 0.35);
  fill.position.set(-6, 3, 5); scene.add(fill);

  /* Hierarquia: root (posição/escala/flutuação) > tilt (rotação) > peças */
  var root = new THREE.Group();
  var tilt = new THREE.Group();
  root.add(tilt);
  scene.add(root);

  var W = 2.9, H = 6.0, D = 0.34, R = 0.42;

  function roundedRectShape(w, h, r) {
    var s = new THREE.Shape(), x = -w / 2, y = -h / 2;
    s.moveTo(x + r, y);
    s.lineTo(x + w - r, y); s.quadraticCurveTo(x + w, y, x + w, y + r);
    s.lineTo(x + w, y + h - r); s.quadraticCurveTo(x + w, y + h, x + w - r, y + h);
    s.lineTo(x + r, y + h); s.quadraticCurveTo(x, y + h, x, y + h - r);
    s.lineTo(x, y + r); s.quadraticCurveTo(x, y, x + r, y);
    return s;
  }

  /* Corpo: extrusão com bevel, tudo procedural */
  var bodyGeo = new THREE.ExtrudeGeometry(roundedRectShape(W, H, R), {
    depth: D - 0.1, bevelEnabled: true, bevelThickness: 0.05,
    bevelSize: 0.045, bevelSegments: 4, curveSegments: 24
  });
  bodyGeo.translate(0, 0, -(D - 0.1) / 2);
  var body = new THREE.Mesh(bodyGeo, new THREE.MeshStandardMaterial({
    color: 0x17171b, metalness: 0.72, roughness: 0.34
  }));
  tilt.add(body);

  /* Aro âmbar fino atrás da tela */
  var frameGeo = new THREE.ExtrudeGeometry(roundedRectShape(W - 0.1, H - 0.1, R - 0.04), {
    depth: 0.02, bevelEnabled: false, curveSegments: 24
  });
  var frameMesh = new THREE.Mesh(frameGeo, new THREE.MeshStandardMaterial({
    color: 0xf2a65a, metalness: 0.55, roughness: 0.4,
    emissive: 0x3e2917, emissiveIntensity: 0.55
  }));
  frameMesh.position.z = D / 2 - 0.012;
  tilt.add(frameMesh);

  /* ---------- Telas desenhadas em canvas 2D ---------- */
  var SW = 620, SH = 1300;

  function rr(c, px, py, w, h, r) {
    c.beginPath();
    c.moveTo(px + r, py);
    c.arcTo(px + w, py, px + w, py + h, r);
    c.arcTo(px + w, py + h, px, py + h, r);
    c.arcTo(px, py + h, px, py, r);
    c.arcTo(px, py, px + w, py, r);
    c.closePath();
  }

  function drawArt(c, ax, ay, as, r) {
    var art = c.createLinearGradient(ax, ay, ax + as, ay + as);
    art.addColorStop(0, "#ffd9a3"); art.addColorStop(0.45, "#f2a65a");
    art.addColorStop(1, "#8a4d16");
    rr(c, ax, ay, as, as, r); c.fillStyle = art; c.fill();
    c.save(); rr(c, ax, ay, as, as, r); c.clip();
    c.fillStyle = "rgba(20,13,5,.9)";
    c.beginPath(); c.arc(ax + as / 2, ay + as * 0.42, as * 0.22, 0, 7); c.fill();
    c.fillStyle = "#f2b866";
    c.beginPath(); c.arc(ax + as / 2, ay + as * 0.42, as * 0.1, 0, 7); c.fill();
    c.strokeStyle = "rgba(20,13,5,.55)"; c.lineWidth = Math.max(4, as * 0.025); c.lineCap = "round";
    for (var i = 0; i < 3; i++) {
      c.beginPath();
      var yy = ay + as * (0.72 + i * 0.1);
      for (var px = ax + as * 0.08; px <= ax + as * 0.92; px += as * 0.03) {
        var py = yy + Math.sin((px - ax) / as * 12 + i) * (as * 0.035);
        if (px === ax + as * 0.08) c.moveTo(px, py); else c.lineTo(px, py);
      }
      c.stroke();
    }
    c.restore();
  }

  function drawPill(c, y, title, sub) {
    rr(c, 46, y, SW - 92, 96, 48);
    c.fillStyle = "rgba(255,255,255,0.10)"; c.fill();
    c.strokeStyle = "rgba(255,255,255,0.22)"; c.lineWidth = 2; c.stroke();
    rr(c, 70, y + 22, 52, 52, 15);
    var mini = c.createLinearGradient(70, y, 122, y + 96);
    mini.addColorStop(0, "#f2b866"); mini.addColorStop(1, "#8a4d16");
    c.fillStyle = mini; c.fill();
    c.textAlign = "left";
    c.fillStyle = "#faf8f5"; c.font = "700 29px system-ui, sans-serif";
    c.fillText(title, 144, y + 46);
    c.fillStyle = "rgba(255,255,255,.55)"; c.font = "500 24px system-ui, sans-serif";
    c.fillText(sub, 144, y + 80);
    for (var d = 0; d < 3; d++) {
      c.fillStyle = d === 0 ? "#f2a65a" : "rgba(255,255,255,.42)";
      c.beginPath(); c.arc(SW - 168 + d * 42, y + 48, 9, 0, 7); c.fill();
    }
  }

  function drawPlayer(c, W2, H2) {
    /* Fundo AMOLED com respiro âmbar da capa */
    c.fillStyle = "#000"; c.fillRect(0, 0, W2, H2);
    var glow = c.createRadialGradient(W2 / 2, 430, 60, W2 / 2, 430, 560);
    glow.addColorStop(0, "rgba(242,166,90,0.42)");
    glow.addColorStop(0.55, "rgba(242,166,90,0.13)");
    glow.addColorStop(1, "rgba(0,0,0,0)");
    c.fillStyle = glow; c.fillRect(0, 0, W2, H2);

    /* Câmera frontal + hora */
    c.fillStyle = "#111"; c.beginPath(); c.arc(W2 / 2, 46, 13, 0, 7); c.fill();
    c.fillStyle = "rgba(255,255,255,.85)";
    c.font = "600 30px system-ui, sans-serif"; c.textAlign = "left";
    c.fillText("9:41", 44, 58);

    c.textAlign = "center";
    c.fillStyle = "rgba(255,255,255,.62)";
    c.font = "700 25px system-ui, sans-serif";
    c.fillText("T O C A N D O   A G O R A", W2 / 2, 150);

    var ax = 90, ay = 196, as = W2 - 180;
    drawArt(c, ax, ay, as, 42);

    c.fillStyle = "#faf8f5";
    c.font = "800 47px system-ui, sans-serif";
    c.fillText("Sua biblioteca", W2 / 2, ay + as + 92);
    c.fillStyle = "rgba(255,255,255,.58)";
    c.font = "500 33px system-ui, sans-serif";
    c.fillText("direto do aparelho", W2 / 2, ay + as + 146);

    /* Progresso */
    var py2 = ay + as + 206;
    rr(c, 70, py2, W2 - 140, 10, 5); c.fillStyle = "#2b2b30"; c.fill();
    rr(c, 70, py2, (W2 - 140) * 0.38, 10, 5); c.fillStyle = "#f2a65a"; c.fill();
    c.fillStyle = "rgba(255,255,255,.5)"; c.font = "500 26px system-ui, sans-serif";
    c.textAlign = "left"; c.fillText("1:24", 70, py2 + 44);
    c.textAlign = "right"; c.fillText("3:42", W2 - 70, py2 + 44);

    /* Controles */
    var cy = py2 + 150;
    c.fillStyle = "rgba(255,255,255,.85)";
    function tri(cx, dir, s) {
      c.beginPath();
      c.moveTo(cx + dir * s, cy);
      c.lineTo(cx - dir * s, cy - s * 0.82);
      c.lineTo(cx - dir * s, cy + s * 0.82);
      c.closePath(); c.fill();
      c.fillRect(cx + dir * (s + 8) - 4, cy - s * 0.82, 8, s * 1.64);
    }
    tri(W2 / 2 - 150, -1, 30); tri(W2 / 2 + 150, 1, 30);
    c.fillStyle = "#f2a65a";
    c.beginPath(); c.arc(W2 / 2, cy, 62, 0, 7); c.fill();
    c.fillStyle = "#140d05";
    c.fillRect(W2 / 2 - 26, cy - 30, 18, 60);
    c.fillRect(W2 / 2 + 9, cy - 30, 18, 60);

    drawPill(c, H2 - 150, "Sua biblioteca", "Lume");
  }

  function drawLibrary(c, W2, H2) {
    c.fillStyle = "#000"; c.fillRect(0, 0, W2, H2);
    var glow = c.createRadialGradient(W2 / 2, 180, 40, W2 / 2, 180, 520);
    glow.addColorStop(0, "rgba(242,166,90,0.22)");
    glow.addColorStop(1, "rgba(0,0,0,0)");
    c.fillStyle = glow; c.fillRect(0, 0, W2, 720);

    c.fillStyle = "rgba(255,255,255,.85)";
    c.font = "600 30px system-ui, sans-serif"; c.textAlign = "left";
    c.fillText("9:41", 44, 58);

    c.textAlign = "center";
    c.fillStyle = "#f2a65a"; c.font = "700 25px system-ui, sans-serif";
    c.fillText("B I B L I O T E C A", W2 / 2, 140);
    c.fillStyle = "#faf8f5"; c.font = "800 58px system-ui, sans-serif";
    c.fillText("Sua biblioteca", W2 / 2, 218);

    /* Busca */
    rr(c, 60, 270, W2 - 120, 86, 43);
    c.fillStyle = "rgba(255,255,255,0.08)"; c.fill();
    c.strokeStyle = "rgba(255,255,255,0.16)"; c.lineWidth = 2; c.stroke();
    c.strokeStyle = "rgba(255,255,255,.55)"; c.lineWidth = 4;
    c.beginPath(); c.arc(106, 307, 12, 0, 7); c.stroke();
    c.beginPath(); c.moveTo(115, 316); c.lineTo(124, 325); c.stroke();
    c.fillStyle = "rgba(255,255,255,.5)"; c.font = "500 29px system-ui, sans-serif";
    c.textAlign = "left"; c.fillText("Buscar músicas, álbuns…", 144, 324);

    /* Lista de faixas */
    var rows = [
      ["Luz da manhã", "Artista local"],
      ["Noite alta", "Álbum perdido"],
      ["Vento sul", "Coletânea"],
      ["Mar de vidro", "Demo"],
      ["Rua vazia", "Artista local"]
    ];
    var y = 404;
    rows.forEach(function (row) {
      drawArt(c, 60, y + 22, 104, 24);
      c.textAlign = "left";
      c.fillStyle = "#faf8f5"; c.font = "700 33px system-ui, sans-serif";
      c.fillText(row[0], 196, y + 72);
      c.fillStyle = "rgba(255,255,255,.5)"; c.font = "500 26px system-ui, sans-serif";
      c.fillText(row[1], 196, y + 112);
      c.fillStyle = "rgba(255,255,255,.08)";
      c.fillRect(60, y + 150, W2 - 120, 2);
      y += 154;
    });

    drawPill(c, H2 - 130, "Sua biblioteca", "Lume");
  }

  function drawNowbar(c, W2, H2) {
    c.fillStyle = "#000"; c.fillRect(0, 0, W2, H2);
    var glow = c.createRadialGradient(W2 / 2, 720, 60, W2 / 2, 720, 600);
    glow.addColorStop(0, "rgba(242,166,90,0.32)");
    glow.addColorStop(1, "rgba(0,0,0,0)");
    c.fillStyle = glow; c.fillRect(0, 0, W2, H2);

    c.fillStyle = "rgba(255,255,255,.85)";
    c.font = "600 30px system-ui, sans-serif"; c.textAlign = "left";
    c.fillText("9:41", 44, 58);

    /* Now Bar: cápsula com progresso ao vivo */
    c.textAlign = "center";
    c.fillStyle = "rgba(255,255,255,.55)"; c.font = "700 24px system-ui, sans-serif";
    c.fillText("L I V E   U P D A T E", W2 / 2, 146);

    rr(c, 46, 180, W2 - 92, 150, 54);
    c.fillStyle = "rgba(255,255,255,0.10)"; c.fill();
    c.strokeStyle = "rgba(255,255,255,0.22)"; c.lineWidth = 2; c.stroke();
    drawArt(c, 70, 204, 102, 24);
    c.textAlign = "left";
    c.fillStyle = "#faf8f5"; c.font = "700 32px system-ui, sans-serif";
    c.fillText("Sua biblioteca", 196, 246);
    c.fillStyle = "rgba(255,255,255,.55)"; c.font = "500 25px system-ui, sans-serif";
    c.fillText("Tocando agora", 196, 284);
    rr(c, 196, 300, W2 - 290, 8, 4); c.fillStyle = "rgba(255,255,255,.18)"; c.fill();
    rr(c, 196, 300, (W2 - 290) * 0.42, 8, 4); c.fillStyle = "#f2a65a"; c.fill();

    /* Tela do player abaixo */
    c.textAlign = "center";
    c.fillStyle = "#f2a65a"; c.font = "700 25px system-ui, sans-serif";
    c.fillText("A N D R O I D   1 6", W2 / 2, 420);

    var as = W2 - 220, ax = (W2 - as) / 2, ay = 470;
    drawArt(c, ax, ay, as, 40);

    c.fillStyle = "#faf8f5"; c.font = "800 46px system-ui, sans-serif";
    c.fillText("Sua biblioteca", W2 / 2, ay + as + 88);
    c.fillStyle = "rgba(255,255,255,.58)"; c.font = "500 32px system-ui, sans-serif";
    c.fillText("direto do aparelho", W2 / 2, ay + as + 138);

    var py2 = ay + as + 196;
    rr(c, 80, py2, W2 - 160, 10, 5); c.fillStyle = "#2b2b30"; c.fill();
    rr(c, 80, py2, (W2 - 160) * 0.42, 10, 5); c.fillStyle = "#f2a65a"; c.fill();
    c.fillStyle = "rgba(255,255,255,.5)"; c.font = "500 26px system-ui, sans-serif";
    c.textAlign = "left"; c.fillText("1:31", 80, py2 + 42);
    c.textAlign = "right"; c.fillText("3:42", W2 - 80, py2 + 42);

    /* Play */
    c.fillStyle = "#f2a65a";
    c.beginPath(); c.arc(W2 / 2, py2 + 150, 58, 0, 7); c.fill();
    c.fillStyle = "#140d05";
    c.fillRect(W2 / 2 - 24, py2 + 122, 17, 56);
    c.fillRect(W2 / 2 + 8, py2 + 122, 17, 56);
  }

  function drawCovers(c, W2, H2) {
    c.fillStyle = "#000"; c.fillRect(0, 0, W2, H2);
    var glow = c.createRadialGradient(W2 / 2, 560, 80, W2 / 2, 560, 560);
    glow.addColorStop(0, "rgba(242,166,90,0.30)");
    glow.addColorStop(1, "rgba(0,0,0,0)");
    c.fillStyle = glow; c.fillRect(0, 0, W2, H2);

    c.fillStyle = "rgba(255,255,255,.85)";
    c.font = "600 30px system-ui, sans-serif"; c.textAlign = "left";
    c.fillText("9:41", 44, 58);

    c.textAlign = "center";
    c.fillStyle = "#f2a65a"; c.font = "700 25px system-ui, sans-serif";
    c.fillText("C A P A   E N C O N T R A D A", W2 / 2, 146);

    var as = W2 - 180, ax = 90, ay = 210;
    drawArt(c, ax, ay, as, 42);

    /* Selo de confirmação */
    c.fillStyle = "#f2a65a";
    c.beginPath(); c.arc(ax + as - 34, ay + as - 34, 48, 0, 7); c.fill();
    c.strokeStyle = "#140d05"; c.lineWidth = 10; c.lineCap = "round"; c.lineJoin = "round";
    c.beginPath();
    c.moveTo(ax + as - 58, ay + as - 34);
    c.lineTo(ax + as - 41, ay + as - 17);
    c.lineTo(ax + as - 8, ay + as - 54);
    c.stroke();

    c.fillStyle = "#faf8f5"; c.font = "800 46px system-ui, sans-serif";
    c.fillText("Sua biblioteca", W2 / 2, ay + as + 92);
    c.fillStyle = "rgba(255,255,255,.58)"; c.font = "500 29px system-ui, sans-serif";
    c.fillText("MusicBrainz · Cover Art Archive", W2 / 2, ay + as + 144);

    /* Ações: descartar (vidro) e aplicar (âmbar) */
    var by = ay + as + 206;
    rr(c, 60, by, 230, 94, 47);
    c.fillStyle = "rgba(255,255,255,0.10)"; c.fill();
    c.strokeStyle = "rgba(255,255,255,0.24)"; c.lineWidth = 2; c.stroke();
    c.fillStyle = "#faf8f5"; c.font = "600 32px system-ui, sans-serif";
    c.textAlign = "center"; c.fillText("Descartar", 175, by + 59);

    rr(c, 330, by, 230, 94, 47);
    c.fillStyle = "#f2a65a"; c.fill();
    c.fillStyle = "#140d05"; c.font = "700 32px system-ui, sans-serif";
    c.fillText("Aplicar", 445, by + 59);

    c.fillStyle = "rgba(255,255,255,.45)"; c.font = "500 26px system-ui, sans-serif";
    c.fillText("Prévia antes de aplicar", W2 / 2, by + 164);

    drawPill(c, H2 - 130, "Sua biblioteca", "Capa encontrada");
  }

  var painters = {
    player: drawPlayer, library: drawLibrary, nowbar: drawNowbar, covers: drawCovers
  };

  function makeScreenCanvas(key) {
    var cv = document.createElement("canvas");
    cv.width = SW; cv.height = SH;
    var c = cv.getContext("2d");
    (painters[key] || drawPlayer)(c, SW, SH);
    return cv;
  }

  var screenCanvas = document.createElement("canvas");
  screenCanvas.width = SW; screenCanvas.height = SH;
  var screenCtx = screenCanvas.getContext("2d");
  var screenTex = new THREE.CanvasTexture(screenCanvas);
  screenTex.colorSpace = THREE.SRGBColorSpace;
  screenTex.anisotropy = 8;

  var screenCache = {};
  var currentScreen = null;

  setScreen = function (key) {
    if (!key || key === currentScreen) return;
    var src = screenCache[key] || (screenCache[key] = makeScreenCanvas(key));
    screenCtx.clearRect(0, 0, SW, SH);
    screenCtx.drawImage(src, 0, 0);
    screenTex.needsUpdate = true;
    currentScreen = key;
    if (reduced || !hasScroll) renderStatic();
  };

  /* Tela aplicada ao plano frontal do aparelho */
  var screenShape = roundedRectShape(W - 0.22, H - 0.22, R - 0.1);
  var screenGeo = new THREE.ShapeGeometry(screenShape, 24);
  (function fixUVs(geo, w, h) {
    var pos = geo.attributes.position, uv = geo.attributes.uv;
    for (var i = 0; i < pos.count; i++) {
      uv.setXY(i, (pos.getX(i) + w / 2) / w, (pos.getY(i) + h / 2) / h);
    }
    uv.needsUpdate = true;
  })(screenGeo, W - 0.22, H - 0.22);
  var screen = new THREE.Mesh(
    screenGeo,
    new THREE.MeshBasicMaterial({ map: screenTex, toneMapped: false })
  );
  screen.position.z = D / 2 + 0.012;
  tilt.add(screen);

  /* Botões laterais */
  var btnMat = new THREE.MeshStandardMaterial({ color: 0x2a2a30, metalness: 0.8, roughness: 0.35 });
  [[1.55, 0.72], [0.78, 0.5]].forEach(function (b) {
    var m = new THREE.Mesh(new THREE.BoxGeometry(0.05, b[1], 0.16), btnMat);
    m.position.set(W / 2 + 0.045, b[0], 0);
    tilt.add(m);
  });
  var power = new THREE.Mesh(new THREE.BoxGeometry(0.05, 0.42, 0.16), btnMat);
  power.position.set(-W / 2 - 0.045, 1.35, 0);
  tilt.add(power);

  /* Halo âmbar atrás do aparelho */
  var haloCanvas = document.createElement("canvas");
  haloCanvas.width = haloCanvas.height = 256;
  var hx = haloCanvas.getContext("2d");
  var hg = hx.createRadialGradient(128, 128, 10, 128, 128, 128);
  hg.addColorStop(0, "rgba(242,166,90,0.55)");
  hg.addColorStop(0.5, "rgba(242,166,90,0.18)");
  hg.addColorStop(1, "rgba(242,166,90,0)");
  hx.fillStyle = hg; hx.fillRect(0, 0, 256, 256);
  var halo = new THREE.Sprite(new THREE.SpriteMaterial({
    map: new THREE.CanvasTexture(haloCanvas), transparent: true, depthWrite: false
  }));
  halo.scale.set(9.5, 9.5, 1);
  halo.position.z = -2.4;
  root.add(halo);

  /* Spring do ponteiro (só com movimento ativo) */
  var target = { x: 0, y: 0 }, cur = { x: 0, y: 0 }, vel = { x: 0, y: 0 };
  var hovering = false;
  function onMove(e) {
    var r = stage.getBoundingClientRect();
    if (!r.width || !r.height) return;
    var px = (e.clientX - r.left) / r.width - 0.5;
    var py = (e.clientY - r.top) / r.height - 0.5;
    target.y = px * 0.7;
    target.x = -py * 0.4;
    hovering = true;
  }
  if (!reduced) {
    stage.addEventListener("pointermove", onMove);
    stage.addEventListener("pointerleave", function () {
      target.x = 0; target.y = 0; hovering = false;
    });
  }

  function resize() {
    var w = stage.clientWidth, h = stage.clientHeight;
    if (!w || !h) return;
    renderer.setSize(w, h, false);
    camera.aspect = w / h;
    camera.position.z = w / h < 0.8 ? 13.5 : 11.5;
    camera.updateProjectionMatrix();
    if (reduced || !hasScroll) renderStatic();
  }

  /* Pausa fora da viewport */
  var visible = true;
  if ("IntersectionObserver" in window) {
    new IntersectionObserver(function (entries) {
      visible = entries[0].isIntersecting;
    }, { threshold: 0.02 }).observe(stage);
  }

  var clock = new THREE.Clock();
  var staticT = 0;

  function renderFrame(t, dt) {
    var floatY = reduced ? 0 : Math.sin(t * 0.9) * 0.12;
    root.position.set(pose.x, pose.y + floatY, 0);
    root.scale.setScalar(pose.s);

    if (reduced) {
      tilt.rotation.set(pose.rx, pose.ry, 0);
      halo.material.opacity = 0.82;
    } else {
      var k = 42, damp = 11;
      ["x", "y"].forEach(function (axis) {
        var f = (target[axis] - cur[axis]) * k - vel[axis] * damp;
        vel[axis] += f * dt;
        cur[axis] += vel[axis] * dt;
      });
      var sway = hovering ? 0 : Math.sin(t * 0.55) * 0.04;
      tilt.rotation.y = pose.ry + sway + cur.y;
      tilt.rotation.x = pose.rx + Math.sin(t * 0.42) * 0.02 + cur.x;
      halo.material.opacity = 0.82 + Math.sin(t * 0.9) * 0.18;
    }
    renderer.render(scene, camera);
  }

  function renderStatic() {
    /* Um quadro fixo para prefers-reduced-motion ou sem GSAP */
    if (!canvas.width || !canvas.height) return;
    renderFrame(staticT, 0.016);
  }

  onPoseChange = function () {
    if (reduced || !hasScroll) renderStatic();
  };

  setScreen("player");
  resize();
  window.addEventListener("resize", resize);

  if (reduced) {
    /* Sem laço contínuo: quadro estático, redesenhado só quando preciso */
    renderStatic();
    return;
  }

  function frame() {
    requestAnimationFrame(frame);
    if (!visible || document.hidden || contextLost) {
      clock.getDelta(); /* descarta o tempo parado */
      return;
    }
    var dt = Math.min(clock.getDelta(), 0.033);
    staticT += dt;
    renderFrame(clock.elapsedTime, dt);
  }
  frame();
})();
