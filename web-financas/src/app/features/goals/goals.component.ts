import { HttpErrorResponse } from '@angular/common/http';
import {
  ChangeDetectionStrategy,
  ChangeDetectorRef,
  Component,
  DestroyRef,
  ElementRef,
  inject,
  OnInit,
  signal,
  viewChild,
} from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import {
  AbstractControl,
  NonNullableFormBuilder,
  ReactiveFormsModule,
  ValidationErrors,
  ValidatorFn,
  Validators,
} from '@angular/forms';
import { Router } from '@angular/router';
import { finalize } from 'rxjs';
import { ApiError } from '../../core/auth/auth.models';
import { AuthService } from '../../core/auth/auth.service';
import { Goal, GoalStatus } from '../../core/goals/goal.models';
import { GoalService } from '../../core/goals/goal.service';
import { PageContextService } from '../../core/layout/page-context.service';
import {
  formatAmountInput,
  formatMoney,
  parseNonNegativeAmount,
  parsePositiveAmount,
  toCents,
} from '../../core/utils/money';
import { ModalComponent } from '../../shared/modal/modal.component';

export type GoalStatusFilter = 'TODOS' | GoalStatus;
export type GoalOperationMode = 'deposit' | 'withdraw';

const positiveAmountValidator: ValidatorFn = (control: AbstractControl): ValidationErrors | null =>
  parsePositiveAmount(String(control.value ?? '')) === null ? { amount: true } : null;

const nonNegativeAmountValidator: ValidatorFn = (
  control: AbstractControl,
): ValidationErrors | null =>
  parseNonNegativeAmount(String(control.value ?? '')) === null ? { nonNegativeAmount: true } : null;

const optionalDateValidator: ValidatorFn = (control: AbstractControl): ValidationErrors | null => {
  const value = String(control.value ?? '').trim();
  if (!value) return null;
  if (!/^\d{4}-\d{2}-\d{2}$/.test(value)) return { date: true };
  const [year, month, day] = value.split('-').map(Number);
  const parsed = new Date(year, month - 1, day);
  return parsed.getFullYear() === year &&
    parsed.getMonth() === month - 1 &&
    parsed.getDate() === day
    ? null
    : { date: true };
};

@Component({
  selector: 'app-goals',
  imports: [ReactiveFormsModule, ModalComponent],
  templateUrl: './goals.component.html',
  styleUrl: './goals.component.scss',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class GoalsComponent implements OnInit {
  readonly goalEditorOpen = signal(false);
  readonly goalOperationOpen = signal(false);
  readonly goalDeleteOpen = signal(false);
  readonly statusFilter = signal<GoalStatusFilter>('TODOS');

  editingGoal?: Goal;
  operatingGoal?: Goal;
  operationMode: GoalOperationMode = 'deposit';
  deletingGoal?: Goal;

  private readonly goalFormElement = viewChild<ElementRef<HTMLFormElement>>('goalFormElement');
  private readonly operationFormElement =
    viewChild<ElementRef<HTMLFormElement>>('operationFormElement');

  private readonly formBuilder = inject(NonNullableFormBuilder);
  private readonly goalService = inject(GoalService);
  private readonly authService = inject(AuthService);
  private readonly router = inject(Router);
  private readonly changeDetector = inject(ChangeDetectorRef);
  private readonly destroyRef = inject(DestroyRef);
  private readonly pageContext = inject(PageContextService, { optional: true });
  private loadSequence = 0;

  readonly goalForm = this.formBuilder.group({
    nome: this.formBuilder.control('', [
      Validators.required,
      Validators.pattern(/\S/),
      Validators.maxLength(100),
    ]),
    valorAlvo: this.formBuilder.control('', [Validators.required, positiveAmountValidator]),
    valorAtual: this.formBuilder.control('0,00', [Validators.required, nonNegativeAmountValidator]),
    prazo: this.formBuilder.control('', [optionalDateValidator]),
    status: this.formBuilder.control<GoalStatus>('EM_ANDAMENTO', [Validators.required]),
  });

  private readonly withdrawExceedsValidator: ValidatorFn = (
    control: AbstractControl,
  ): ValidationErrors | null => {
    if (this.operationMode !== 'withdraw' || !this.operatingGoal) return null;
    const amount = parsePositiveAmount(String(control.value ?? ''));
    if (amount === null) return null;
    return toCents(amount) > toCents(this.operatingGoal.valorAtual)
      ? { exceedsBalance: true }
      : null;
  };

  readonly operationForm = this.formBuilder.group({
    valor: this.formBuilder.control('', [
      Validators.required,
      positiveAmountValidator,
      this.withdrawExceedsValidator,
    ]),
  });

  goals: Goal[] = [];

  isLoading = true;
  isSavingGoal = false;
  isSubmittingOperation = false;
  isDeletingGoal = false;

  goalSubmitted = false;
  operationSubmitted = false;

  loadError = '';
  goalSaveError = '';
  operationError = '';
  goalDeleteError = '';
  sessionError = '';
  successMessage = '';

  ngOnInit(): void {
    this.pageContext?.set('Cofrinho de metas');
    this.loadGoals();
  }

  get activeAndCompletedGoals(): Goal[] {
    return this.goals.filter((goal) => goal.status !== 'CANCELADA');
  }

  get inProgressGoals(): Goal[] {
    return this.goals.filter((goal) => goal.status === 'EM_ANDAMENTO');
  }

  get totalAccumulatedCents(): number {
    return this.activeAndCompletedGoals.reduce((sum, goal) => sum + toCents(goal.valorAtual), 0);
  }

  get totalAccumulatedAmount(): number {
    return this.totalAccumulatedCents / 100;
  }

  get totalActiveTargetCents(): number {
    return this.inProgressGoals.reduce((sum, goal) => sum + toCents(goal.valorAlvo), 0);
  }

  get totalActiveTargetAmount(): number {
    return this.totalActiveTargetCents / 100;
  }

  get totalActiveAccumulatedCents(): number {
    return this.inProgressGoals.reduce((sum, goal) => sum + toCents(goal.valorAtual), 0);
  }

  get inProgressCount(): number {
    return this.inProgressGoals.length;
  }

  get completedCount(): number {
    return this.goals.filter((goal) => goal.status === 'CONCLUIDA').length;
  }

  get overallProgressPercent(): number {
    if (this.totalActiveTargetCents <= 0) {
      return this.completedCount > 0 && this.inProgressCount === 0 ? 100 : 0;
    }
    return Math.min(
      100,
      Math.round((this.totalActiveAccumulatedCents / this.totalActiveTargetCents) * 100),
    );
  }

  get filteredGoals(): Goal[] {
    const filter = this.statusFilter();
    if (filter === 'TODOS') return this.goals;
    return this.goals.filter((goal) => goal.status === filter);
  }

  setStatusFilter(filter: GoalStatusFilter): void {
    this.statusFilter.set(filter);
  }

  statusLabel(status: GoalStatus): string {
    switch (status) {
      case 'EM_ANDAMENTO':
        return 'Em andamento';
      case 'CONCLUIDA':
        return 'Concluída';
      case 'CANCELADA':
        return 'Cancelada';
    }
  }

  goalProgressPercent(goal: Goal): number {
    const targetCents = toCents(goal.valorAlvo);
    if (targetCents <= 0) return 0;
    return Math.min(100, Math.round((toCents(goal.valorAtual) / targetCents) * 100));
  }

  remainingAmount(goal: Goal): number {
    const diffCents = Math.max(0, toCents(goal.valorAlvo) - toCents(goal.valorAtual));
    return diffCents / 100;
  }

  isDeadlineOverdue(goal: Goal, referenceDate: Date = new Date()): boolean {
    if (!goal.prazo || goal.status !== 'EM_ANDAMENTO' || this.remainingAmount(goal) <= 0) {
      return false;
    }
    const deadline = this.parseIsoDate(goal.prazo);
    if (!deadline) return false;
    const today = new Date(
      referenceDate.getFullYear(),
      referenceDate.getMonth(),
      referenceDate.getDate(),
    );
    return deadline.getTime() < today.getTime();
  }

  suggestedMonthlyDeposit(goal: Goal, referenceDate: Date = new Date()): number | null {
    if (!goal.prazo || goal.status !== 'EM_ANDAMENTO') return null;
    const remainingCents = Math.max(0, toCents(goal.valorAlvo) - toCents(goal.valorAtual));
    if (remainingCents <= 0) return null;

    const deadline = this.parseIsoDate(goal.prazo);
    if (!deadline) return null;

    const monthDiff =
      (deadline.getFullYear() - referenceDate.getFullYear()) * 12 +
      (deadline.getMonth() - referenceDate.getMonth());
    const months = Math.max(1, monthDiff + (deadline.getDate() >= referenceDate.getDate() ? 1 : 0));
    return Math.ceil(remainingCents / months) / 100;
  }

  formatDeadline(value: string): string {
    const parsed = this.parseIsoDate(value);
    if (!parsed) return value;
    return new Intl.DateTimeFormat('pt-BR', {
      day: '2-digit',
      month: 'short',
      year: 'numeric',
    }).format(parsed);
  }

  formatMoney(value: number): string {
    return formatMoney(value);
  }

  formatGoalTargetField(): void {
    const amount = parsePositiveAmount(this.goalForm.controls.valorAlvo.value);
    if (amount === null) return;
    this.goalForm.controls.valorAlvo.setValue(formatAmountInput(amount));
  }

  formatGoalCurrentField(): void {
    const amount = parseNonNegativeAmount(this.goalForm.controls.valorAtual.value);
    if (amount === null) return;
    this.goalForm.controls.valorAtual.setValue(formatAmountInput(amount));
  }

  formatOperationAmountField(): void {
    const amount = parsePositiveAmount(this.operationForm.controls.valor.value);
    if (amount === null) return;
    this.operationForm.controls.valor.setValue(formatAmountInput(amount));
  }

  goalFieldInvalid(name: 'nome' | 'valorAlvo' | 'valorAtual' | 'prazo'): boolean {
    const control = this.goalForm.controls[name];
    return control.invalid && (control.touched || this.goalSubmitted);
  }

  operationFieldInvalid(): boolean {
    const control = this.operationForm.controls.valor;
    return control.invalid && (control.touched || this.operationSubmitted);
  }

  loadGoals(): void {
    const sequence = ++this.loadSequence;
    this.isLoading = true;
    this.loadError = '';
    this.goalService
      .listGoals()
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe({
        next: (goals) => {
          if (sequence !== this.loadSequence) return;
          this.goals = goals;
          this.isLoading = false;
          this.changeDetector.markForCheck();
        },
        error: (error: HttpErrorResponse) => {
          if (sequence !== this.loadSequence) return;
          this.isLoading = false;
          this.changeDetector.markForCheck();
          if (error.status === 401) {
            void this.router.navigate(['/login']);
            return;
          }
          this.loadError =
            error.status === 0
              ? 'Não conseguimos carregar suas metas. Confira sua conexão e tente novamente.'
              : 'Não foi possível carregar suas metas agora. Tente novamente.';
        },
      });
  }

  openGoalEditor(goal?: Goal): void {
    this.editingGoal = goal;
    this.successMessage = '';
    this.goalForm.reset({
      nome: goal?.nome ?? '',
      valorAlvo: goal ? goal.valorAlvo.toFixed(2).replace('.', ',') : '',
      valorAtual: goal ? goal.valorAtual.toFixed(2).replace('.', ',') : '0,00',
      prazo: goal?.prazo ?? '',
      status: goal?.status ?? 'EM_ANDAMENTO',
    });
    this.goalSubmitted = false;
    this.goalSaveError = '';
    this.goalEditorOpen.set(true);
  }

  closeGoalEditor(): void {
    if (this.isSavingGoal) return;
    this.goalEditorOpen.set(false);
    this.goalSaveError = '';
  }

  saveGoal(): void {
    if (this.isSavingGoal) return;
    this.goalSubmitted = true;
    this.goalSaveError = '';
    if (this.goalForm.invalid) {
      this.goalForm.markAllAsTouched();
      this.goalFormElement()
        ?.nativeElement.querySelector<HTMLElement>('input.ng-invalid, select.ng-invalid')
        ?.focus();
      return;
    }

    const value = this.goalForm.getRawValue();
    const valorAlvo = parsePositiveAmount(value.valorAlvo);
    const valorAtual = parseNonNegativeAmount(value.valorAtual);
    if (valorAlvo === null || valorAtual === null) return;

    const prazoLimpo = value.prazo.trim();
    const request = {
      nome: value.nome.trim(),
      valorAlvo,
      valorAtual,
      prazo: prazoLimpo ? prazoLimpo : null,
      status: value.status,
    };

    this.isSavingGoal = true;
    const action$ = this.editingGoal
      ? this.goalService.updateGoal(this.editingGoal.id, request)
      : this.goalService.createGoal(request);

    action$
      .pipe(
        takeUntilDestroyed(this.destroyRef),
        finalize(() => {
          this.isSavingGoal = false;
          this.changeDetector.markForCheck();
        }),
      )
      .subscribe({
        next: () => {
          this.isSavingGoal = false;
          this.closeGoalEditor();
          this.successMessage = this.editingGoal
            ? 'Meta atualizada com sucesso.'
            : 'Meta criada com sucesso.';
          this.loadGoals();
        },
        error: (error: HttpErrorResponse) => {
          if (error.status === 401) {
            void this.router.navigate(['/login']);
            return;
          }
          const apiError = error.error as ApiError | undefined;
          this.goalSaveError =
            error.status === 0
              ? 'Não foi possível confirmar o registro. Confira sua conexão e tente novamente.'
              : (Object.values(apiError?.campos ?? {})[0] ??
                apiError?.mensagem ??
                'Não foi possível salvar a meta. Tente novamente.');
        },
      });
  }

  openOperationModal(goal: Goal, mode: GoalOperationMode): void {
    if (goal.status === 'CANCELADA') return;
    if (mode === 'withdraw' && toCents(goal.valorAtual) <= 0) return;

    this.operatingGoal = goal;
    this.operationMode = mode;
    this.successMessage = '';
    this.operationError = '';
    this.operationSubmitted = false;
    this.operationForm.reset({ valor: '' });
    this.operationForm.controls.valor.updateValueAndValidity();
    this.goalOperationOpen.set(true);
  }

  closeOperationModal(): void {
    if (this.isSubmittingOperation) return;
    this.goalOperationOpen.set(false);
    this.operationError = '';
  }

  submitOperation(): void {
    if (!this.operatingGoal || this.isSubmittingOperation) return;
    this.operationSubmitted = true;
    this.operationError = '';
    this.operationForm.controls.valor.updateValueAndValidity();

    if (this.operationForm.invalid) {
      this.operationForm.markAllAsTouched();
      this.operationFormElement()
        ?.nativeElement.querySelector<HTMLElement>('input.ng-invalid')
        ?.focus();
      return;
    }

    const amount = parsePositiveAmount(this.operationForm.controls.valor.value);
    if (amount === null) return;

    this.isSubmittingOperation = true;
    const goal = this.operatingGoal;
    const mode = this.operationMode;
    const action$ =
      mode === 'deposit'
        ? this.goalService.deposit(goal.id, { valor: amount })
        : this.goalService.withdraw(goal.id, { valor: amount });

    action$
      .pipe(
        takeUntilDestroyed(this.destroyRef),
        finalize(() => {
          this.isSubmittingOperation = false;
          this.changeDetector.markForCheck();
        }),
      )
      .subscribe({
        next: (updated) => {
          this.isSubmittingOperation = false;
          this.closeOperationModal();
          this.goals = this.goals.map((item) => (item.id === updated.id ? updated : item));
          if (mode === 'deposit') {
            this.successMessage =
              updated.status === 'CONCLUIDA'
                ? `Meta "${updated.nome}" concluída com este aporte!`
                : `Aporte de ${this.formatMoney(amount)} registrado em "${updated.nome}".`;
          } else {
            this.successMessage = `Resgate de ${this.formatMoney(amount)} registrado em "${updated.nome}".`;
          }
        },
        error: (error: HttpErrorResponse) => {
          if (error.status === 401) {
            void this.router.navigate(['/login']);
            return;
          }
          const apiError = error.error as ApiError | undefined;
          this.operationError =
            error.status === 0
              ? 'Não foi possível confirmar a movimentação no cofrinho. Confira sua conexão e tente novamente.'
              : (Object.values(apiError?.campos ?? {})[0] ??
                apiError?.mensagem ??
                'Não foi possível concluir a operação. Tente novamente.');
        },
      });
  }

  requestDeleteGoal(goal: Goal): void {
    this.deletingGoal = goal;
    this.goalDeleteError = '';
    this.successMessage = '';
    this.goalDeleteOpen.set(true);
  }

  deleteGoal(): void {
    if (!this.deletingGoal || this.isDeletingGoal) return;
    this.isDeletingGoal = true;
    this.goalDeleteError = '';
    this.goalService
      .deleteGoal(this.deletingGoal.id)
      .pipe(
        takeUntilDestroyed(this.destroyRef),
        finalize(() => {
          this.isDeletingGoal = false;
          this.changeDetector.markForCheck();
        }),
      )
      .subscribe({
        next: () => {
          this.goalDeleteOpen.set(false);
          this.successMessage = 'Meta excluída com sucesso.';
          this.loadGoals();
        },
        error: (error: HttpErrorResponse) => {
          if (error.status === 401) {
            void this.router.navigate(['/login']);
            return;
          }
          this.goalDeleteError =
            error.status === 0
              ? 'Não foi possível confirmar a exclusão. Confira sua conexão e tente novamente.'
              : ((error.error as ApiError)?.mensagem ??
                'Não foi possível excluir a meta. Tente novamente.');
        },
      });
  }

  logout(): void {
    this.authService
      .logout()
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe({
        next: () => void this.router.navigate(['/login']),
        error: () => {
          this.sessionError = 'Não conseguimos encerrar sua sessão. Tente novamente.';
          this.changeDetector.markForCheck();
        },
      });
  }

  private parseIsoDate(value: string): Date | null {
    if (!/^\d{4}-\d{2}-\d{2}$/.test(value)) return null;
    const [year, month, day] = value.split('-').map(Number);
    const date = new Date(year, month - 1, day);
    return date.getFullYear() === year && date.getMonth() === month - 1 && date.getDate() === day
      ? date
      : null;
  }
}
