import { HttpErrorResponse } from '@angular/common/http';
import {
  ChangeDetectionStrategy,
  ChangeDetectorRef,
  Component,
  DestroyRef,
  inject,
  OnInit,
} from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { ActivatedRoute, Router, RouterLink } from '@angular/router';
import { catchError, forkJoin, of } from 'rxjs';
import { AuthService } from '../../core/auth/auth.service';
import { CreditCard } from '../../core/credit-cards/credit-card.models';
import { CreditCardService } from '../../core/credit-cards/credit-card.service';
import { Debt } from '../../core/debts/debt.models';
import { DebtService } from '../../core/debts/debt.service';
import { PageContextService } from '../../core/layout/page-context.service';
import { MonthlyHistoryItem, MovementSummary } from '../../core/movements/movement.models';
import { MovementService } from '../../core/movements/movement.service';
import { Income, RecurringExpense } from '../../core/planning/planning.models';
import { PlanningService } from '../../core/planning/planning.service';
import { MonthlyComparisonChartComponent } from '../../shared/monthly-comparison-chart/monthly-comparison-chart.component';
import { PeriodNavigationComponent } from '../../shared/period-navigation/period-navigation.component';

@Component({
  selector: 'app-home',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [RouterLink, PeriodNavigationComponent, MonthlyComparisonChartComponent],
  templateUrl: './home.component.html',
  styleUrl: './home.component.scss',
})
export class HomeComponent implements OnInit {
  private readonly authService = inject(AuthService);
  private readonly movements = inject(MovementService);
  private readonly planningService = inject(PlanningService, { optional: true });
  private readonly debtService = inject(DebtService, { optional: true });
  private readonly creditCardService = inject(CreditCardService, { optional: true });
  private readonly pageContext = inject(PageContextService, { optional: true });
  private readonly router = inject(Router);
  private readonly route = inject(ActivatedRoute);
  private readonly changeDetector = inject(ChangeDetectorRef);
  private readonly destroyRef = inject(DestroyRef);
  private loadSequence = 0;
  private historyLoadSequence = 0;

  year = new Date().getFullYear();
  monthIndex = new Date().getMonth();
  firstName = '';
  summary?: MovementSummary;
  historyItems: MonthlyHistoryItem[] = [];
  historyMonths: 6 | 12 = 12;
  isHistoryLoading = true;
  historyErrorMessage = '';
  incomes: Income[] = [];
  recurringExpenses: RecurringExpense[] = [];
  debts: Debt[] = [];
  creditCards: CreditCard[] = [];
  isLoading = true;
  errorMessage = '';

  ngOnInit(): void {
    const month = this.route.snapshot.queryParamMap.get('mes');
    if (month && /^[1-9][0-9]{3}-(0[1-9]|1[0-2])$/.test(month) && month <= this.monthKey) {
      const [year, number] = month.split('-').map(Number);
      this.year = year;
      this.monthIndex = number - 1;
    }

    this.pageContext?.set(this.monthHeading);

    this.authService
      .currentUser()
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe({
        next: (user) => {
          this.firstName = user.nome.trim().split(/\s+/)[0];
          this.changeDetector.markForCheck();
        },
        error: (error: HttpErrorResponse) => {
          if (error.status === 401) void this.router.navigate(['/login']);
        },
      });

    this.loadOverviewPanels();
    this.loadSummary();
    this.loadHistory();
  }

  get hasPlanningItems(): boolean {
    return this.incomes.length > 0 || this.recurringExpenses.length > 0;
  }

  get plannedIncomesCents(): number {
    return this.incomes
      .filter((item) => item.ativo)
      .reduce((cents, item) => cents + Math.round(item.valorBase * 100), 0);
  }

  get plannedExpensesCents(): number {
    return this.recurringExpenses
      .filter((item) => item.ativo)
      .reduce((cents, item) => cents + Math.round(item.valor * 100), 0);
  }

  get plannedIncomesTotal(): number {
    return this.plannedIncomesCents / 100;
  }

  get plannedExpensesTotal(): number {
    return this.plannedExpensesCents / 100;
  }

  get plannedFreeMargin(): number {
    return (this.plannedIncomesCents - this.plannedExpensesCents) / 100;
  }

  get plannedCommitmentPercent(): number {
    if (this.plannedIncomesCents <= 0) {
      return this.plannedExpensesCents > 0 ? 100 : 0;
    }
    return Math.round((this.plannedExpensesCents / this.plannedIncomesCents) * 100);
  }

  get plannedCommitmentBarPercent(): number {
    return Math.min(100, Math.max(0, this.plannedCommitmentPercent));
  }

  get activeDebts(): Debt[] {
    return this.debts.filter((debt) => debt.status !== 'QUITADA');
  }

  get activeDebtsCount(): number {
    return this.activeDebts.length;
  }

  get overdueDebtsCount(): number {
    return this.debts.filter((debt) => debt.status === 'ATRASADA').length;
  }

  get activeDebtsTotal(): number {
    const cents = this.activeDebts.reduce(
      (sum, debt) => sum + Math.round(debt.valorTotal * 100),
      0,
    );
    return cents / 100;
  }

  get debtsProgressPercent(): number {
    let totalInstallments = 0;
    let paidInstallments = 0;
    for (const debt of this.debts) {
      if (debt.totalParcelas !== null && debt.totalParcelas > 0) {
        totalInstallments += debt.totalParcelas;
        paidInstallments += Math.min(debt.totalParcelas, Math.max(0, debt.parcelasPagas));
      }
    }
    if (totalInstallments === 0) return 0;
    return Math.round((paidInstallments / totalInstallments) * 100);
  }

  get cardsCount(): number {
    return this.creditCards.length;
  }

  get totalCardsLimit(): number {
    const cents = this.creditCards.reduce((sum, card) => sum + Math.round(card.limite * 100), 0);
    return cents / 100;
  }

  get nextCardDue(): CreditCard | null {
    if (this.creditCards.length === 0) return null;
    const now = new Date();
    return [...this.creditCards].sort(
      (a, b) =>
        this.daysUntilDay(a.diaVencimento, now) - this.daysUntilDay(b.diaVencimento, now) ||
        a.nomeCartao.localeCompare(b.nomeCartao, 'pt-BR'),
    )[0];
  }

  expenseRatioPercent(data: MovementSummary): number | null {
    const entradasCents = Math.round(data.entradas * 100);
    if (entradasCents <= 0) return null;
    const saidasCents = Math.round(data.saidas * 100);
    return Math.round((saidasCents / entradasCents) * 100);
  }

  loadOverviewPanels(): void {
    const incomes$ = this.planningService?.listIncomes?.() ?? of<Income[]>([]);
    const expenses$ = this.planningService?.listRecurringExpenses?.() ?? of<RecurringExpense[]>([]);
    const debts$ = this.debtService?.listDebts?.() ?? of<Debt[]>([]);
    const cards$ = this.creditCardService?.listCreditCards?.() ?? of<CreditCard[]>([]);

    forkJoin({
      incomes: incomes$.pipe(catchError(() => of<Income[]>([]))),
      recurringExpenses: expenses$.pipe(catchError(() => of<RecurringExpense[]>([]))),
      debts: debts$.pipe(catchError(() => of<Debt[]>([]))),
      creditCards: cards$.pipe(catchError(() => of<CreditCard[]>([]))),
    })
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe(({ incomes, recurringExpenses, debts, creditCards }) => {
        this.incomes = incomes;
        this.recurringExpenses = recurringExpenses;
        this.debts = debts;
        this.creditCards = creditCards;
        this.changeDetector.markForCheck();
      });
  }

  get monthKey(): string {
    return this.year + '-' + String(this.monthIndex + 1).padStart(2, '0');
  }

  get monthLabel(): string {
    return new Intl.DateTimeFormat('pt-BR', { month: 'long', year: 'numeric' }).format(
      new Date(this.year, this.monthIndex, 1),
    );
  }

  get monthHeading(): string {
    return this.monthLabel.charAt(0).toUpperCase() + this.monthLabel.slice(1);
  }

  get isCurrentMonth(): boolean {
    const today = new Date();
    return this.year === today.getFullYear() && this.monthIndex === today.getMonth();
  }

  get balanceDate(): string {
    const day = this.isCurrentMonth
      ? new Date().getDate()
      : new Date(this.year, this.monthIndex + 1, 0).getDate();
    return (
      String(day).padStart(2, '0') +
      '/' +
      String(this.monthIndex + 1).padStart(2, '0') +
      '/' +
      this.year
    );
  }

  formatMoney(value: number): string {
    return new Intl.NumberFormat('pt-BR', { style: 'currency', currency: 'BRL' }).format(value);
  }

  formatSignedMoney(value: number): string {
    const sign = value > 0 ? '+ ' : value < 0 ? '− ' : '';
    return sign + this.formatMoney(Math.abs(value));
  }

  formatDate(value: string): string {
    return new Intl.DateTimeFormat('pt-BR', { day: '2-digit', month: 'short' }).format(
      new Date(value + 'T12:00:00'),
    );
  }

  loadSummary(): void {
    const sequence = ++this.loadSequence;
    this.isLoading = true;
    this.errorMessage = '';
    this.movements
      .summary(this.monthKey)
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe({
        next: (summary) => {
          if (sequence !== this.loadSequence) return;
          this.summary = summary;
          this.isLoading = false;
          this.changeDetector.markForCheck();
        },
        error: (error: HttpErrorResponse) => {
          if (sequence !== this.loadSequence) return;
          this.summary = undefined;
          this.isLoading = false;
          this.errorMessage =
            error.status === 0
              ? 'Confira sua conexão e tente novamente. Seus registros continuam guardados.'
              : 'Não conseguimos consultar seus registros agora. Tente novamente em instantes.';
          this.changeDetector.markForCheck();
          if (error.status === 401) void this.router.navigate(['/login']);
        },
      });
  }

  loadHistory(): void {
    if (!this.movements.history) {
      this.isHistoryLoading = false;
      return;
    }
    const sequence = ++this.historyLoadSequence;
    this.isHistoryLoading = true;
    this.historyErrorMessage = '';
    this.movements
      .history(this.monthKey, this.historyMonths)
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe({
        next: (response) => {
          if (sequence !== this.historyLoadSequence) return;
          this.historyItems = response.itens;
          this.isHistoryLoading = false;
          this.changeDetector.markForCheck();
        },
        error: (error: HttpErrorResponse) => {
          if (sequence !== this.historyLoadSequence) return;
          this.historyItems = [];
          this.isHistoryLoading = false;
          this.historyErrorMessage =
            error.status === 0
              ? 'Confira sua conexão para carregar a evolução mensal.'
              : 'Não conseguimos carregar a evolução mensal agora.';
          this.changeDetector.markForCheck();
          if (error.status === 401) void this.router.navigate(['/login']);
        },
      });
  }

  onHistoryMonthsChange(months: 6 | 12): void {
    if (this.historyMonths === months) return;
    this.historyMonths = months;
    this.loadHistory();
  }

  changeMonth(offset: number): void {
    if (offset > 0 && this.isCurrentMonth) return;
    const next = new Date(this.year, this.monthIndex + offset, 1);
    this.year = next.getFullYear();
    this.monthIndex = next.getMonth();
    this.pageContext?.set(this.monthHeading);
    this.loadSummary();
    this.loadHistory();
  }

  goToCurrentMonth(): void {
    const today = new Date();
    this.year = today.getFullYear();
    this.monthIndex = today.getMonth();
    this.pageContext?.set(this.monthHeading);
    this.loadSummary();
    this.loadHistory();
  }

  private daysUntilDay(dayOfMonth: number, referenceDate: Date): number {
    const year = referenceDate.getFullYear();
    const month = referenceDate.getMonth();
    const todayStart = new Date(year, month, referenceDate.getDate()).getTime();
    const daysInThisMonth = new Date(year, month + 1, 0).getDate();
    const currentDue = new Date(year, month, Math.min(dayOfMonth, daysInThisMonth)).getTime();
    if (currentDue >= todayStart) {
      return Math.round((currentDue - todayStart) / 86_400_000);
    }
    const nextMonthDays = new Date(year, month + 2, 0).getDate();
    const nextDue = new Date(year, month + 1, Math.min(dayOfMonth, nextMonthDays)).getTime();
    return Math.round((nextDue - todayStart) / 86_400_000);
  }
}
