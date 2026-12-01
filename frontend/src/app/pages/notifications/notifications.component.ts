import { Component, OnInit } from '@angular/core';
import { CommonModule } from '@angular/common';
import { catchError, of } from 'rxjs';
import { SystemService } from '../../services/system.service';
import { ToastService } from '../../services/toast.service';
import { IconComponent } from '../../components/icon/icon.component';

@Component({
  selector: 'app-notifications',
  standalone: true,
  imports: [CommonModule, IconComponent],
  template: `
    <div class="page-head">
      <div>
        <h1>Notifications</h1>
        <p>Where status changes are sent.</p>
      </div>
    </div>
    <div class="card" style="max-width: 640px">
      <div class="card-head">
        <div>
          <h2>ntfy push notifications</h2>
          <div class="sub">Phone alerts through ntfy.sh</div>
        </div>
        @switch (enabled) {
          @case (true) { <span class="pill RUNNING">On</span> }
          @case (false) { <span class="pill UNKNOWN">Off</span> }
        }
      </div>
      <div class="card-body">
        @if (enabled === false) {
          <p style="margin-top:0">Notifications are off. Set <code>NTFY_TOPIC</code> in the server's env file and redeploy.</p>
        }
        <div class="kv" style="margin-bottom:8px"><div class="k">You get a notification when</div></div>
        <ul class="history" style="margin-bottom:16px">
          <li><app-icon name="check" [size]="14"></app-icon> A website goes down or becomes degraded</li>
          <li><app-icon name="check" [size]="14"></app-icon> A website recovers</li>
          <li class="muted">Not for a website's first check after it's added</li>
        </ul>
        <button class="btn" (click)="sendTest()" [disabled]="!enabled || sending">{{ sending ? 'Sending…' : 'Send test notification' }}</button>
      </div>
    </div>
  `
})
export class NotificationsComponent implements OnInit {

  /** null until loaded. */
  enabled: boolean | null = null;
  sending = false;

  constructor(private systemService: SystemService, private toastService: ToastService) { }

  ngOnInit(): void {
    this.systemService.getAlertStatus().pipe(catchError(() => of(null))).subscribe(s => this.enabled = s?.enabled ?? null);
  }

  sendTest(): void {
    this.sending = true;
    this.systemService.sendTestAlert().subscribe({
      next: () => {
        this.sending = false;
        this.toastService.success('Test notification sent. Check your ntfy app.');
      },
      error: err => {
        this.sending = false;
        this.toastService.error(err?.error?.message ?? 'Could not send a test notification.');
      }
    });
  }
}
