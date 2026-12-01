export type Status = 'RUNNING' | 'DEGRADED' | 'STOPPED' | 'UNKNOWN';

export type CheckType = 'TCP' | 'HTTP';

export interface Application {
  id?: number;
  name: string;
  description: string;
  /** Public link, e.g. "https://bank.shahirjalal.com". */
  url?: string | null;
  /** Shown to visitors who aren't logged in. Null on older rows = private. */
  publicVisible?: boolean | null;
  port: number;
  status: Status;
  /** Null on rows created before check types existed; treated as TCP. */
  checkType?: CheckType | null;
  healthPath?: string | null;
  /** Comma-separated codes that count as healthy, e.g. "401". Null = any 2xx/3xx. */
  healthyStatusCodes?: string | null;
  lastResponseMs?: number | null;
  lastCheckedAt?: string | null;
  lastStatusChangeAt?: string | null;
}

/** Body for create/update. Status is left out: the health check owns it. */
export interface ApplicationRequest {
  name: string;
  description: string;
  url: string;
  publicVisible: boolean;
  port: number;
  checkType: CheckType;
  healthPath: string;
  healthyStatusCodes: string;
}

export interface UptimeSummary {
  applicationId: number;
  /** Null until there is some history. */
  uptimePercent7d: number | null;
  /** 48 half-hour buckets, oldest first; null = no data. */
  last24h: (Status | null)[];
}

export interface ResponseBucket {
  start: string;
  /** Null when no check answered in this bucket. */
  p50: number | null;
  p95: number | null;
}

export type ResponseRange = '1h' | '24h' | '7d';

export interface ResponseTimes {
  range: ResponseRange;
  bucketSeconds: number;
  buckets: ResponseBucket[];
  /** Per-app p95 over the whole range, slowest first. */
  slowest: { applicationId: number; p95: number }[];
}
