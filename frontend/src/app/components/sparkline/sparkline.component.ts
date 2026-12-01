import { ChangeDetectionStrategy, Component, Input, OnChanges } from '@angular/core';

/**
 * Tiny trend line for a stat card. Decorative: the card's number and label carry
 * the meaning, so it's hidden from screen readers. Gaps (null) break the line.
 */
@Component({
  selector: 'app-sparkline',
  standalone: true,
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <svg class="spark" viewBox="0 0 200 34" preserveAspectRatio="none" aria-hidden="true">
      @if (area) { <path [attr.d]="area" [attr.fill]="color" opacity=".12"></path> }
      <path [attr.d]="line" fill="none" [attr.stroke]="color" stroke-width="2"
            vector-effect="non-scaling-stroke" stroke-linejoin="round"></path>
    </svg>
  `
})
export class SparklineComponent implements OnChanges {

  @Input() values: (number | null)[] = [];
  @Input() color = 'var(--series-1)';
  /** Fixed lower bound, e.g. 0 for counts; otherwise the smallest value. */
  @Input() min: number | null = null;

  line = '';
  area = '';

  ngOnChanges(): void {
    const known = this.values.filter((v): v is number => v != null);
    if (known.length === 0 || this.values.length < 2) {
      this.line = this.area = '';
      return;
    }
    const min = this.min ?? Math.min(...known);
    const max = Math.max(...known);
    const range = max - min || 1;
    const x = (i: number) => (i * 200) / (this.values.length - 1);
    const y = (v: number) => 31 - ((v - min) / range) * 28;

    let line = '';
    let pen = false;
    this.values.forEach((v, i) => {
      if (v == null) {
        pen = false;
        return;
      }
      line += `${pen ? 'L' : 'M'}${x(i).toFixed(1)} ${y(v).toFixed(1)} `;
      pen = true;
    });
    this.line = line.trim();

    // Only fill under an unbroken series; a filled area with gaps reads as zeroes.
    this.area = known.length === this.values.length ? `${this.line} L200 34 L0 34Z` : '';
  }
}
