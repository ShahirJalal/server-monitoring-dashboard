import { filterApplications, toRequest } from './websites.component';
import { Application, Status } from '../../models/application';

const app = (name: string, status: Status, url: string | null = null): Application =>
  ({ id: name.length, name, description: '', port: 80, status, url });

describe('filterApplications', () => {

  const apps = [
    app('Portfolio', 'RUNNING', 'https://shahirjalal.com'),
    app('TaskFlow', 'DEGRADED', 'https://taskflow.shahirjalal.dev'),
    app('Bank', 'STOPPED', 'https://bank.shahirjalal.com'),
    app('Internal', 'UNKNOWN')
  ];

  it('puts problems first, then sorts by name', () => {
    expect(filterApplications(apps, 'ALL', 'ALL', '').map(a => a.name))
      .toEqual(['Bank', 'TaskFlow', 'Internal', 'Portfolio']);
  });

  it('"needs attention" means degraded or down', () => {
    expect(filterApplications(apps, 'ISSUES', 'ALL', '').map(a => a.name)).toEqual(['Bank', 'TaskFlow']);
  });

  it('filters by domain and search text', () => {
    expect(filterApplications(apps, 'ALL', 'shahirjalal.com', '').map(a => a.name)).toEqual(['Bank', 'Portfolio']);
    expect(filterApplications(apps, 'ALL', 'ALL', 'taskflow.shahir').map(a => a.name)).toEqual(['TaskFlow']);
  });
});

describe('toRequest', () => {
  it('defaults missing fields so a visibility toggle keeps the rest of the app intact', () => {
    const request = toRequest({ id: 1, name: 'x', description: '', port: 80, status: 'RUNNING', checkType: null });
    expect(request.checkType).toBe('TCP');
    expect(request.publicVisible).toBeFalse();
    expect(request.url).toBe('');
  });
});
