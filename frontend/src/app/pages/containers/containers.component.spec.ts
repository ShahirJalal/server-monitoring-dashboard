import { groupContainers } from './containers.component';
import { DockerContainer } from '../../models/system';

const container = (name: string, project: string | null, image: string, ports: [string, number][], health: string | null = null): DockerContainer => ({
  id: name, name, image, state: 'running', status: 'Up 5 days' + (health ? ` (${health})` : ''), health, project,
  ports: ports.map(([ip, publicPort]) => ({ ip, publicPort, privatePort: publicPort }))
});

describe('groupContainers', () => {

  const containers = [
    container('flooring-frontend', 'flooring', 'flooring-frontend', [['0.0.0.0', 8088]], 'healthy'),
    container('flooring-postgres', 'flooring', 'postgres:16', [['0.0.0.0', 5434]], 'healthy'),
    container('jenkins', null, 'jenkins/jenkins', [['0.0.0.0', 8087]])
  ];

  it('groups by compose project, falling back to the container name', () => {
    const groups = groupContainers(containers, new Set());
    expect(groups.map(g => g.name)).toEqual(['flooring', 'jenkins']);
    expect(groups[0].containers.length).toBe(2);
    expect(groups[0].healthy).toBe(2);
    expect(groups[0].uptime).toBe('5 days');
  });

  it('flags databases published on all interfaces, and never offers them for tracking', () => {
    const flooring = groupContainers(containers, new Set())[0];
    expect(flooring.ports).toEqual([{ port: 5434, exposed: true }, { port: 8088, exposed: false }]);
    expect(flooring.untrackedPort).toBe(8088);
  });

  it('has nothing to track once the port is monitored', () => {
    const flooring = groupContainers(containers, new Set([8088]))[0];
    expect(flooring.untrackedPort).toBeNull();
  });
});
