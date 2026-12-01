export interface HostMetrics {
  cpuUsagePercent: number | null;
  memoryUsedBytes: number | null;
  memoryTotalBytes: number | null;
  diskUsedBytes: number | null;
  diskTotalBytes: number | null;
  uptimeSeconds: number | null;
}

export interface PortBinding {
  ip: string;
  publicPort: number;
  privatePort: number;
}

export interface DockerContainer {
  id: string;
  name: string;
  image: string;
  state: string;
  status: string;
  /** 'healthy' | 'unhealthy' | 'starting', or null with no healthcheck defined. */
  health?: string | null;
  ports?: PortBinding[];
  /** Docker Compose project, or null for a standalone container. */
  project?: string | null;
}

export interface DockerUsage {
  buildCacheBytes: number | null;
  buildCacheReclaimableBytes: number | null;
}

export type CheckSeverity = 'BAD' | 'WARN' | 'OK';

export interface ServerCheck {
  key: string;
  severity: CheckSeverity;
  title: string;
  detail: string;
}

export interface AlertStatus {
  enabled: boolean;
}
