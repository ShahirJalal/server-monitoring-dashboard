import { Status } from './application';

export interface StatusEvent {
  id: number;
  applicationId: number;
  applicationName: string;
  oldStatus: Status;
  newStatus: Status;
  occurredAt: string;
  /** What the check saw, e.g. "HTTP 503 in 2410ms". Null on older events. */
  detail?: string | null;
}
