import { domainOf, formatDuration, hostOf, humanize, iconColor, relativeTime } from './format';
import { Application } from '../models/application';

const app = (url: string | null): Application => ({ name: 'x', description: '', port: 1, status: 'RUNNING', url });

describe('format utils', () => {

  it('hostOf extracts the hostname and tolerates junk', () => {
    expect(hostOf('https://bank.shahirjalal.com/login')).toBe('bank.shahirjalal.com');
    expect(hostOf('not a url')).toBeNull();
    expect(hostOf(null)).toBeNull();
  });

  it('domainOf groups subdomains and flags apps without a URL', () => {
    expect(domainOf(app('https://bank.shahirjalal.com'))).toBe('shahirjalal.com');
    expect(domainOf(app('https://shahirjalal.store'))).toBe('shahirjalal.store');
    expect(domainOf(app(null))).toBe('No public URL');
  });

  it('iconColor is stable per name', () => {
    expect(iconColor('Portfolio')).toBe(iconColor('Portfolio'));
    expect(iconColor('Portfolio')).toMatch(/^#[0-9a-f]{6}$/);
  });

  it('formatDuration picks the two largest units', () => {
    expect(formatDuration(93_784)).toBe('1d 2h');
    expect(formatDuration(7_260)).toBe('2h 1m');
    expect(formatDuration(59)).toBe('59s');
    expect(formatDuration(null)).toBe('—');
  });

  it('humanize turns container names into app names', () => {
    expect(humanize('movie-recommender-frontend-1')).toBe('Movie Recommender');
    expect(humanize('jenkins')).toBe('Jenkins');
  });

  it('relativeTime counts back from now', () => {
    const now = Date.parse('2026-12-01T12:00:00Z');
    expect(relativeTime('2026-12-01T11:59:30Z', now)).toBe('30s ago');
    expect(relativeTime('2026-12-01T09:00:00Z', now)).toBe('3h ago');
    expect(relativeTime(null, now)).toBe('never');
  });
});
