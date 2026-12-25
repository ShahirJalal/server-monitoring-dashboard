import { Injectable } from '@angular/core';

export interface RuntimeConfig {
  /** True on the public deployment: no login, no admin pages. */
  publicMode: boolean;
}

/**
 * Settings read from /config.json at startup instead of baked into the build, so
 * the same build serves both the admin dashboard and the public status page --
 * the public image just ships a different config.json.
 */
@Injectable({
  providedIn: 'root'
})
export class ConfigService {

  private config: RuntimeConfig = { publicMode: false };

  get publicMode(): boolean {
    return this.config.publicMode;
  }

  /** Never fails: a missing or broken file just means the defaults. */
  async load(): Promise<void> {
    try {
      const response = await fetch('/config.json', { cache: 'no-store' });
      if (response.ok) {
        const data = await response.json();
        this.config = { publicMode: data?.publicMode === true };
      }
    } catch {
      // Keep the defaults.
    }
  }
}
