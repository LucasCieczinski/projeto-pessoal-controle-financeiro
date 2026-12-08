import {
  formatAmountInput,
  formatMoney,
  formatSignedMoney,
  parseNonNegativeAmount,
  parsePositiveAmount,
  toCents,
} from './money';

describe('money utils', () => {
  it('converte valores para centavos inteiros com segurança', () => {
    expect(toCents(19.99)).toBe(1999);
    expect(toCents(0.1 + 0.2)).toBe(30);
    expect(toCents(Number.NaN)).toBe(0);
  });

  it('formata valores em reais e com sinal mantendo dígitos consistentes', () => {
    expect(formatMoney(1234.5)).toContain('1.234,50');
    expect(formatSignedMoney(100)).toContain('+ ');
    expect(formatSignedMoney(-100)).toContain('− ');
    expect(formatSignedMoney(0)).not.toContain('+');
    expect(formatAmountInput(1234.5)).toBe('1.234,50');
  });

  it('valida quantias positivas e não negativas no padrão brasileiro', () => {
    expect(parsePositiveAmount('1.234,56')).toBe(1234.56);
    expect(parsePositiveAmount('0,00')).toBeNull();
    expect(parsePositiveAmount('1,234')).toBeNull();
    expect(parseNonNegativeAmount('0,00')).toBe(0);
    expect(parseNonNegativeAmount('-10,00')).toBeNull();
  });
});
