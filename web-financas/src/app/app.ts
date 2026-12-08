import {
  ChangeDetectionStrategy,
  Component,
  DestroyRef,
  DOCUMENT,
  inject,
  signal,
} from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { Title } from '@angular/platform-browser';
import { NavigationEnd, Router, RouterOutlet } from '@angular/router';
import { filter } from 'rxjs';
import { ToastHostComponent } from './shared/toast/toast-host.component';

@Component({
  selector: 'app-root',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [RouterOutlet, ToastHostComponent],
  template: `
    <p class="sr-only" role="status" aria-live="polite" aria-atomic="true">
      {{ routeAnnouncement() }}
    </p>
    <router-outlet />
    <app-toast-host />
  `,
})
export class App {
  private readonly router = inject(Router, { optional: true });
  private readonly title = inject(Title, { optional: true });
  private readonly document = inject(DOCUMENT);
  private readonly destroyRef = inject(DestroyRef);

  readonly routeAnnouncement = signal('');

  constructor() {
    let initialNavigation = true;
    this.router?.events
      .pipe(
        filter((event): event is NavigationEnd => event instanceof NavigationEnd),
        takeUntilDestroyed(this.destroyRef),
      )
      .subscribe(() => {
        if (initialNavigation) {
          initialNavigation = false;
          return;
        }
        queueMicrotask(() => {
          const pageTitle = this.title?.getTitle() || this.document.title;
          if (pageTitle) {
            this.routeAnnouncement.set(`Navegou para ${pageTitle}`);
          }
          const active = this.document.activeElement;
          if (!active || active === this.document.body) {
            const heading = this.document.querySelector<HTMLElement>('main h1, h1');
            if (heading) {
              if (!heading.hasAttribute('tabindex')) {
                heading.setAttribute('tabindex', '-1');
              }
              heading.focus({ preventScroll: true });
            }
          }
        });
      });
  }
}
