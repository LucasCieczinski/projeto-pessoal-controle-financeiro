const BRL_CURRENCY = new Intl.NumberFormat('pt-BR', {
  style: 'currency',
  currency: 'BRL',
});

const BRL_INPUT = new Intl.NumberFormat('pt-BR', {
  minimumFractionDigits: 2,
  maximumFractionDigits: 2,
});

const MAX_SAFE_CENTS = 999_999_999_999;

export function toCents(value: number): number {
  return Number.isFinite(value) ? Math.round(value * 100) : 0;
}

export function formatMoney(value: number): string {
  return BRL_CURRENCY.format(value);
}

export function formatSignedMoney(value: number): string {
  const sign = value > 0 ? '+ ' : value < 0 ? '− ' : '';
  return sign + formatMoney(Math.abs(value));
}

export function formatAmountInput(value: number): string {
  return BRL_INPUT.format(value);
}

export function parsePositiveAmount(value: string): number | null {
  return parseAmountWithRule(value, 1);
}

export function parseNonNegativeAmount(value: string): number | null {
  return parseAmountWithRule(value, 0);
}

function parseAmountWithRule(value: string, minCents: number): number | null {
  const input = value.trim().replace(/\s/g, '');
  const isGrouped = /^\d{1,3}(?:\.\d{3})+(?:,\d{1,2})?$/.test(input);
  const isSimple = /^\d+(?:[,.]\d{1,2})?$/.test(input);
  if (!isGrouped && !isSimple) {
    return null;
  }

  const normalized = isGrouped
    ? input.replace(/\./g, '').replace(',', '.')
    : input.replace(',', '.');
  const [integer, decimal = ''] = normalized.split('.');
  const cents = Number(integer) * 100 + Number(decimal.padEnd(2, '0'));
  return Number.isSafeInteger(cents) && cents >= minCents && cents <= MAX_SAFE_CENTS
    ? cents / 100
    : null;
}
