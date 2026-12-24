/* Standalone 2D glow renderer (autonomous flow, unaffected by pointer movement). */
/* global AbortController, document, requestAnimationFrame, cancelAnimationFrame, ResizeObserver */
export function makeLighting(gate, model) {
  const $ = (selector) => gate.querySelector(selector)
  const controller = new AbortController()
  const signal = controller.signal
  const beam = $('#spectrum')
  const glass = beam ? beam.getContext('2d', { alpha: false }) : null
  const panel = $('#frame')
  const tau = 2 * Math.PI,
    { sin, cos, abs, max, min, exp } = Math
  let busy = false,
    active = false,
    id = 0,
    lastTime = 0,
    t = 0,
    batch = null
  let w = 0,
    h = 0

  function layout() {
    if (!active || !beam || !glass || !panel) return
    w = panel.clientWidth
    h = panel.clientHeight
    if (!w || !h) return
    const bw = beam.clientWidth,
      bh = beam.clientHeight
    if (!bw || !bh) return
    const nw = max(240, min(360, Math.ceil(bw * 0.3)))
    const nh = max(136, Math.round((nw * bh) / max(bw, 1)))
    if (beam.width !== nw || beam.height !== nh || !batch) {
      beam.width = nw
      beam.height = nh
      batch = glass.createImageData(nw, nh)
    }
    paint()
  }

  function colorLight() {
    if (!batch || !glass) return
    const b = batch.data,
      width = batch.width,
      height = batch.height
    const a = t * 0.6,
      A = sin(a * 0.78),
      B = cos(a * 0.69),
      C = cos(a * 1.27)
    const cx = 0.5 + 0.043 * A,
      cy = 0.508 + 0.026 * B
    const th = 0.4 * A - 0.12,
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
    for (let y = 0, i = 0; y < height; y++) {
      const v = y / height
      const row = (v - cy) * 0.76
      const skew = 0.058 * sin(a + 0.8 + v * 6) + 0.021 * sin(a * 0.75 + v * 13)
      for (let x = 0; x < width; x++, i += 4) {
        const u = x / width - cx + drift[x]
        const px = (u + skew) * co - row * si,
          py = (u + skew) * si + row * co
        const lx = px + 0.085 + 0.038 * B,
          ly = py - edge[x] + 0.018 * C
        const c1 = exp(-lx * lx * 21 - ly * ly * 15)
        const rx = px - 0.134 - 0.032 * A,
          ry = py - note[x] - 0.041
        const c2 = exp(-rx * rx * 28 - ry * ry * 27)
        const sx = 0.72 * px + 0.7 * py - 0.028 * B,
          sy = 0.72 * py - 0.7 * px - 0.036 * C
        const seam = exp(-sx * sx * 155 - sy * sy * 23)
        const depth = exp(-((px + 0.078 * C) ** 2) * 51 - ((py + 0.039 * B + edge[x] * 0.52) ** 2) * 76)
        const gold = exp(-((px - 0.135 + 0.065 * A) ** 2) * 67 - ((py - 0.138 + note[x]) ** 2) * 105)
        const weight = min(0.99, c1 * 0.96 + c2 * 0.93 + seam * 0.5)
        const pink = min(1, (c2 * 0.86 + seam * 0.65) * (1 - 0.58 * depth))
        const cyan = exp(-((px + 0.135) ** 2) * 21 - ((py - 0.115 + edge[x]) ** 2) * 54)
        const shine = shade[x]
        const R = 3 + min(0.99, pink * 1.27) * 268 + gold * 110
        const G = 168 - 108 * depth + 70 * cyan - 47 * pink + 91 * gold
        const H = 217 - 67 * depth + 28 * cyan - 126 * pink + 17 * seam + 25 * gold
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
    colorLight()
  }

  function run(now) {
    id = 0
    if (!active || model.reduced || busy || document.hidden) return
    const dt = now - lastTime
    if (!lastTime || dt >= 1000 / 30 - 0.65) {
      if (lastTime) t += min(dt, 112) / 1000
      lastTime = now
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
    lastTime = 0
  }

  function start(_mode, reset) {
    active = true
    busy = false
    if (reset) t = 0
    layout()
    motion()
  }

  const observe = new ResizeObserver(() => layout())
  if (panel) observe.observe(panel)
  if (beam) observe.observe(beam)
  document.addEventListener('visibilitychange', motion, { signal })

  return {
    start,
    motion,
    freeze(value) {
      busy = value
      motion()
    },
    dispose() {
      stop()
      observe.disconnect()
      controller.abort()
    },
  }
}
