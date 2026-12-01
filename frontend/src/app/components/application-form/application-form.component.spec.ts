import { ApplicationFormComponent } from './application-form.component';

describe('ApplicationFormComponent', () => {

  const form = () => {
    const component = new ApplicationFormComponent();
    component.value = { name: 'Bank', description: '', url: '', publicVisible: false, port: 8090, checkType: 'HTTP', healthPath: '/api/health', healthyStatusCodes: '401' };
    return component;
  };

  it('accepts a complete website', () => {
    expect(form().valid).toBeTrue();
  });

  it('rejects a URL without a scheme', () => {
    const component = form();
    component.form.url = 'bank.shahirjalal.com';
    expect(component.urlError).toContain('http');
    expect(component.valid).toBeFalse();
  });

  it('emits trimmed values and keeps the public flag', () => {
    const component = form();
    component.form.url = '  https://bank.shahirjalal.com ';
    component.form.publicVisible = true;
    let emitted: any;
    component.save.subscribe(v => emitted = v);
    component.submit();
    expect(emitted.url).toBe('https://bank.shahirjalal.com');
    expect(emitted.publicVisible).toBeTrue();
  });
});
