import {
  ChangeDetectionStrategy,
  Component,
  computed,
  DOCUMENT,
  inject,
  input,
  output,
  signal,
} from '@angular/core';
import type { EChartsCoreOption } from 'echarts/core';
import { MonthlyHistoryItem } from '../../core/movements/movement.models';
import { ThemeService } from '../../core/theme/theme.service';
import { escapeHtml, prefersReducedMotion, readThemeColor } from '../../core/utils/theme-colors';
import { EChartsHostComponent } from '../echarts-host/echarts-host.component';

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
  ariaLabel: string;
}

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

function formatCompactAxis(value: number): string {
  if (value === 0) return 'R$ 0';
  const abs = Math.abs(value);
  const sign = value < 0 ? '−' : '';
  if (abs >= 1000) {
    const k = abs / 1000;
    const formatted = Number.isInteger(k) ? String(k) : k.toFixed(1).replace('.', ',');
    return `${sign}R$ ${formatted}k`;
  }
  return `${sign}R$ ${Math.round(abs)}`;
}

@Component({
  selector: 'app-monthly-comparison-chart',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [EChartsHostComponent],
  templateUrl: './monthly-comparison-chart.component.html',
  styleUrl: './monthly-comparison-chart.component.scss',
})
export class MonthlyComparisonChartComponent {
  private readonly themeService = inject(ThemeService);
  private readonly document = inject(DOCUMENT);

  readonly items = input<MonthlyHistoryItem[]>([]);
  readonly selectedMonths = input<6 | 12>(12);
  readonly loading = input(false);
  readonly errorMessage = input('');

  readonly monthsChange = output<6 | 12>();
  readonly retryRequested = output<void>();

  readonly selectedKey = signal<string | null>(null);

  readonly hasData = computed(() =>
    this.items().some((item) => toCents(item.entradas) > 0 || toCents(item.saidas) > 0),
  );

  readonly bars = computed<ChartMonthBar[]>(() => {
    const list = this.items();
    if (list.length === 0) return [];

    return list.map((item) => {
      const monthIdx = Math.min(11, Math.max(0, item.mes - 1));
      const shortYear = String(item.ano).slice(-2);
      const shortLabel = `${SHORT_MONTHS[monthIdx]}/${shortYear}`;
      const fullLabel = `${FULL_MONTHS[monthIdx]} de ${item.ano}`;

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
        ariaLabel: `${shortLabel} — ${fullLabel}: Entradas ${entradasFormatted}, Saídas ${saidasFormatted}, Resultado ${resultadoFormatted}`,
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

  readonly chartOption = computed<EChartsCoreOption | null>(() => {
    const list = this.bars();
    if (list.length === 0 || !this.hasData()) return null;

    const isDark = this.themeService.isDark();
    const incomeColor = readThemeColor(
      this.document,
      '--chart-income',
      isDark ? '#42b88d' : '#2f8a68',
    );
    const expenseColor = readThemeColor(
      this.document,
      '--chart-expense',
      isDark ? '#eb8b6d' : '#c45b43',
    );
    const netColor = readThemeColor(this.document, '--chart-net', isDark ? '#ece6dc' : '#25243b');
    const gridColor = readThemeColor(this.document, '--chart-grid', isDark ? '#323044' : '#e3ddd3');
    const fgColor = readThemeColor(this.document, '--fg', isDark ? '#ede7dd' : '#25243b');
    const mutedColor = readThemeColor(this.document, '--fg-muted', isDark ? '#b4b1c5' : '#656275');
    const surfaceColor = readThemeColor(
      this.document,
      '--surface-elevated',
      isDark ? '#272536' : '#fffdf9',
    );
    const borderColor = readThemeColor(this.document, '--border', isDark ? '#3a384c' : '#ded8ce');

    const reducedMotion = prefersReducedMotion(this.document);

    return {
      animation: !reducedMotion,
      animationDuration: 260,
      color: [incomeColor, expenseColor, netColor],
      grid: {
        top: 16,
        right: 10,
        bottom: 26,
        left: 8,
        containLabel: true,
      },
      tooltip: {
        trigger: 'axis',
        confine: true,
        axisPointer: {
          type: 'shadow',
        },
        backgroundColor: surfaceColor,
        borderColor,
        borderWidth: 1,
        textStyle: {
          color: fgColor,
          fontSize: 12,
        },
        formatter: (params: unknown) => {
          const items = Array.isArray(params) ? params : [];
          const idx = typeof items[0]?.dataIndex === 'number' ? items[0].dataIndex : -1;
          const bar = idx >= 0 ? list[idx] : undefined;
          if (!bar) return '';
          return [
            `<div style="font-weight:700;margin-bottom:6px;">${escapeHtml(bar.fullLabel)}</div>`,
            `<div>Entradas: <strong>${escapeHtml(bar.entradasFormatted)}</strong></div>`,
            `<div>Saídas: <strong>${escapeHtml(bar.saidasFormatted)}</strong></div>`,
            `<div style="margin-top:4px;border-top:1px solid ${borderColor};padding-top:4px;">Resultado: <strong>${escapeHtml(bar.resultadoFormatted)}</strong></div>`,
          ].join('');
        },
      },
      xAxis: {
        type: 'category',
        data: list.map((bar) => bar.shortLabel),
        axisLine: { lineStyle: { color: gridColor } },
        axisTick: { show: false },
        axisLabel: {
          color: mutedColor,
          fontSize: 12,
          hideOverlap: true,
          interval: 'auto',
          margin: 10,
        },
      },
      yAxis: {
        type: 'value',
        splitNumber: 4,
        splitLine: {
          lineStyle: {
            color: gridColor,
            type: 'dashed',
          },
        },
        axisLabel: {
          color: mutedColor,
          fontSize: 12,
          formatter: (val: number) => formatCompactAxis(val),
        },
      },
      series: [
        {
          name: 'Entradas',
          type: 'bar',
          barMaxWidth: list.length <= 6 ? 22 : 14,
          barGap: '20%',
          itemStyle: {
            color: incomeColor,
            borderRadius: [4, 4, 0, 0],
          },
          data: list.map((bar) => bar.entradas),
        },
        {
          name: 'Saídas',
          type: 'bar',
          barMaxWidth: list.length <= 6 ? 22 : 14,
          itemStyle: {
            color: expenseColor,
            borderRadius: [4, 4, 0, 0],
          },
          data: list.map((bar) => bar.saidas),
        },
        {
          name: 'Resultado',
          type: 'line',
          smooth: 0.25,
          symbol: 'circle',
          symbolSize: 6,
          lineStyle: {
            color: netColor,
            width: 2,
            type: 'dashed',
          },
          itemStyle: {
            color: netColor,
          },
          data: list.map((bar) => bar.resultado),
        },
      ],
    };
  });

  selectPeriod(months: 6 | 12): void {
    if (this.selectedMonths() === months) return;
    this.selectedKey.set(null);
    this.monthsChange.emit(months);
  }

  selectBar(key: string): void {
    this.selectedKey.set(key);
  }

  selectBarByIndex(index: number): void {
    const target = this.bars()[index];
    if (target) {
      this.selectedKey.set(target.key);
    }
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
