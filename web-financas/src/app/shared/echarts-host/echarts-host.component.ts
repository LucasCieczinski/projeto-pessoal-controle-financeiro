import {
  afterNextRender,
  ChangeDetectionStrategy,
  Component,
  DestroyRef,
  effect,
  ElementRef,
  inject,
  input,
  output,
  viewChild,
} from '@angular/core';
import * as echarts from 'echarts/core';
import type { EChartsCoreOption, EChartsType } from 'echarts/core';
import { BarChart, LineChart, PieChart } from 'echarts/charts';
import { GridComponent, LegendComponent, TooltipComponent } from 'echarts/components';
import { SVGRenderer } from 'echarts/renderers';

echarts.use([
  BarChart,
  LineChart,
  PieChart,
  GridComponent,
  TooltipComponent,
  LegendComponent,
  SVGRenderer,
]);

@Component({
  selector: 'app-echarts-host',
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <div
      #canvasHost
      class="echarts-canvas"
      role="img"
      [attr.aria-label]="ariaLabel()"
      [style.height.px]="height()"
    ></div>
  `,
  styles: `
    :host {
      display: block;
      width: 100%;
    }

    .echarts-canvas {
      width: 100%;
    }
  `,
})
export class EChartsHostComponent {
  readonly option = input<EChartsCoreOption | null>(null);
  readonly height = input<number>(256);
  readonly ariaLabel = input<string>('Gráfico financeiro');
  readonly pointSelected = output<number>();

  private readonly canvasHost = viewChild<ElementRef<HTMLDivElement>>('canvasHost');
  private readonly destroyRef = inject(DestroyRef);

  private chart: EChartsType | null = null;
  private resizeObserver: ResizeObserver | null = null;
  private initialized = false;

  constructor() {
    afterNextRender(() => {
      this.initialized = true;
      this.setupObserver();
      this.syncChart();
    });

    effect(() => {
      this.option();
      this.height();
      if (this.initialized) {
        this.syncChart();
      }
    });

    this.destroyRef.onDestroy(() => {
      this.resizeObserver?.disconnect();
      this.resizeObserver = null;
      this.chart?.dispose();
      this.chart = null;
    });
  }

  private setupObserver(): void {
    const el = this.canvasHost()?.nativeElement;
    if (!el || typeof ResizeObserver === 'undefined') return;

    this.resizeObserver = new ResizeObserver(() => {
      if (el.clientWidth === 0 || el.clientHeight === 0) return;
      if (!this.chart) {
        this.syncChart();
        return;
      }
      this.chart.resize();
    });
    this.resizeObserver.observe(el);
  }

  private syncChart(): void {
    const el = this.canvasHost()?.nativeElement;
    const option = this.option();
    if (!el || !option) return;
    if (el.clientWidth === 0 || el.clientHeight === 0) return;

    if (!this.chart) {
      this.chart = echarts.init(el, undefined, { renderer: 'svg' });
      this.chart.on('click', (params: { dataIndex?: number }) => {
        if (typeof params.dataIndex === 'number' && params.dataIndex >= 0) {
          this.pointSelected.emit(params.dataIndex);
        }
      });
    }

    this.chart.setOption(option, { notMerge: true });
  }
}
