/* A small standalone 2D drawing engine. Only one scene is ever scheduled. */
/* global AbortController, document, devicePixelRatio, getComputedStyle, requestAnimationFrame, cancelAnimationFrame, ResizeObserver, innerWidth, innerHeight */
export function makeLighting(gate, model) {
  const $ = (selector) => gate.querySelector(selector)
  const controller = new AbortController()
  const signal = controller.signal
  const sea = $('#currents'),
    beam = $('#spectrum')
  const water = sea.getContext('2d'),
    glass = beam.getContext('2d', { alpha: false })
  const panel = $('#frame'),
    input = { x: 0, y: 0, targetX: 0, targetY: 0 }
  const tau = 2 * Math.PI,
    { sin, cos, abs, max, min, pow, exp, sqrt } = Math
  let box,
    view = 'lake',
    busy = false,
    active = false,
    id = 0,
    lastTime = 0,
    t = 0,
    batch = 0,
    pauseTime = 0
  let w = 0,
    h = 0,
    dx = 0,
    dy = 0,
    scale = 1,
    spread = 0,
    lineY = 0
  let seed = 73
  const rnd = () => {
    seed = (seed * 1664525 + 1013904223) >>> 0
    return seed / 4294967296
  }
  const lights = [
    0.483, 0.529, 0.554, 0.581, 0.602, 0.636, 0.696, 0.733, 0.762, 0.797, 0.829, 0.881, 0.9, 0.949,
    0.979, 0.994,
  ]
  const sparkles = Array.from({ length: 1150 }, (_, i) => {
    const depth = pow(rnd(), 1.6)
    return {
      u: i < 720 ? lights[i % lights.length] + (rnd() - 0.5) * (0.012 + 0.038 * depth) : rnd(),
      v: depth,
      phase: rnd() * tau,
      len: 2 + rnd() * 16,
      sp: 0.85 + rnd() * 2.4,
      gold: i < 720,
    }
  })
  const fog = Array.from({ length: 24 }, () => ({
    u: rnd() * 0.62 - 0.04,
    v: 0.115 + rnd() * 0.172,
    s: 0.032 + rnd() * 0.094,
    p: rnd() * tau,
    j: 0.35 + rnd() * 0.66,
  }))
  const pools = []
  const puff = document.createElement('canvas')
  puff.height = puff.width = 172
  const shade = puff.getContext('2d'),
    f = shade.createRadialGradient(86, 86, 0, 86, 86, 86)
  f.addColorStop(0, '#effbffea')
  f.addColorStop(0.6, '#d2edf857')
  f.addColorStop(1, '#a3e0fa00')
  shade.fillStyle = f
  shade.fillRect(0, 0, 172, 172)
  function layout() {
    if (!active) return
    box = panel.getBoundingClientRect()
    w = panel.clientWidth
    h = panel.clientHeight
    if (!w || !h) return
    if (view === 'lake') {
      let r = min(1.6, devicePixelRatio || 1, 1960 / w)
      sea.width = Math.round(w * r)
      sea.height = Math.round(h * r)
      water.setTransform(r, 0, 0, r, 0, 0)
      scale = max(w / 1672, h / 941)
      const weight = (parseFloat(getComputedStyle(panel).getPropertyValue('--lake-x')) || 50) / 100
      dx = (w - 1672 * scale) * weight
      dy = (h - 941 * scale) / 2
      lineY = dy + 620 * scale
      spread = 941 * scale * 0.34
    } else {
      const bw = beam.clientWidth,
        bh = beam.clientHeight
      beam.width = max(280, min(524, Math.ceil(bw * 0.4)))
      beam.height = max(152, Math.round((beam.width * bh) / max(bw, 1)))
      batch = glass.createImageData(beam.width, beam.height)
    }
    paint()
  }
  function lake() {
    const p = water
    p.clearRect(0, 0, w, h)
    const sw = 1672 * scale,
      sh = 941 * scale
    // Different layers of mountain fog, drifting at different speeds.
    for (const a of fog) {
      let x = dx + sw * (a.u + 0.053 * sin(a.j * t * 0.22 + a.p) + input.x * 0.016 * a.j),
        y = dy + sh * (a.v + 0.012 * cos(a.p + t * 0.23))
      const fw = a.s * sw * 3.5,
        fh = fw * (0.135 + 0.04 * a.j)
      p.globalAlpha = 0.063 + 0.057 * sin(a.p + t * 0.37)
      p.drawImage(puff, x - fw * 0.5, y - fh * 0.5, fw, fh)
    }
    p.globalAlpha = 1
    // A small flock follows an arc across the distant treeline.
    const flight = (t * 0.02 + 0.289) % 1
    const skyX = sw * (1.16 * flight - 0.08) + dx,
      skyY = sh * (0.165 + 0.046 * cos(flight * 5.8)) + dy
    p.strokeStyle = '#112d44aa'
    p.lineCap = 'round'
    for (let i = 0; i < 5; i++) {
      const x = skyX + (i - 2) * sw * 0.019,
        y = skyY + sh * ((i % 2) * 0.014 + 0.009 * sin(t * 0.86 + i))
      const size = scale * (5 + (i % 3) * 1.6),
        flap = sin(t * 4.1 + i * 1.24) * 0.37
      p.lineWidth = max(0.68, scale * 1.4)
      p.beginPath()
      p.moveTo(x - size, y + flap * size)
      p.quadraticCurveTo(x - size * 0.46, y - size * 0.24, x, y + size * 0.18)
      p.quadraticCurveTo(x + size * 0.46, y - size * 0.28, x + size, y + flap * size)
      p.stroke()
    }
    if (lineY >= h) return
    // Depth-projected wave crests. The lights on the opposite bank reflect in individual
    // streaks whose foreshortening, speed and specular falloff vary with distance.
    const edge = lineY
    p.save()
    p.beginPath()
    p.rect(0, edge, w, h - edge)
    p.clip()
    p.fillStyle = 'rgba(4,42,69,.23)'
    p.fillRect(0, edge, w, h - edge)
    for (const a of sparkles) {
      const v = a.v,
        z = 0.33 + v * 0.97,
        ph = a.phase + t * a.sp * 0.74
      const k = t * 2.22 - v * 73 + a.u * 19.4
      const dx1 =
        sin(k + ph * 0.16) +
        0.54 * sin(t * 1.33 - v * 166 + a.u * 24) +
        0.22 * sin(2 * ph + v * 232)
      const spec = cos(dx1 * 2.55 + ph * 0.4)
      let x = dx + a.u * sw + scale * z * (dx1 * 9 + 8 * sin(ph)),
        y = edge + spread * v + scale * z * (1.6 * dx1 + 3 * cos(ph))
      if (y > h + 8 || x < -36 || x > w + 36) continue
      const gain = 0.31 + 0.69 * spec * spec
      const width = scale * z * a.len * (1.25 + 0.52 * dx1)
      p.globalAlpha = (a.gold ? 0.77 : 0.34) * gain
      p.fillStyle =
        spec < -0.08 ? '#062540' : a.gold ? (v < 0.52 ? '#ffdf9b' : '#ffa76d') : '#8fdef7'
      p.beginPath()
      p.ellipse(
        x,
        y,
        max(0.5, width),
        max(0.34, z * scale * (a.gold ? 1.15 : 0.76)),
        0.013 * dx1,
        0,
        tau,
      )
      p.fill()
    }
    p.globalAlpha = 1
    // Pointer disturbances are damped wave packets. Elliptical projection follows depth.
    for (let k = pools.length - 1; k >= 0; k--) {
      const r = pools[k],
        age = t - r.at
      if (age > 2.45) {
        pools.splice(k, 1)
        continue
      }
      for (let n = 0; n < 4; n++) {
        const q = age - 0.16 * n
        if (q <= 0) continue
        const radius = (22 + sqrt(q) * 108) * r.speed
        p.globalAlpha = 0.45 * max(0, 1 - age / 2.45) * (1 - 0.17 * n) * min(1, 5 * q)
        p.lineWidth = max(0.8, 1.6 - q * 0.6)
        p.strokeStyle = n % 2 ? '#063c54' : '#c5e9ff'
        p.beginPath()
        p.ellipse(r.x, r.y, radius, radius * 0.165, 0, 0, tau)
        p.stroke()
      }
    }
    p.restore()
  }
  function colorLight() {
    if (!batch) return
    const b = batch.data,
      width = batch.width,
      height = batch.height
    const a = t * 0.6,
      A = sin(a * 0.78),
      B = cos(a * 0.69),
      C = cos(a * 1.27)
    const cx = 0.5 + input.x * 0.105 + 0.043 * A,
      cy = 0.508 + input.y * 0.065 + 0.026 * B
    const th = 0.4 * A - 0.12 + input.x * 0.32,
      co = cos(th),
      si = sin(th)
    const ribs = max(22, beam.clientWidth / 23)
    const drift = new Float32Array(width),
      shade = new Float32Array(width)
    const edge = new Float32Array(width),
      note = new Float32Array(width)
    for (let x = 0; x < width; x++) {
      const u = x / width,
        phase = (u * ribs) % 1,
        arc = 2 * phase - 1
      const l = abs(arc)
      drift[x] = (0.005 * arc + 0.0053 * arc * l * l) * min(1, abs(u - 0.5) * 6 + 0.16)
      shade[x] = 1 + sin(phase * tau) * 0.034 - 0.052 * l * l * l
      edge[x] = 0.093 * sin(8 * u + a * 1.12) + 0.034 * sin(15 * u - 0.6 * a)
      note[x] = 0.073 * cos(8 * u - a * 0.93) + 0.03 * sin(16 * u + 0.75 * a)
    }
    // Continuous density fields form a translucent, folding ribbon behind the glass.
    for (let y = 0, i = 0; y < height; y++) {
      const v = y / height
      const row = (v - cy) * 0.76
      const skew = 0.058 * sin(a + 0.8 + v * 6) + 0.021 * sin(a * 0.75 + v * 13)
      for (let x = 0; x < width; x++, i += 4) {
        let u = x / width - cx + drift[x]
        let px = (u + skew) * co - row * si,
          py = (u + skew) * si + row * co
        let lx = px + 0.085 + 0.038 * B,
          ly = py - edge[x] + 0.018 * C
        const c1 = exp(-lx * lx * 21 - ly * ly * 15)
        let rx = px - 0.134 - 0.032 * A,
          ry = py - note[x] - 0.041
        const c2 = exp(-rx * rx * 28 - ry * ry * 27)
        let sx = 0.72 * px + 0.7 * py - 0.028 * B,
          sy = 0.72 * py - 0.7 * px - 0.036 * C
        const seam = exp(-sx * sx * 155 - sy * sy * 23)
        let depth = exp(-((px + 0.078 * C) ** 2) * 51 - (py + 0.039 * B + edge[x] * 0.52) ** 2 * 76)
        let gold = exp(-((px - 0.135 + 0.065 * A) ** 2) * 67 - (py - 0.138 + note[x]) ** 2 * 105)
        const weight = min(0.99, c1 * 0.96 + c2 * 0.93 + seam * 0.5)
        const pink = min(1, (c2 * 0.86 + seam * 0.65) * (1 - 0.58 * depth))
        const cyan = exp(-((px + 0.135) ** 2) * 21 - (py - 0.115 + edge[x]) ** 2 * 54)
        const shine = shade[x]
        let R = 3 + min(0.99, pink * 1.27) * 268 + gold * 110
        let G = 168 - 108 * depth + 70 * cyan - 47 * pink + 91 * gold
        let H = 217 - 67 * depth + 28 * cyan - 126 * pink + 17 * seam + 25 * gold
        b[i] = 255 + weight * (R * shine - 255)
        b[i + 1] = 255 + weight * (G * shine - 255)
        b[i + 2] = 255 + weight * (H * shine - 255)
        b[i + 3] = 255
      }
    }
    glass.putImageData(batch, 0, 0)
  }
  function paint() {
    if (!active || !w || !h) return
    if (view === 'lake') lake()
    else colorLight()
  }
  function run(now) {
    id = 0
    if (!active || model.reduced || busy || document.hidden) return
    const dt = now - lastTime
    if (!lastTime || dt >= 1000 / (view === 'glow' ? 30 : 36) - 0.65) {
      if (lastTime) t += min(dt, 112) / 1000
      lastTime = now
      input.x += (input.targetX - input.x) * 0.077
      input.y += (input.targetY - input.y) * 0.077
      paint()
    }
    id = requestAnimationFrame(run)
  }
  function motion() {
    cancelAnimationFrame(id)
    lastTime = 0
    if (active && !model.reduced && !busy && !document.hidden) id = requestAnimationFrame(run)
  }
  function stop() {
    cancelAnimationFrame(id)
    active = false
    busy = false
    pools.length = 0
    lastTime = 0
  }
  function start(mode, reset) {
    view = mode
    active = true
    busy = false
    if (reset) t = 0
    pools.length = 0
    layout()
    motion()
  }
  const observe = new ResizeObserver(() => layout())
  observe.observe(panel)
  observe.observe(beam)
  document.addEventListener('visibilitychange', motion, { signal })
  gate.addEventListener(
    'pointermove',
    (e) => {
      if (!active || model.reduced || e.pointerType !== 'mouse' || busy) return
      input.targetX = e.clientX / innerWidth - 0.5
      input.targetY = e.clientY / innerHeight - 0.5
      if (view === 'lake' && t - pauseTime > 0.19 && !e.target.closest('button')) {
        const x = e.clientX - box.left,
          y = e.clientY - box.top
        if (y > lineY) {
          pools.push({ x, y, at: t, speed: 0.7 + (0.48 * (y - lineY)) / spread })
          pauseTime = t
        }
      }
    },
    { passive: true, signal },
  )
  gate.addEventListener(
    'pointerleave',
    () => {
      input.targetX = input.targetY = 0
    },
    { signal },
  )
  gate.addEventListener(
    'pointerdown',
    (e) => {
      if (!active || model.reduced || !box || busy || e.target.closest('button')) return
      const x = e.clientX - box.left,
        y = e.clientY - box.top
      if (view === 'lake' && y > lineY) pools.push({ x, y, at: t, speed: 1.05 })
      else if (view === 'glow') {
        input.x = 2 * (x / w - 0.5)
        input.y = 1.7 * (y / h - 0.5)
      }
    },
    { passive: true, signal },
  )
  return {
    start,
    dispose() {
      stop()
      observe.disconnect()
      controller.abort()
    },
    motion,
    freeze(value) {
      busy = value
      motion()
    },
  }
}
