import { Routes } from '@angular/router';
import { authGuard } from './core/auth/auth.guard';

export const routes: Routes = [
  {
    path: '',
    pathMatch: 'full',
    loadComponent: () =>
      import('./features/landing/landing.component').then(
        (component) => component.LandingComponent,
      ),
    title: 'À Tona | Seu dinheiro, com mais clareza',
  },
  {
    path: 'login',
    loadComponent: () =>
      import('./features/auth/login/login.component').then((component) => component.LoginComponent),
    title: 'Entrar | À Tona',
  },
  {
    path: 'cadastro',
    loadComponent: () =>
      import('./features/auth/register/register.component').then(
        (component) => component.RegisterComponent,
      ),
    title: 'Criar conta | À Tona',
  },
  {
    path: '',
    canActivate: [authGuard],
    loadComponent: () =>
      import('./shared/private-layout/private-layout.component').then(
        (component) => component.PrivateLayoutComponent,
      ),
    children: [
      {
        path: 'inicio',
        loadComponent: () =>
          import('./features/home/home.component').then((component) => component.HomeComponent),
        title: 'Resumo | À Tona',
      },
      {
        path: 'movimentacoes',
        loadComponent: () =>
          import('./features/movements/movements.component').then(
            (component) => component.MovementsComponent,
          ),
        title: 'Movimentações | À Tona',
      },
      {
        path: 'planejamento',
        loadComponent: () =>
          import('./features/planning/planning.component').then(
            (component) => component.PlanningComponent,
          ),
        title: 'Planejamento Fixo | À Tona',
      },
      {
        path: 'dividas',
        loadComponent: () =>
          import('./features/debts/debts.component').then((component) => component.DebtsComponent),
        title: 'Dívidas e Parcelamentos | À Tona',
      },
      {
        path: 'cartoes',
        loadComponent: () =>
          import('./features/credit-cards/credit-cards.component').then(
            (component) => component.CreditCardsComponent,
          ),
        title: 'Cartões de Crédito | À Tona',
      },
      {
        path: 'metas',
        loadComponent: () =>
          import('./features/goals/goals.component').then((component) => component.GoalsComponent),
        title: 'Metas | À Tona',
      },
      {
        path: 'desejos',
        loadComponent: () =>
          import('./features/wishlist/wishlist.component').then(
            (component) => component.WishlistComponent,
          ),
        title: 'Lista de Desejos | À Tona',
      },
      {
        path: 'simulador',
        loadComponent: () =>
          import('./features/simulator/simulator.component').then(
            (component) => component.SimulatorComponent,
          ),
        title: 'Simulador de Compra | À Tona',
      },
    ],
  },
  { path: '**', redirectTo: '' },
];
