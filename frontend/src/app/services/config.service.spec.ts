import { ConfigService } from './config.service';

describe('ConfigService', () => {

  let service: ConfigService;

  beforeEach(() => {
    service = new ConfigService();
  });

  it('defaults to admin mode', () => {
    expect(service.publicMode).toBeFalse();
  });

  it('reads publicMode from config.json', async () => {
    spyOn(window, 'fetch').and.resolveTo(new Response('{"publicMode": true}'));
    await service.load();
    expect(service.publicMode).toBeTrue();
  });

  it('only treats a real true as public mode', async () => {
    spyOn(window, 'fetch').and.resolveTo(new Response('{"publicMode": "yes"}'));
    await service.load();
    expect(service.publicMode).toBeFalse();
  });

  it('keeps the defaults when the file is missing or broken', async () => {
    const fetchSpy = spyOn(window, 'fetch').and.resolveTo(new Response('', { status: 404 }));
    await service.load();
    expect(service.publicMode).toBeFalse();

    fetchSpy.and.resolveTo(new Response('not json'));
    await service.load();
    expect(service.publicMode).toBeFalse();

    fetchSpy.and.rejectWith(new TypeError('network down'));
    await service.load();
    expect(service.publicMode).toBeFalse();
  });
});
