import { TestBed } from '@angular/core/testing';
import { Title } from '@angular/platform-browser';
import { NavigationEnd, Router } from '@angular/router';
import { Subject } from 'rxjs';
import { App } from './app';

describe('App', () => {
  beforeEach(async () => {
    await TestBed.configureTestingModule({
      imports: [App],
    }).compileComponents();
  });

  it('should create the app', () => {
    const fixture = TestBed.createComponent(App);
    const app = fixture.componentInstance;
    expect(app).toBeTruthy();
  });

  it('should render the router outlet', async () => {
    const fixture = TestBed.createComponent(App);
    await fixture.whenStable();
    const compiled = fixture.nativeElement as HTMLElement;
    expect(compiled.querySelector('router-outlet')).toBeTruthy();
  });

  it('announces route title on subsequent client navigation without hijacking initial load', async () => {
    const events$ = new Subject<NavigationEnd>();
    TestBed.resetTestingModule();
    await TestBed.configureTestingModule({
      imports: [App],
      providers: [
        { provide: Router, useValue: { events: events$.asObservable() } },
        { provide: Title, useValue: { getTitle: () => 'Visão geral | À Tona' } },
      ],
    }).compileComponents();

    const fixture = TestBed.createComponent(App);
    const app = fixture.componentInstance;

    events$.next(new NavigationEnd(1, '/', '/'));
    await Promise.resolve();
    expect(app.routeAnnouncement()).toBe('');

    events$.next(new NavigationEnd(2, '/inicio', '/inicio'));
    await Promise.resolve();
    expect(app.routeAnnouncement()).toBe('Navegou para Visão geral | À Tona');
  });
});
