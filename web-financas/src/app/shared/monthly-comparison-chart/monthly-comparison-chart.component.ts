import { CommonModule } from '@angular/common';
import { Component, computed, input, output, signal } from '@angular/core';
import { MonthlyHistoryItem } from '../../core/movements/movement.models';

export interface ChartMonthBar {
  key: string;
  ano: number;
  mes: number;
  shortLabel: string;
  fullLabel: string;
  entradas: number;
  saidas: number;
  resultado: number;
  entradasFormatted: string;
  saidasFormatted: string;
  resultadoFormatted: string;
  isPositiveResult: boolean;
  isNegativeResult: boolean;
  groupX: number;
  groupWidth: number;
  incomeX: number;
  incomeY: number;
  incomeHeight: number;
  expenseX: number;
  expenseY: number;
  expenseHeight: number;
  barWidth: number;
  labelX: number;
  ariaLabel: string;
}

const SVG_WIDTH = 640;
const SVG_HEIGHT = 220;
const PLOT_TOP = 16;
const PLOT_BOTTOM = 178;
const PLOT_HEIGHT = PLOT_BOTTOM - PLOT_TOP;
const PLOT_LEFT = 16;
const PLOT_RIGHT = SVG_WIDTH - 16;

const SHORT_MONTHS = [
  'jan',
  'fev',
  'mar',
  'abr',
  'mai',
  'jun',
  'jul',
  'ago',
  'set',
  'out',
  'nov',
  'dez',
];

const FULL_MONTHS = [
  'Janeiro',
  'Fevereiro',
  'Março',
  'Abril',
  'Maio',
  'Junho',
  'Julho',
  'Agosto',
  'Setembro',
  'Outubro',
  'Novembro',
  'Dezembro',
];

function toCents(value: number): number {
  return Number.isFinite(value) ? Math.max(0, Math.round(value * 100)) : 0;
}

function formatCurrency(value: number): string {
  return new Intl.NumberFormat('pt-BR', { style: 'currency', currency: 'BRL' }).format(value);
}

function formatSignedCurrency(value: number): string {
  const sign = value > 0 ? '+ ' : value < 0 ? '− ' : '';
  return sign + formatCurrency(Math.abs(value));
}

@Component({
  selector: 'app-monthly-comparison-chart',
  imports: [CommonModule],
  templateUrl: './monthly-comparison-chart.component.html',
  styleUrl: './monthly-comparison-chart.component.scss',
})
export class MonthlyComparisonChartComponent {
  readonly items = input<MonthlyHistoryItem[]>([]);
  readonly selectedMonths = input<6 | 12>(12);
  readonly loading = input(false);
  readonly errorMessage = input('');

  readonly monthsChange = output<6 | 12>();
  readonly retryRequested = output<void>();

  readonly selectedKey = signal<string | null>(null);
  readonly svgWidth = SVG_WIDTH;
  readonly svgHeight = SVG_HEIGHT;
  readonly baselineY = PLOT_BOTTOM;
  readonly gridLines = [PLOT_TOP, PLOT_TOP + Math.round(PLOT_HEIGHT / 2), PLOT_BOTTOM];

  readonly hasData = computed(() =>
    this.items().some((item) => toCents(item.entradas) > 0 || toCents(item.saidas) > 0),
  );

  readonly bars = computed<ChartMonthBar[]>(() => {
    const list = this.items();
    if (list.length === 0) return [];

    const maxCents = Math.max(
      1,
      ...list.map((item) => Math.max(toCents(item.entradas), toCents(item.saidas))),
    );
    const plotWidth = PLOT_RIGHT - PLOT_LEFT;
    const slotWidth = plotWidth / list.length;
    const barWidth = Math.max(6, Math.min(20, Math.floor((slotWidth - 8) / 2)));
    const pairGap = 3;
    const pairWidth = barWidth * 2 + pairGap;

    return list.map((item, idx) => {
      const monthIdx = Math.min(11, Math.max(0, item.mes - 1));
      const shortYear = String(item.ano).slice(-2);
      const shortLabel = `${SHORT_MONTHS[monthIdx]}/${shortYear}`;
      const fullLabel = `${FULL_MONTHS[monthIdx]} de ${item.ano}`;

      const incomeCents = toCents(item.entradas);
      const expenseCents = toCents(item.saidas);

      const rawIncomeH = Math.round((incomeCents / maxCents) * PLOT_HEIGHT);
      const rawExpenseH = Math.round((expenseCents / maxCents) * PLOT_HEIGHT);
      const incomeHeight = incomeCents > 0 ? Math.max(3, rawIncomeH) : 0;
      const expenseHeight = expenseCents > 0 ? Math.max(3, rawExpenseH) : 0;

      const groupX = Number((PLOT_LEFT + idx * slotWidth).toFixed(2));
      const startX = Number((groupX + (slotWidth - pairWidth) / 2).toFixed(2));
      const incomeX = startX;
      const expenseX = Number((startX + barWidth + pairGap).toFixed(2));
      const incomeY = PLOT_BOTTOM - incomeHeight;
      const expenseY = PLOT_BOTTOM - expenseHeight;
      const labelX = Number((groupX + slotWidth / 2).toFixed(2));

      const entradasFormatted = formatCurrency(item.entradas);
      const saidasFormatted = formatCurrency(item.saidas);
      const resultadoFormatted = formatSignedCurrency(item.resultado);

      return {
        key: `${item.ano}-${String(item.mes).padStart(2, '0')}`,
        ano: item.ano,
        mes: item.mes,
        shortLabel,
        fullLabel,
        entradas: item.entradas,
        saidas: item.saidas,
        resultado: item.resultado,
        entradasFormatted,
        saidasFormatted,
        resultadoFormatted,
        isPositiveResult: item.resultado > 0,
        isNegativeResult: item.resultado < 0,
        groupX,
        groupWidth: Number(slotWidth.toFixed(2)),
        incomeX,
        incomeY,
        incomeHeight,
        expenseX,
        expenseY,
        expenseHeight,
        barWidth,
        labelX,
        ariaLabel: `${fullLabel}: Entradas ${entradasFormatted}, Saídas ${saidasFormatted}, Resultado ${resultadoFormatted}`,
      };
    });
  });

  readonly activeBar = computed<ChartMonthBar | null>(() => {
    const list = this.bars();
    if (list.length === 0) return null;
    const key = this.selectedKey();
    if (key) {
      const found = list.find((bar) => bar.key === key);
      if (found) return found;
    }
    return list[list.length - 1];
  });

  selectPeriod(months: 6 | 12): void {
    if (this.selectedMonths() === months) return;
    this.selectedKey.set(null);
    this.monthsChange.emit(months);
  }

  selectBar(key: string): void {
    this.selectedKey.set(key);
  }

  onBarKeydown(event: KeyboardEvent, key: string): void {
    if (event.key === 'Enter' || event.key === ' ') {
      event.preventDefault();
      this.selectBar(key);
    }
  }

  requestRetry(): void {
    this.retryRequested.emit();
  }
}
