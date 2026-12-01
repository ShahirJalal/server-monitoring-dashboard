import { ChangeDetectionStrategy, Component, Input } from '@angular/core';
import { iconColor } from '../../utils/format';

/** Coloured initial standing in for a site's favicon (fetching real ones would break the CSP). */
@Component({
  selector: 'app-avatar',
  standalone: true,
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `<span class="app-icon" [class.sm]="small" [style.background]="color" aria-hidden="true">{{ initial }}</span>`
})
export class AppAvatarComponent {
  @Input({ required: true }) name!: string;
  @Input() small = false;

  get initial(): string {
    return this.name.trim().charAt(0).toUpperCase() || '?';
  }

  get color(): string {
    return iconColor(this.name);
  }
}
