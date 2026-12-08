import {
  ChangeDetectionStrategy,
  Component,
  computed,
  DOCUMENT,
  inject,
  input,
} from '@angular/core';
import type { EChartsCoreOption } from 'echarts/core';
import { Income, RecurringExpense } from '../../core/planning/planning.models';
import { ThemeService } from '../../core/theme/theme.service';
import { formatMoney, toCents } from '../../core/utils/money';
import { escapeHtml, prefersReducedMotion, readThemeColor } from '../../core/utils/theme-colors';
import { EChartsHostComponent } from '../echarts-host/echarts-host.component';

export interface CommitmentSlice {
  name: string;
  cents: number;
  amountFormatted: string;
  percent: number;
  kind: 'expense' | 'margin' | 'excess';
  colorToken: string;
}

@Component({
  selector: 'app-planning-commitment-chart',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [EChartsHostComponent],
  templateUrl: './planning-commitment-chart.component.html',
  styleUrl: './planning-commitment-chart.component.scss',
})
export class PlanningCommitmentChartComponent {
  private readonly themeService = inject(ThemeService);
  private readonly document = inject(DOCUMENT);

  readonly incomes = input<Income[]>([]);
  readonly expenses = input<RecurringExpense[]>([]);

  readonly activeIncomesCents = computed(() =>
    this.incomes()
      .filter((item) => item.ativo)
      .reduce((sum, item) => sum + toCents(item.valorBase), 0),
  );

  readonly activeExpensesCents = computed(() =>
    this.expenses()
      .filter((item) => item.ativo)
      .reduce((sum, item) => sum + toCents(item.valor), 0),
  );

  readonly freeMarginCents = computed(() => this.activeIncomesCents() - this.activeExpensesCents());

  readonly commitmentPercent = computed(() => {
    const incomesCents = this.activeIncomesCents();
    const expensesCents = this.activeExpensesCents();
    if (incomesCents <= 0) {
      return expensesCents > 0 ? 100 : 0;
    }
    return Math.round((expensesCents / incomesCents) * 100);
  });

  readonly hasChartData = computed(
    () => this.activeIncomesCents() > 0 || this.activeExpensesCents() > 0,
  );

  readonly slices = computed<CommitmentSlice[]>(() => {
    const incomesCents = this.activeIncomesCents();
    const activeExpenses = this.expenses()
      .filter((item) => item.ativo && toCents(item.valor) > 0)
      .map((item) => ({
        name: item.descricao,
        cents: toCents(item.valor),
      }))
      .sort((a, b) => b.cents - a.cents);

    const totalExpensesCents = activeExpenses.reduce((sum, item) => sum + item.cents, 0);
    const denominator = Math.max(1, incomesCents, totalExpensesCents);

    const expensePalette = [
      '--accent',
      '--chart-expense',
      '--warning-fg',
      '--info-fg',
      '--fg-muted',
    ];

    const grouped: CommitmentSlice[] = [];
    const top = activeExpenses.slice(0, 4);
    const rest = activeExpenses.slice(4);

    top.forEach((item, index) => {
      grouped.push({
        name: item.name,
        cents: item.cents,
        amountFormatted: formatMoney(item.cents / 100),
        percent: Math.round((item.cents / denominator) * 100),
        kind: 'expense',
        colorToken: expensePalette[index] ?? '--chart-expense',
      });
    });

    if (rest.length > 0) {
      const restCents = rest.reduce((sum, item) => sum + item.cents, 0);
      grouped.push({
        name: `Outros (${rest.length})`,
        cents: restCents,
        amountFormatted: formatMoney(restCents / 100),
        percent: Math.round((restCents / denominator) * 100),
        kind: 'expense',
        colorToken: '--fg-muted',
      });
    }

    const freeCents = incomesCents - totalExpensesCents;
    if (freeCents > 0) {
      grouped.push({
        name: 'Margem livre',
        cents: freeCents,
        amountFormatted: formatMoney(freeCents / 100),
        percent: Math.round((freeCents / denominator) * 100),
        kind: 'margin',
        colorToken: '--chart-income',
      });
    } else if (freeCents < 0) {
      grouped.push({
        name: 'Excesso sobre renda',
        cents: Math.abs(freeCents),
        amountFormatted: formatMoney(Math.abs(freeCents) / 100),
        percent: Math.round((Math.abs(freeCents) / denominator) * 100),
        kind: 'excess',
        colorToken: '--danger-fg',
      });
    }

    return grouped;
  });

  readonly chartOption = computed<EChartsCoreOption | null>(() => {
    const sliceList = this.slices();
    if (!this.hasChartData() || sliceList.length === 0) return null;

    const isDark = this.themeService.isDark();
    const fgColor = readThemeColor(this.document, '--fg', isDark ? '#ede7dd' : '#25243b');
    const surfaceColor = readThemeColor(
      this.document,
      '--surface-elevated',
      isDark ? '#272536' : '#fffdf9',
    );
    const borderColor = readThemeColor(this.document, '--border', isDark ? '#3a384c' : '#ded8ce');
    const reducedMotion = prefersReducedMotion(this.document);

    const resolvedColors = sliceList.map((slice) =>
      readThemeColor(this.document, slice.colorToken, isDark ? '#e68c70' : '#b65542'),
    );

    return {
      animation: !reducedMotion,
      animationDuration: 240,
      color: resolvedColors,
      tooltip: {
        trigger: 'item',
        confine: true,
        backgroundColor: surfaceColor,
        borderColor,
        borderWidth: 1,
        textStyle: {
          color: fgColor,
          fontSize: 12,
        },
        formatter: (params: unknown) => {
          const idx =
            typeof params === 'object' &&
            params !== null &&
            'dataIndex' in params &&
            typeof (params as { dataIndex?: number }).dataIndex === 'number'
              ? (params as { dataIndex: number }).dataIndex
              : -1;
          const slice = idx >= 0 ? sliceList[idx] : undefined;
          if (!slice) return '';
          return `<div><strong>${escapeHtml(slice.name)}</strong><br/>${escapeHtml(slice.amountFormatted)} (${slice.percent}%)</div>`;
        },
      },
      series: [
        {
          name: 'Distribuição da renda ativa',
          type: 'pie',
          radius: ['60%', '84%'],
          center: ['50%', '50%'],
          padAngle: 2,
          avoidLabelOverlap: true,
          label: { show: false },
          itemStyle: {
            borderRadius: 4,
          },
          data: sliceList.map((slice) => ({
            name: slice.name,
            value: slice.cents / 100,
          })),
        },
      ],
    };
  });
}
