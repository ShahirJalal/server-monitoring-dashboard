import {
  AfterViewInit, ChangeDetectionStrategy, ChangeDetectorRef, Component, ElementRef, Input, NgZone, OnChanges, OnDestroy
} from '@angular/core';
import { CommonModule } from '@angular/common';
import { ResponseBucket, ResponseRange } from '../../models/application';

const HEIGHT = 280;
const PAD = { left: 40, right: 8, top: 10, bottom: 24 };

interface Tick { y: number; label: string; }
interface XLabel { x: number; label: string; anchor: string; }

/**
 * p50 and p95 response time across visible apps. Drawn in real pixels (measured
 * with a ResizeObserver) so axis text never stretches. One y-axis, two series,
 * legend in the card header, crosshair + tooltip on hover.
 */
@Component({
  selector: 'app-response-chart',
  standalone: true,
  imports: [CommonModule],
  changeDetection: ChangeDetectionStrategy.OnPush,
  styles: `:host { display: block; }`,
  template: `
    <div class="chart-wrap" (mousemove)="hover($event)" (mouseleave)="hoverIndex = null">
      <svg class="chart" [attr.height]="height" [attr.viewBox]="'0 0 ' + width + ' ' + height"
           role="img" [attr.aria-label]="ariaLabel">
        @for (tick of ticks; track tick.label) {
          <line class="grid-line" [attr.x1]="pad.left" [attr.x2]="width - pad.right" [attr.y1]="tick.y" [attr.y2]="tick.y"></line>
          <text class="axis" [attr.x]="pad.left - 8" [attr.y]="tick.y + 4" text-anchor="end">{{ tick.label }}</text>
        }
        @for (label of xLabels; track label.label) {
          <text class="axis" [attr.x]="label.x" [attr.y]="height - 6" [attr.text-anchor]="label.anchor">{{ label.label }}</text>
        }
        <path [attr.d]="p50Area" fill="var(--series-1)" opacity=".08"></path>
        <path [attr.d]="p95Path" fill="none" stroke="var(--series-2)" stroke-width="2" stroke-linejoin="round"></path>
        <path [attr.d]="p50Path" fill="none" stroke="var(--series-1)" stroke-width="2" stroke-linejoin="round"></path>
        @if (hoverIndex !== null) {
          <line class="cross" [attr.x1]="xOf(hoverIndex)" [attr.x2]="xOf(hoverIndex)" [attr.y1]="pad.top" [attr.y2]="height - pad.bottom"></line>
          @if (buckets[hoverIndex].p95 !== null) {
            <circle [attr.cx]="xOf(hoverIndex)" [attr.cy]="yOf(buckets[hoverIndex].p95!)" r="4" fill="var(--series-2)" stroke="var(--surface)" stroke-width="2"></circle>
          }
          @if (buckets[hoverIndex].p50 !== null) {
            <circle [attr.cx]="xOf(hoverIndex)" [attr.cy]="yOf(buckets[hoverIndex].p50!)" r="4" fill="var(--series-1)" stroke="var(--surface)" stroke-width="2"></circle>
          }
        }
      </svg>
      @if (hoverIndex !== null) {
        <div class="chart-tip" [style.left.px]="tipLeft" [style.--tip-shift]="tipFlip ? 'calc(-100% - 24px)' : '0px'">
          <div class="muted">{{ bucketLabel(hoverIndex) }}</div>
          @if (buckets[hoverIndex].p50 === null) {
            <div>No responses</div>
          } @else {
            <div class="row-v"><span class="swatch" style="background: var(--series-1)"></span>p50 <b>{{ buckets[hoverIndex].p50 }} ms</b></div>
            <div class="row-v"><span class="swatch" style="background: var(--series-2)"></span>p95 <b>{{ buckets[hoverIndex].p95 }} ms</b></div>
          }
        </div>
      }
      @if (empty) {
        <div class="empty" style="position:absolute; inset:0; display:grid; place-items:center">
          No response times recorded yet. They build up as checks run.
        </div>
      }
    </div>
  `
})
export class ResponseChartComponent implements OnChanges, AfterViewInit, OnDestroy {

  @Input() buckets: ResponseBucket[] = [];
  @Input() range: ResponseRange = '24h';

  readonly pad = PAD;
  readonly height = HEIGHT;
  width = 600;

  ticks: Tick[] = [];
  xLabels: XLabel[] = [];
  p50Path = '';
  p95Path = '';
  p50Area = '';
  empty = true;
  hoverIndex: number | null = null;
  tipLeft = 0;
  tipFlip = false;

  private max = 100;
  private observer?: ResizeObserver;

  constructor(private host: ElementRef<HTMLElement>, private cdr: ChangeDetectorRef, private zone: NgZone) { }

  ngAfterViewInit(): void {
    if (typeof ResizeObserver === 'undefined') return;
    this.observer = new ResizeObserver(entries => {
      const width = Math.round(entries[0].contentRect.width);
      if (width > 0 && width !== this.width) {
        this.zone.run(() => {
          this.width = width;
          this.build();
          this.cdr.markForCheck();
        });
      }
    });
    this.observer.observe(this.host.nativeElement);
  }

  ngOnChanges(): void {
    this.build();
  }

  ngOnDestroy(): void {
    this.observer?.disconnect();
  }

  get ariaLabel(): string {
    const p95s = this.buckets.map(b => b.p95).filter((v): v is number => v !== null);
    if (p95s.length === 0) return 'Response time chart: no data yet';
    return `Response time over the last ${this.range}: p95 ranges from ${Math.min(...p95s)} to ${Math.max(...p95s)} ms`;
  }

  xOf(index: number): number {
    const span = this.width - PAD.left - PAD.right;
    return PAD.left + (this.buckets.length <= 1 ? 0 : (index * span) / (this.buckets.length - 1));
  }

  yOf(value: number): number {
    return PAD.top + (HEIGHT - PAD.top - PAD.bottom) * (1 - Math.min(value, this.max) / this.max);
  }

  hover(event: MouseEvent): void {
    if (this.empty || this.buckets.length === 0) return;
    const rect = (event.currentTarget as HTMLElement).getBoundingClientRect();
    const x = event.clientX - rect.left;
    const span = this.width - PAD.left - PAD.right;
    const index = Math.round(((x - PAD.left) / span) * (this.buckets.length - 1));
    this.hoverIndex = Math.max(0, Math.min(this.buckets.length - 1, index));
    // Keep the tooltip on the chart: flip it to the left of the crosshair past the middle.
    this.tipLeft = this.xOf(this.hoverIndex) + 12;
    this.tipFlip = this.tipLeft > this.width / 2;
  }

  bucketLabel(index: number): string {
    const date = new Date(this.buckets[index].start);
    const opts: Intl.DateTimeFormatOptions = this.range === '7d'
      ? { weekday: 'short', hour: '2-digit', minute: '2-digit', hour12: false }
      : { hour: '2-digit', minute: '2-digit', hour12: false };
    return date.toLocaleString([], opts);
  }

  private build(): void {
    const p95s = this.buckets.map(b => b.p95).filter((v): v is number => v !== null);
    this.empty = p95s.length === 0;
    this.max = niceMax(Math.max(10, ...p95s));
    const step = this.max / 4;
    this.ticks = [0, 1, 2, 3, 4].map(i => ({ y: this.yOf(i * step), label: String(Math.round(i * step)) }));

    const labels = X_LABELS[this.range];
    const n = this.buckets.length;
    this.xLabels = n < 2 ? [] : labels.map(([label, fraction], i) => ({
      x: this.xOf(fraction * (n - 1)),
      label,
      anchor: i === 0 ? 'start' : i === labels.length - 1 ? 'end' : 'middle'
    }));

    this.p50Path = this.path(b => b.p50);
    this.p95Path = this.path(b => b.p95);
    this.p50Area = this.area(b => b.p50);
  }

  /** A line that lifts the pen over empty buckets instead of drawing through zero. */
  private path(pick: (b: ResponseBucket) => number | null): string {
    let d = '';
    let pen = false;
    this.buckets.forEach((bucket, i) => {
      const value = pick(bucket);
      if (value === null) {
        pen = false;
        return;
      }
      d += `${pen ? 'L' : 'M'}${this.xOf(i).toFixed(1)} ${this.yOf(value).toFixed(1)} `;
      pen = true;
    });
    return d.trim();
  }

  /** Filled area under each unbroken run of the series. */
  private area(pick: (b: ResponseBucket) => number | null): string {
    const base = this.yOf(0).toFixed(1);
    let d = '';
    let run: number[] = [];
    const flush = () => {
      if (run.length > 1) {
        d += `M${this.xOf(run[0]).toFixed(1)} ${base} `
          + run.map(i => `L${this.xOf(i).toFixed(1)} ${this.yOf(pick(this.buckets[i])!).toFixed(1)}`).join(' ')
          + ` L${this.xOf(run[run.length - 1]).toFixed(1)} ${base}Z `;
      }
      run = [];
    };
    this.buckets.forEach((bucket, i) => pick(bucket) === null ? flush() : run.push(i));
    flush();
    return d.trim();
  }
}

/** Axis labels and where they sit, as a fraction of the range. */
const X_LABELS: Record<ResponseRange, [string, number][]> = {
  '1h': [['60m ago', 0], ['45m', .25], ['30m', .5], ['15m', .75], ['now', 1]],
  '24h': [['24h ago', 0], ['18h', .25], ['12h', .5], ['6h', .75], ['now', 1]],
  '7d': [['7d ago', 0], ['5d', 2 / 7], ['3d', 4 / 7], ['1d', 6 / 7], ['now', 1]]
};

/** Rounds an axis maximum up to 1, 2, 2.5 or 5 times a power of ten, so ticks are round numbers. */
export function niceMax(value: number): number {
  const magnitude = Math.pow(10, Math.floor(Math.log10(value)));
  for (const step of [1, 2, 2.5, 5, 10]) {
    if (step * magnitude >= value) return step * magnitude;
  }
  return 10 * magnitude;
}
