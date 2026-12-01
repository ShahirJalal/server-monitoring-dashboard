import { Injectable } from '@angular/core';

export type Theme = 'light' | 'dark';

/**
 * Light/dark toggle. With no saved choice the CSS follows the OS setting
 * (prefers-color-scheme); a click pins the opposite of what's showing.
 */
@Injectable({ providedIn: 'root' })
export class ThemeService {

  private static readonly KEY = 'theme';

  init(): void {
    const saved = this.read();
    if (saved) {
      document.documentElement.dataset['theme'] = saved;
    }
  }

  get current(): Theme {
    const pinned = document.documentElement.dataset['theme'];
    if (pinned === 'light' || pinned === 'dark') return pinned;
    return window.matchMedia?.('(prefers-color-scheme: dark)').matches ? 'dark' : 'light';
  }

  toggle(): void {
    const next: Theme = this.current === 'dark' ? 'light' : 'dark';
    document.documentElement.dataset['theme'] = next;
    try {
      localStorage.setItem(ThemeService.KEY, next);
    } catch {
      // Storage blocked (private mode): the choice just won't survive a reload.
    }
  }

  private read(): Theme | null {
    try {
      const value = localStorage.getItem(ThemeService.KEY);
      return value === 'light' || value === 'dark' ? value : null;
    } catch {
      return null;
    }
  }
}
