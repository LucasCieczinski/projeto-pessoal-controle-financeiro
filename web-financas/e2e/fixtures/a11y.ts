import AxeBuilder from '@axe-core/playwright';
import { expect, Page } from '@playwright/test';

export async function seedTheme(page: Page, theme: 'light' | 'dark'): Promise<void> {
  await page.addInitScript((mode) => {
    localStorage.setItem('atona.theme', mode);
  }, theme);
}

export async function expectNoHorizontalOverflow(page: Page): Promise<void> {
  const overflow = await page.evaluate(() => {
    const vw = window.innerWidth;
    const offenders = Array.from(document.querySelectorAll<HTMLElement>('*'))
      .filter((el) => {
        const rect = el.getBoundingClientRect();
        return rect.width > 0 && (rect.right > vw + 1 || rect.left < -1);
      })
      .slice(0, 8)
      .map((el) => ({
        tag: el.tagName.toLowerCase(),
        cls: el.className,
        left: Math.round(el.getBoundingClientRect().left),
        right: Math.round(el.getBoundingClientRect().right),
        width: Math.round(el.getBoundingClientRect().width),
      }));
    return {
      scrollWidth: document.documentElement.scrollWidth,
      innerWidth: vw,
      offenders,
    };
  });
  expect(
    overflow.scrollWidth,
    `Overflow horizontal detectado: scrollWidth=${overflow.scrollWidth}, innerWidth=${overflow.innerWidth}, offenders=${JSON.stringify(overflow.offenders)}`,
  ).toBeLessThanOrEqual(overflow.innerWidth + 1);
}

export async function expectNoA11yViolations(page: Page, label = 'página'): Promise<void> {
  const results = await new AxeBuilder({ page })
    .withTags(['wcag2a', 'wcag2aa', 'wcag21aa', 'wcag22aa'])
    .analyze();

  const summary = results.violations.map((violation) => ({
    id: violation.id,
    impact: violation.impact,
    help: violation.help,
    nodes: violation.nodes.map((node) => ({
      target: node.target,
      failureSummary: node.failureSummary,
    })),
  }));

  expect(summary, `Violações axe-core encontradas em ${label}`).toEqual([]);
}
