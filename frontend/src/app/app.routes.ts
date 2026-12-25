import { Routes } from '@angular/router';
import { adminGuard, loginGuard } from './guards/admin.guard';
import { LoginComponent } from './components/login/login.component';
import { OverviewComponent } from './pages/overview/overview.component';
import { WebsitesComponent } from './pages/websites/websites.component';
import { ContainersComponent } from './pages/containers/containers.component';
import { SecurityComponent } from './pages/security/security.component';
import { EventsComponent } from './pages/events/events.component';
import { NotificationsComponent } from './pages/notifications/notifications.component';

export const routes: Routes = [
  { path: '', component: OverviewComponent, title: 'Overview · Server Monitor', data: { crumb: 'Overview' } },
  { path: 'websites', component: WebsitesComponent, title: 'Websites · Server Monitor', data: { crumb: 'Websites' } },
  {
    path: 'containers', component: ContainersComponent, canActivate: [adminGuard],
    title: 'Containers · Server Monitor', data: { crumb: 'Containers' }
  },
  {
    path: 'security', component: SecurityComponent, canActivate: [adminGuard],
    title: 'Security checks · Server Monitor', data: { crumb: 'Security checks' }
  },
  {
    path: 'events', component: EventsComponent, canActivate: [adminGuard],
    title: 'Events · Server Monitor', data: { crumb: 'Events' }
  },
  {
    path: 'notifications', component: NotificationsComponent, canActivate: [adminGuard],
    title: 'Notifications · Server Monitor', data: { crumb: 'Notifications' }
  },
  { path: 'login', component: LoginComponent, canActivate: [loginGuard], title: 'Log in · Server Monitor', data: { crumb: 'Log in' } },
  { path: '**', redirectTo: '' }
];
