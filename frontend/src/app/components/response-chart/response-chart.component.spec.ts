import { TestBed } from '@angular/core/testing';
import { ResponseChartComponent, niceMax } from './response-chart.component';

describe('ResponseChartComponent', () => {

  it('niceMax rounds up to a readable axis maximum', () => {
    expect(niceMax(329)).toBe(500);
    expect(niceMax(180)).toBe(200);
    expect(niceMax(22)).toBe(25);
    expect(niceMax(10)).toBe(10);
  });

  it('breaks the line over empty buckets instead of drawing through zero', () => {
    const fixture = TestBed.createComponent(ResponseChartComponent);
    const chart = fixture.componentInstance;
    chart.buckets = [
      { start: '2026-12-01T10:00:00Z', p50: 10, p95: 20 },
      { start: '2026-12-01T10:30:00Z', p50: 12, p95: 25 },
      { start: '2026-12-01T11:00:00Z', p50: null, p95: null },
      { start: '2026-12-01T11:30:00Z', p50: 11, p95: 22 }
    ];
    chart.ngOnChanges();

    expect(chart.p50Path.match(/M/g)!.length).toBe(2);
    expect(chart.empty).toBeFalse();
  });

  it('reports empty when nothing has answered yet', () => {
    const chart = TestBed.createComponent(ResponseChartComponent).componentInstance;
    chart.buckets = [{ start: '2026-12-01T10:00:00Z', p50: null, p95: null }];
    chart.ngOnChanges();
    expect(chart.empty).toBeTrue();
  });
});
