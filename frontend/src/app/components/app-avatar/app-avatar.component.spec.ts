import { ComponentFixture, TestBed } from '@angular/core/testing';
import { AppAvatarComponent } from './app-avatar.component';

describe('AppAvatarComponent', () => {
  let fixture: ComponentFixture<AppAvatarComponent>;

  function render(inputs: { name: string; appId?: number | null; url?: string | null }) {
    fixture = TestBed.createComponent(AppAvatarComponent);
    for (const [key, value] of Object.entries(inputs)) fixture.componentRef.setInput(key, value);
    fixture.detectChanges();
    return fixture.nativeElement as HTMLElement;
  }

  beforeEach(() => TestBed.configureTestingModule({ imports: [AppAvatarComponent] }));

  it('requests the favicon from the backend when the app has a URL', () => {
    const img = render({ name: 'Portfolio', appId: 3, url: 'https://shahirjalal.com' }).querySelector('img')!;
    expect(img.getAttribute('src')).toBe('/api/applications/3/favicon?u=https%3A%2F%2Fshahirjalal.com');
  });

  it('shows the initial when there is no URL', () => {
    const el = render({ name: 'flooring api', appId: 4, url: null });
    expect(el.querySelector('img')).toBeNull();
    expect(el.textContent!.trim()).toBe('F');
  });

  it('falls back to the initial when the favicon fails to load', () => {
    const el = render({ name: 'TaskFlow', appId: 5, url: 'https://taskflow.example' });
    el.querySelector('img')!.dispatchEvent(new Event('error'));
    fixture.detectChanges();
    expect(el.querySelector('img')).toBeNull();
    expect(el.textContent!.trim()).toBe('T');
  });

  it('tries again when the URL changes', () => {
    const el = render({ name: 'TaskFlow', appId: 5, url: 'https://old.example' });
    el.querySelector('img')!.dispatchEvent(new Event('error'));
    fixture.detectChanges();
    fixture.componentRef.setInput('url', 'https://new.example');
    fixture.detectChanges();
    expect(el.querySelector('img')?.getAttribute('src')).toContain('new.example');
  });
});
