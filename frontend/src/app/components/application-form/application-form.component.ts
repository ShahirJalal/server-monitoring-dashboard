import { Component, EventEmitter, Input, Output } from '@angular/core';
import { CommonModule } from '@angular/common';
import { FormsModule } from '@angular/forms';
import { ApplicationRequest } from '../../models/application';

/**
 * Add/edit dialog. Built on Bootstrap's modal CSS only (no Bootstrap JS in this
 * app), so it's shown/hidden with *ngIf by the parent.
 */
@Component({
  selector: 'app-application-form',
  standalone: true,
  imports: [CommonModule, FormsModule],
  templateUrl: './application-form.component.html'
})
export class ApplicationFormComponent {

  @Input() title = 'Add application';
  @Input() submitLabel = 'Add application';
  @Input() saving = false;

  @Input()
  set value(value: ApplicationRequest) {
    // A port of 0 means "not chosen yet": show an empty field rather than "0".
    this.form = {
      ...value,
      port: value.port || null,
      healthPath: value.healthPath ?? '',
      healthyStatusCodes: value.healthyStatusCodes ?? ''
    };
  }

  @Output() save = new EventEmitter<ApplicationRequest>();
  @Output() cancel = new EventEmitter<void>();

  form: Omit<ApplicationRequest, 'port'> & { port: number | null } =
    { name: '', description: '', port: null, checkType: 'HTTP', healthPath: '/', healthyStatusCodes: '' };

  get pathError(): string | null {
    const path = this.form.healthPath?.trim() ?? '';
    if (this.form.checkType !== 'HTTP' || path === '') return null;
    if (!path.startsWith('/')) return 'Must start with /';
    if (/\s/.test(path)) return 'No spaces allowed';
    return null;
  }

  get codesError(): string | null {
    const codes = this.form.healthyStatusCodes?.trim() ?? '';
    if (this.form.checkType !== 'HTTP' || codes === '') return null;
    return /^[1-5]\d{2}(\s*,\s*[1-5]\d{2})*$/.test(codes) ? null : 'Use 3-digit codes separated by commas, e.g. 401,403';
  }

  get valid(): boolean {
    const port = Number(this.form.port ?? NaN);
    return this.form.name.trim() !== ''
      && Number.isInteger(port) && port >= 1 && port <= 65535
      && this.pathError === null
      && this.codesError === null;
  }

  submit(): void {
    if (!this.valid || this.saving) return;
    this.save.emit({
      ...this.form,
      name: this.form.name.trim(),
      port: Number(this.form.port),
      healthPath: this.form.checkType === 'HTTP' ? (this.form.healthPath?.trim() || '/') : '',
      healthyStatusCodes: this.form.checkType === 'HTTP' ? (this.form.healthyStatusCodes?.trim() ?? '') : ''
    });
  }
}
