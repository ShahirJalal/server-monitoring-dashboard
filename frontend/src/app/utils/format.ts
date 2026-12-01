import { Application, Status } from '../models/application';

/** "12s ago", "5m ago", "3h ago", "2d ago" -- or "never". */
export function relativeTime(iso: string | null | undefined, now: number = Date.now()): string {
  if (!iso) {
    return 'never';
  }
  const seconds = Math.max(0, Math.round((now - new Date(iso).getTime()) / 1000));
  if (seconds < 60) return `${seconds}s ago`;
  if (seconds < 3600) return `${Math.floor(seconds / 60)}m ago`;
  if (seconds < 86400) return `${Math.floor(seconds / 3600)}h ago`;
  return `${Math.floor(seconds / 86400)}d ago`;
}

export function formatBytes(bytes: number | null | undefined): string {
  if (bytes == null) {
    return 'unavailable';
  }
  const gb = bytes / (1024 * 1024 * 1024);
  if (gb >= 1) {
    return `${gb.toFixed(1)} GiB`;
  }
  return `${(bytes / (1024 * 1024)).toFixed(0)} MB`;
}

/** "Today 01:52", "Yesterday 22:40", or "Nov 29 09:02". */
export function eventTime(iso: string, now: Date = new Date()): string {
  const date = new Date(iso);
  const time = date.toLocaleTimeString([], { hour: '2-digit', minute: '2-digit', hour12: false });
  const startOfToday = new Date(now.getFullYear(), now.getMonth(), now.getDate()).getTime();
  if (date.getTime() >= startOfToday) return `Today ${time}`;
  if (date.getTime() >= startOfToday - 86_400_000) return `Yesterday ${time}`;
  return `${date.toLocaleDateString([], { month: 'short', day: 'numeric' })} ${time}`;
}

export const STATUS_LABEL: Record<Status, string> = {
  RUNNING: 'Operational',
  DEGRADED: 'Degraded',
  STOPPED: 'Down',
  UNKNOWN: 'Pending'
};

/** Worst first, so sorting by status surfaces problems. */
export const STATUS_RANK: Record<Status, number> = { STOPPED: 0, DEGRADED: 1, UNKNOWN: 2, RUNNING: 3 };

/** "https://bank.shahirjalal.com/x" -> "bank.shahirjalal.com"; null when there's no usable URL. */
export function hostOf(url: string | null | undefined): string | null {
  if (!url) return null;
  try {
    return new URL(url).hostname;
  } catch {
    return null;
  }
}

/** Registrable-ish domain for grouping: "bank.shahirjalal.com" -> "shahirjalal.com". */
export function domainOf(app: Application): string {
  const host = hostOf(app.url);
  return host ? host.split('.').slice(-2).join('.') : 'No public URL';
}

/** Fixed icon colours; an app keeps its colour as long as its name doesn't change. */
const ICON_COLORS = ['#2b59c3', '#7c3aed', '#0f766e', '#c2410c', '#be185d', '#4d7c0f', '#0369a1', '#a16207', '#6d28d9', '#047857'];

export function iconColor(name: string): string {
  let hash = 0;
  for (const char of name) {
    hash = (hash * 31 + char.charCodeAt(0)) >>> 0;
  }
  return ICON_COLORS[hash % ICON_COLORS.length];
}

export function checkLabel(app: Application): string {
  if (app.checkType !== 'HTTP') return 'TCP port';
  const codes = app.healthyStatusCodes ? ` → ${app.healthyStatusCodes}` : '';
  return `HTTP ${app.healthPath || '/'}${codes}`;
}

/** 93784 -> "1d 2h", 7260 -> "2h 1m", 59 -> "59s". */
export function formatDuration(seconds: number | null | undefined): string {
  if (seconds == null) return '—';
  const d = Math.floor(seconds / 86400);
  const h = Math.floor((seconds % 86400) / 3600);
  const m = Math.floor((seconds % 3600) / 60);
  if (d > 0) return `${d}d ${h}h`;
  if (h > 0) return `${h}h ${m}m`;
  if (m > 0) return `${m}m`;
  return `${Math.floor(seconds)}s`;
}

/** "movie-recommender-frontend-1" -> "Movie Recommender" */
export function humanize(containerName: string): string {
  const base = containerName
    .replace(/[-_]\d+$/, '')
    .replace(/[-_](frontend|web|ui|app|server)$/i, '');
  return base
    .split(/[-_]+/)
    .filter(Boolean)
    .map(word => word.charAt(0).toUpperCase() + word.slice(1))
    .join(' ');
}
