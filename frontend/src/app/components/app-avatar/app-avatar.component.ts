import { ChangeDetectionStrategy, Component, Input, OnChanges } from '@angular/core';
import { iconColor } from '../../utils/format';
import { environment } from '../../../environments/environment';

/**
 * The site's favicon on a light tile, or a coloured initial when it has none.
 * The backend fetches and caches favicons (the CSP only allows images from this
 * origin); a 404 from it -- no URL, no icon, or Angular's stock icon -- shows the initial.
 */
@Component({
  selector: 'app-avatar',
  standalone: true,
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    @if (src && !failed) {
      <span class="app-icon fav" [class.sm]="small" aria-hidden="true">
        <img [src]="src" alt="" (error)="failed = true">
      </span>
    } @else {
      <span class="app-icon" [class.sm]="small" [style.background]="color" aria-hidden="true">{{ initial }}</span>
    }
  `
})
export class AppAvatarComponent implements OnChanges {
  @Input({ required: true }) name!: string;
  @Input() small = false;
  /** With both set, the favicon is tried first. */
  @Input() appId?: number | null;
  @Input() url?: string | null;

  src: string | null = null;
  failed = false;

  ngOnChanges(): void {
    // The URL goes in the query so a changed URL isn't served the old cached icon.
    const next = this.appId != null && this.url
      ? `${environment.apiUrl}/applications/${this.appId}/favicon?u=${encodeURIComponent(this.url)}`
      : null;
    if (next !== this.src) {
      this.src = next;
      this.failed = false;
    }
  }

  get initial(): string {
    return this.name.trim().charAt(0).toUpperCase() || '?';
  }

  get color(): string {
    return iconColor(this.name);
  }
}
