import { TestBed } from '@angular/core/testing';
import { vi } from 'vitest';
import { MonthlyHistoryItem } from '../../core/movements/movement.models';
import { MonthlyComparisonChartComponent } from './monthly-comparison-chart.component';

function buildItems(count: number): MonthlyHistoryItem[] {
  return Array.from({ length: count }, (_, idx) => {
    const mes = (idx % 12) + 1;
    const entradas = idx === 0 ? 5000 : 1200 + idx * 100;
    const saidas = idx === 1 ? 3000 : 800 + idx * 50;
    return {
      ano: 2025,
      mes,
      entradas,
      saidas,
      resultado: Number((entradas - saidas).toFixed(2)),
    };
  });
}

describe('MonthlyComparisonChartComponent', () => {
  it('renderiza estados de carregamento, erro com retry e vazio sem inventar dados', async () => {
    await TestBed.configureTestingModule({
      imports: [MonthlyComparisonChartComponent],
    }).compileComponents();

    const fixture = TestBed.createComponent(MonthlyComparisonChartComponent);
    fixture.componentRef.setInput('loading', true);
    fixture.detectChanges();

    const el = fixture.nativeElement as HTMLElement;
    expect(el.querySelector('[role="status"]')?.textContent).toContain('Carregando evolução');
    expect(el.querySelector('app-echarts-host')).toBeNull();

    const retrySpy = vi.fn();
    fixture.componentInstance.retryRequested.subscribe(retrySpy);
    fixture.componentRef.setInput('loading', false);
    fixture.componentRef.setInput('errorMessage', 'Falha temporária no histórico.');
    fixture.detectChanges();

    expect(el.querySelector('[role="alert"]')?.textContent).toContain(
      'Falha temporária no histórico.',
    );
    (el.querySelector('.retry-btn') as HTMLButtonElement).click();
    expect(retrySpy).toHaveBeenCalledOnce();

    fixture.componentRef.setInput('errorMessage', '');
    fixture.componentRef.setInput('items', [
      { ano: 2025, mes: 1, entradas: 0, saidas: 0, resultado: 0 },
      { ano: 2025, mes: 2, entradas: 0, saidas: 0, resultado: 0 },
    ]);
    fixture.detectChanges();

    expect(el.querySelector('.chart-empty')?.textContent).toContain('Sem lançamentos realizados');
    expect(el.querySelector('app-echarts-host')).toBeNull();
  });

  it('monta opção ECharts com barras e linha de resultado, chips acessíveis e tabela sr-only', async () => {
    await TestBed.configureTestingModule({
      imports: [MonthlyComparisonChartComponent],
    }).compileComponents();

    const fixture = TestBed.createComponent(MonthlyComparisonChartComponent);
    const items = buildItems(12);
    fixture.componentRef.setInput('items', items);
    fixture.componentRef.setInput('selectedMonths', 12);
    fixture.detectChanges();

    const el = fixture.nativeElement as HTMLElement;
    expect(el.querySelector('app-echarts-host')).toBeTruthy();

    const option = fixture.componentInstance.chartOption() as {
      series: Array<{ name: string; type: string; data: number[] }>;
    };
    expect(option.series).toHaveLength(3);
    expect(option.series.map((s) => `${s.name}:${s.type}`)).toEqual([
      'Entradas:bar',
      'Saídas:bar',
      'Resultado:line',
    ]);
    expect(option.series[0].data).toHaveLength(12);

    const chips = el.querySelectorAll('.month-chip');
    expect(chips).toHaveLength(12);

    const rows = el.querySelectorAll('table.sr-only tbody tr');
    expect(rows).toHaveLength(12);

    // Seleciona o mês 2 (idx 1) com resultado negativo via teclado (Enter)
    chips[1].dispatchEvent(new KeyboardEvent('keydown', { key: 'Enter', bubbles: true }));
    fixture.detectChanges();

    const summary = el.querySelector('.selected-month-summary');
    expect(summary?.textContent).toContain('Fevereiro de 2025');
    expect(summary?.querySelectorAll('dd.negative')).toHaveLength(2);
    expect(summary?.textContent).toContain('1.700,00');
  });

  it('alterna entre 6 meses e 12 meses atualizando aria-pressed e emitindo monthsChange', async () => {
    await TestBed.configureTestingModule({
      imports: [MonthlyComparisonChartComponent],
    }).compileComponents();

    const fixture = TestBed.createComponent(MonthlyComparisonChartComponent);
    const monthsSpy = vi.fn();
    fixture.componentInstance.monthsChange.subscribe(monthsSpy);
    fixture.componentRef.setInput('items', buildItems(12));
    fixture.componentRef.setInput('selectedMonths', 12);
    fixture.detectChanges();

    const el = fixture.nativeElement as HTMLElement;
    const buttons = Array.from(el.querySelectorAll('.toggle-btn')) as HTMLButtonElement[];
    expect(buttons[0].getAttribute('aria-pressed')).toBe('false');
    expect(buttons[1].getAttribute('aria-pressed')).toBe('true');

    buttons[0].click();
    expect(monthsSpy).toHaveBeenCalledWith(6);

    fixture.componentRef.setInput('selectedMonths', 6);
    fixture.componentRef.setInput('items', buildItems(6));
    fixture.detectChanges();

    expect(buttons[0].getAttribute('aria-pressed')).toBe('true');
    expect(buttons[1].getAttribute('aria-pressed')).toBe('false');
    expect(el.querySelectorAll('.month-chip')).toHaveLength(6);
  });
});
