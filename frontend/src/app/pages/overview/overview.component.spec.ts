import { computeStats } from './overview.component';
import { Application, Status, UptimeSummary } from '../../models/application';
import { StatusEvent } from '../../models/status-event';

const NOW = Date.parse('2026-12-01T12:00:00Z');
const app = (id: number, status: Status): Application => ({ id, name: 'a' + id, description: '', port: id, status });
const strip = (id: number, fill: Status | null, uptime: number | null): UptimeSummary =>
  ({ applicationId: id, uptimePercent7d: uptime, last24h: new Array(48).fill(fill) });
const event = (id: number, from: Status, to: Status, minutesAgo: number): StatusEvent => ({
  id: Math.random(), applicationId: id, applicationName: 'a' + id, oldStatus: from, newStatus: to,
  occurredAt: new Date(NOW - minutesAgo * 60_000).toISOString()
});

describe('computeStats', () => {

  it('counts statuses and averages uptime', () => {
    const stats = computeStats(
      [app(1, 'RUNNING'), app(2, 'DEGRADED'), app(3, 'STOPPED')],
      [strip(1, 'RUNNING', 100), strip(2, 'DEGRADED', 99), strip(3, 'STOPPED', null)],
      [], NOW);

    expect(stats.total).toBe(3);
    expect(stats.up).toBe(1);
    expect(stats.degraded).toBe(1);
    expect(stats.down).toBe(1);
    expect(stats.avgUptime).toBe(99.5);
    expect(stats.upSeries[0]).toBe(1);
    // Degraded still counts as up; stopped doesn't.
    expect(stats.uptimeSeries[0]).toBeCloseTo(66.67, 1);
  });

  it('counts moves into a bad state as incidents, but not first checks or old events', () => {
    const stats = computeStats([app(1, 'DEGRADED')], [strip(1, 'RUNNING', 100)], [
      event(1, 'RUNNING', 'DEGRADED', 10),   // incident, last bucket
      event(1, 'DEGRADED', 'STOPPED', 20),   // still the same incident
      event(1, 'UNKNOWN', 'STOPPED', 30),    // first check
      event(1, 'RUNNING', 'STOPPED', 25 * 60) // older than 24h
    ], NOW);

    expect(stats.incidents).toBe(1);
    expect(stats.incidentSeries[47]).toBe(1);
    expect(stats.ongoing).toBe(1);
  });

  it('ignores uptime for apps the caller can no longer see', () => {
    const stats = computeStats([app(1, 'RUNNING')], [strip(1, 'RUNNING', 100), strip(9, 'STOPPED', 0)], [], NOW);
    expect(stats.avgUptime).toBe(100);
  });
});
