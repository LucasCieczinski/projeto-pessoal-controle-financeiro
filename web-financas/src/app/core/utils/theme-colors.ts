/**
 * Converte valores `oklch(L C H)` em `rgb(r, g, b)` compatível com o ZRender do ECharts.
 */
export function oklchToRgb(raw: string): string | null {
  const match = raw
    .trim()
    .match(/^oklch\(\s*([\d.]+)(%?)\s+([\d.]+)\s+([\d.]+)(?:\s*\/\s*([\d.]+)(%?))?\s*\)$/i);
  if (!match) return null;

  const l = match[2] === '%' ? Number(match[1]) / 100 : Number(match[1]);
  const c = Number(match[3]);
  const hRad = (Number(match[4]) * Math.PI) / 180;

  const a = c * Math.cos(hRad);
  const b = c * Math.sin(hRad);

  const l_ = l + 0.3963377774 * a + 0.2158037573 * b;
  const m_ = l - 0.1055613458 * a - 0.0638541728 * b;
  const s_ = l - 0.0894841775 * a - 1.291485548 * b;

  const l3 = l_ * l_ * l_;
  const m3 = m_ * m_ * m_;
  const s3 = s_ * s_ * s_;

  const rLin = 4.0767416621 * l3 - 3.3077115913 * m3 + 0.2309699292 * s3;
  const gLin = -1.2684380046 * l3 + 2.6097574011 * m3 - 0.3413193965 * s3;
  const bLin = -0.0041960863 * l3 - 0.7034186147 * m3 + 1.707614701 * s3;

  const toSrgb = (v: number): number => {
    const clamped = Math.min(1, Math.max(0, v));
    const encoded =
      clamped <= 0.0031308 ? 12.92 * clamped : 1.055 * Math.pow(clamped, 1 / 2.4) - 0.055;
    return Math.round(Math.min(1, Math.max(0, encoded)) * 255);
  };

  return `rgb(${toSrgb(rLin)}, ${toSrgb(gLin)}, ${toSrgb(bLin)})`;
}

export function readThemeColor(doc: Document, tokenName: string, fallback: string): string {
  const win = doc.defaultView;
  if (!win || typeof win.getComputedStyle !== 'function') {
    return fallback;
  }
  const raw = win.getComputedStyle(doc.documentElement).getPropertyValue(tokenName).trim();
  if (!raw) return fallback;
  return oklchToRgb(raw) ?? raw;
}

export function prefersReducedMotion(doc: Document): boolean {
  const win = doc.defaultView;
  return Boolean(
    win &&
    typeof win.matchMedia === 'function' &&
    win.matchMedia('(prefers-reduced-motion: reduce)').matches,
  );
}

export function escapeHtml(text: string): string {
  return text
    .replace(/&/g, '&amp;')
    .replace(/</g, '&lt;')
    .replace(/>/g, '&gt;')
    .replace(/"/g, '&quot;');
}
