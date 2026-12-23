export function makeLighting(
  gate: HTMLElement,
  model: { reduced: boolean },
): {
  start(scene: 'lake' | 'glow', reset: boolean): void
  motion(): void
  freeze(value: boolean): void
  dispose(): void
}
