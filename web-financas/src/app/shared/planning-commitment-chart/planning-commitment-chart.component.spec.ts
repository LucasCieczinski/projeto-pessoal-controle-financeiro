import { TestBed } from '@angular/core/testing';
import { PlanningCommitmentChartComponent } from './planning-commitment-chart.component';

describe('PlanningCommitmentChartComponent', () => {
  it('exibe estado vazio quando não há rendas nem gastos ativos', async () => {
    await TestBed.configureTestingModule({
      imports: [PlanningCommitmentChartComponent],
    }).compileComponents();

    const fixture = TestBed.createComponent(PlanningCommitmentChartComponent);
    fixture.componentRef.setInput('incomes', [
      { id: 'i1', fonte: 'Bônus', valorBase: 500, ativo: false },
    ]);
    fixture.componentRef.setInput('expenses', []);
    fixture.detectChanges();

    const el = fixture.nativeElement as HTMLElement;
    expect(el.textContent).toContain('Ative ao menos uma renda ou gasto fixo');
    expect(el.querySelector('app-echarts-host')).toBeNull();
  });

  it('agrupa gastos ativos e margem livre em centavos inteiros no donut ECharts', async () => {
    await TestBed.configureTestingModule({
      imports: [PlanningCommitmentChartComponent],
    }).compileComponents();

    const fixture = TestBed.createComponent(PlanningCommitmentChartComponent);
    fixture.componentRef.setInput('incomes', [
      { id: 'i1', fonte: 'Salário', valorBase: 4000, ativo: true },
    ]);
    fixture.componentRef.setInput('expenses', [
      { id: 'e1', descricao: 'Aluguel', valor: 1200, diaVencimento: 5, ativo: true },
      { id: 'e2', descricao: 'Energia', valor: 200, diaVencimento: 10, ativo: true },
      { id: 'e3', descricao: 'Internet', valor: 120, diaVencimento: 15, ativo: true },
      { id: 'e4', descricao: 'Plano', valor: 80, diaVencimento: 20, ativo: true },
      { id: 'e5', descricao: 'Streaming', valor: 50, diaVencimento: 22, ativo: true },
      { id: 'e6', descricao: 'Inativo', valor: 999, diaVencimento: 25, ativo: false },
    ]);
    fixture.detectChanges();

    const el = fixture.nativeElement as HTMLElement;
    expect(el.querySelector('app-echarts-host')).toBeTruthy();
    expect(el.querySelector('.donut-center')?.textContent).toContain('41%');
    expect(el.textContent).toContain('Outros (1)');
    expect(el.textContent).toContain('Margem livre');
    expect(el.textContent).toContain('2.350,00');
    expect(el.querySelectorAll('table.sr-only tbody tr')).toHaveLength(6);

    const option = fixture.componentInstance.chartOption() as {
      series: Array<{ type: string; data: Array<{ name: string; value: number }> }>;
    };
    expect(option.series[0].type).toBe('pie');
    expect(option.series[0].data.at(-1)).toEqual({ name: 'Margem livre', value: 2350 });
  });

  it('destaca excesso sobre a renda quando os custos superam a receita prevista', async () => {
    await TestBed.configureTestingModule({
      imports: [PlanningCommitmentChartComponent],
    }).compileComponents();

    const fixture = TestBed.createComponent(PlanningCommitmentChartComponent);
    fixture.componentRef.setInput('incomes', [
      { id: 'i1', fonte: 'Salário', valorBase: 1000, ativo: true },
    ]);
    fixture.componentRef.setInput('expenses', [
      { id: 'e1', descricao: 'Aluguel', valor: 1250, diaVencimento: 5, ativo: true },
    ]);
    fixture.detectChanges();

    const el = fixture.nativeElement as HTMLElement;
    expect(el.querySelector('.donut-center strong')?.classList.contains('over')).toBe(true);
    expect(el.textContent).toContain('Excesso sobre renda');
    expect(el.textContent).toContain('250,00');
  });
});
