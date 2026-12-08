import { HttpErrorResponse } from '@angular/common/http';
import {
  afterNextRender,
  ChangeDetectionStrategy,
  ChangeDetectorRef,
  Component,
  DestroyRef,
  ElementRef,
  inject,
  Injector,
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
import { ActivatedRoute, Router } from '@angular/router';
import { finalize } from 'rxjs';
import { ApiError } from '../../core/auth/auth.models';
import { PageContextService } from '../../core/layout/page-context.service';
import { Movement, MovementType } from '../../core/movements/movement.models';
import { MovementService } from '../../core/movements/movement.service';
import {
  formatAmountInput,
  formatMoney,
  formatSignedMoney,
  parsePositiveAmount,
  toCents,
} from '../../core/utils/money';
import { ModalComponent } from '../../shared/modal/modal.component';
import { PeriodNavigationComponent } from '../../shared/period-navigation/period-navigation.component';

type MovementFilter = 'TODAS' | MovementType;

export interface MovementGroup {
  date: string;
  label: string;
  netCents: number;
  netFormatted: string;
  items: Movement[];
}

const dateInLocalTime = (date: Date): string =>
  `${date.getFullYear()}-${String(date.getMonth() + 1).padStart(2, '0')}-${String(date.getDate()).padStart(2, '0')}`;

export const parseAmount = parsePositiveAmount;

function normalizeText(value: string): string {
  return value
    .trim()
    .toLowerCase()
    .normalize('NFD')
    .replace(/[\u0300-\u036f]/g, '');
}

const amountValidator: ValidatorFn = (control: AbstractControl): ValidationErrors | null =>
  parseAmount(String(control.value ?? '')) === null ? { amount: true } : null;

const pastOrPresentValidator: ValidatorFn = (control: AbstractControl): ValidationErrors | null => {
  const value = String(control.value ?? '');
  const date = new Date(`${value}T12:00:00`);
  return /^\d{4}-\d{2}-\d{2}$/.test(value) &&
    !Number.isNaN(date.getTime()) &&
    dateInLocalTime(date) === value &&
    value <= dateInLocalTime(new Date())
    ? null
    : { date: true };
};

@Component({
  selector: 'app-movements',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [ReactiveFormsModule, PeriodNavigationComponent, ModalComponent],
  templateUrl: './movements.component.html',
  styleUrl: './movements.component.scss',
})
export class MovementsComponent implements OnInit {
  readonly editorOpen = signal(false);
  readonly deleteOpen = signal(false);
  editingMovement?: Movement;
  deletingMovement?: Movement;
  isDeleting = false;
  deleteError = '';
  private readonly formElement = viewChild<ElementRef<HTMLFormElement>>('movementForm');
  private readonly newMovementButton =
    viewChild<ElementRef<HTMLButtonElement>>('newMovementButton');
  private readonly injector = inject(Injector);

  private readonly formBuilder = inject(NonNullableFormBuilder);
  private readonly movementService = inject(MovementService);
  private readonly router = inject(Router);
  private readonly route = inject(ActivatedRoute);
  private readonly changeDetector = inject(ChangeDetectorRef);
  private readonly destroyRef = inject(DestroyRef);
  private readonly pageContext = inject(PageContextService, { optional: true });
  private loadSequence = 0;

  readonly today = dateInLocalTime(new Date());
  readonly form = this.formBuilder.group({
    tipo: this.formBuilder.control<MovementType>('SAIDA', Validators.required),
    descricao: this.formBuilder.control('', [
      Validators.required,
      Validators.pattern(/\S/),
      Validators.maxLength(255),
    ]),
    valor: this.formBuilder.control('', [Validators.required, amountValidator]),
    categoria: this.formBuilder.control('', [
      Validators.required,
      Validators.pattern(/\S/),
      Validators.maxLength(50),
    ]),
    dataMovimentacao: this.formBuilder.control(this.today, [
      Validators.required,
      pastOrPresentValidator,
    ]),
  });

  year = new Date().getFullYear();
  monthIndex = new Date().getMonth();
  filter: MovementFilter = 'TODAS';
  searchQuery = '';
  selectedCategory = '';
  movements: Movement[] = [];
  isLoading = true;
  isSaving = false;
  submitted = false;
  loadError = '';
  saveError = '';
  successMessage = '';

  ngOnInit(): void {
    const month = this.route.snapshot.queryParamMap.get('mes');
    if (month && /^[1-9][0-9]{3}-(0[1-9]|1[0-2])$/.test(month) && month <= this.monthKey) {
      const [year, number] = month.split('-').map(Number);
      this.year = year;
      this.monthIndex = number - 1;
    }
    this.pageContext?.set(this.monthHeading);
    this.loadMonth();

    // Observa `novo=1` continuamente para o atalho rápido funcionar mesmo estando na rota.
    this.route.queryParamMap.pipe(takeUntilDestroyed(this.destroyRef)).subscribe((params) => {
      if (params.get('novo') !== '1') return;
      this.openEditor();
      void this.router.navigate([], {
        relativeTo: this.route,
        queryParams: { novo: null },
        queryParamsHandling: 'merge',
        replaceUrl: true,
      });
    });
  }

  get monthKey(): string {
    return `${this.year}-${String(this.monthIndex + 1).padStart(2, '0')}`;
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

  get availableCategories(): string[] {
    const unique = new Set<string>();
    for (const item of this.movements) {
      const name = item.categoria.trim();
      if (name) unique.add(name);
    }
    return [...unique].sort((a, b) => a.localeCompare(b, 'pt-BR'));
  }

  get hasActiveFilters(): boolean {
    return (
      this.filter !== 'TODAS' || this.searchQuery.trim() !== '' || this.selectedCategory !== ''
    );
  }

  get visibleMovements(): Movement[] {
    const term = normalizeText(this.searchQuery);
    const category = this.selectedCategory;

    return this.movements.filter((item) => {
      if (this.filter !== 'TODAS' && item.tipo !== this.filter) return false;
      if (category && item.categoria !== category) return false;
      if (term) {
        const haystack = `${normalizeText(item.descricao)} ${normalizeText(item.categoria)}`;
        if (!haystack.includes(term)) return false;
      }
      return true;
    });
  }

  get groups(): MovementGroup[] {
    const groups: MovementGroup[] = [];
    for (const movement of this.visibleMovements) {
      const signedCents =
        movement.tipo === 'ENTRADA' ? toCents(movement.valor) : -toCents(movement.valor);
      const last = groups.at(-1);
      if (last?.date === movement.dataMovimentacao) {
        last.items.push(movement);
        last.netCents += signedCents;
        last.netFormatted = formatSignedMoney(last.netCents / 100);
      } else {
        groups.push({
          date: movement.dataMovimentacao,
          label: new Intl.DateTimeFormat('pt-BR', {
            day: 'numeric',
            month: 'long',
            weekday: 'long',
          }).format(new Date(`${movement.dataMovimentacao}T12:00:00`)),
          netCents: signedCents,
          netFormatted: formatSignedMoney(signedCents / 100),
          items: [movement],
        });
      }
    }
    return groups;
  }

  get categorySuggestions(): string[] {
    return this.form.controls.tipo.value === 'ENTRADA'
      ? ['Salário', 'Freelance', 'Reembolso', 'Presente', 'Outros']
      : ['Alimentação', 'Moradia', 'Transporte', 'Saúde', 'Lazer', 'Educação', 'Outros'];
  }

  setFilter(next: MovementFilter): void {
    this.filter = next;
  }

  onSearchInput(event: Event): void {
    this.searchQuery = (event.target as HTMLInputElement).value;
  }

  onCategoryChange(event: Event): void {
    this.selectedCategory = (event.target as HTMLSelectElement).value;
  }

  clearFilters(): void {
    this.filter = 'TODAS';
    this.searchQuery = '';
    this.selectedCategory = '';
  }

  countFor(filter: MovementFilter): number {
    return filter === 'TODAS'
      ? this.movements.length
      : this.movements.filter((item) => item.tipo === filter).length;
  }

  totalFor(type: MovementType): number {
    return (
      this.movements
        .filter((item) => item.tipo === type)
        .reduce((cents, item) => cents + toCents(item.valor), 0) / 100
    );
  }

  formatMoney(value: number): string {
    return formatMoney(value);
  }

  formatSignedMoney(value: number): string {
    return formatSignedMoney(value);
  }

  formatAmountField(): void {
    const amount = parseAmount(this.form.controls.valor.value);
    if (amount === null) return;
    this.form.controls.valor.setValue(formatAmountInput(amount));
  }

  fieldInvalid(name: 'descricao' | 'valor' | 'categoria' | 'dataMovimentacao'): boolean {
    const control = this.form.controls[name];
    return control.invalid && (control.touched || this.submitted);
  }

  loadMonth(): void {
    const sequence = ++this.loadSequence;
    this.isLoading = true;
    this.loadError = '';
    this.movementService
      .forMonth(this.monthKey)
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe({
        next: (movements) => {
          if (sequence !== this.loadSequence) return;
          this.movements = movements;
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
              ? 'Não conseguimos carregar seus registros. Confira sua conexão e tente novamente.'
              : 'Não foi possível carregar seus registros agora. Tente novamente.';
        },
      });
  }

  changeMonth(offset: number): void {
    if (offset > 0 && this.isCurrentMonth) return;
    const next = new Date(this.year, this.monthIndex + offset, 1);
    this.year = next.getFullYear();
    this.monthIndex = next.getMonth();
    this.clearFilters();
    this.successMessage = '';
    this.pageContext?.set(this.monthHeading);
    this.loadMonth();
  }

  goToCurrentMonth(): void {
    const today = new Date();
    this.year = today.getFullYear();
    this.monthIndex = today.getMonth();
    this.pageContext?.set(this.monthHeading);
    this.clearFilters();
    this.successMessage = '';
    this.loadMonth();
  }

  openEditor(movement?: Movement): void {
    this.editingMovement = movement;
    this.successMessage = '';
    this.form.reset({
      tipo: movement?.tipo ?? 'SAIDA',
      descricao: movement?.descricao ?? '',
      valor: movement ? movement.valor.toFixed(2).replace('.', ',') : '',
      categoria: movement?.categoria ?? '',
      dataMovimentacao: movement?.dataMovimentacao ?? (this.isCurrentMonth ? this.today : ''),
    });
    this.submitted = false;
    this.saveError = '';
    this.editorOpen.set(true);
  }

  closeEditor(): void {
    if (this.isSaving) return;
    this.editorOpen.set(false);
    this.saveError = '';
  }

  save(): void {
    if (this.isSaving) return;
    this.submitted = true;
    this.saveError = '';
    if (this.form.invalid) {
      this.form.markAllAsTouched();
      this.formElement()?.nativeElement.querySelector<HTMLElement>('input.ng-invalid')?.focus();
      return;
    }
    const value = this.form.getRawValue();
    const amount = parseAmount(value.valor);
    if (amount === null) return;

    this.isSaving = true;
    const request = {
      tipo: value.tipo,
      descricao: value.descricao.trim(),
      valor: amount,
      categoria: value.categoria.trim(),
      dataMovimentacao: value.dataMovimentacao,
    };
    const saving = this.editingMovement
      ? this.movementService.update(this.editingMovement.id, request)
      : this.movementService.create(request);
    saving
      .pipe(
        takeUntilDestroyed(this.destroyRef),
        finalize(() => {
          this.isSaving = false;
          this.changeDetector.markForCheck();
        }),
      )
      .subscribe({
        next: (movement) => {
          this.isSaving = false;
          this.closeEditor();
          const [year, month] = movement.dataMovimentacao.split('-').map(Number);
          this.year = year;
          this.monthIndex = month - 1;
          this.pageContext?.set(this.monthHeading);
          this.clearFilters();
          this.successMessage = this.editingMovement
            ? 'Movimentação atualizada com sucesso.'
            : 'Movimentação salva com sucesso.';
          this.loadMonth();
          afterNextRender(() => this.newMovementButton()?.nativeElement.focus(), {
            injector: this.injector,
          });
        },
        error: (error: HttpErrorResponse) => {
          if (error.status === 401) {
            void this.router.navigate(['/login']);
            return;
          }
          const apiError = error.error as ApiError | undefined;
          this.saveError =
            error.status === 0
              ? 'Não foi possível confirmar o registro. Confira sua conexão e consulte a lista antes de tentar novamente.'
              : (Object.values(apiError?.campos ?? {})[0] ??
                apiError?.mensagem ??
                'Não foi possível salvar. Tente novamente.');
        },
      });
  }

  requestDelete(movement: Movement): void {
    this.deletingMovement = movement;
    this.deleteError = '';
    this.successMessage = '';
    this.deleteOpen.set(true);
  }

  deleteMovement(): void {
    if (!this.deletingMovement || this.isDeleting) return;
    this.isDeleting = true;
    this.deleteError = '';
    this.movementService
      .delete(this.deletingMovement.id)
      .pipe(
        takeUntilDestroyed(this.destroyRef),
        finalize(() => {
          this.isDeleting = false;
          this.changeDetector.markForCheck();
        }),
      )
      .subscribe({
        next: () => {
          this.deleteOpen.set(false);
          this.successMessage = 'Movimentação excluída. Os totais foram atualizados.';
          this.loadMonth();
          afterNextRender(() => this.newMovementButton()?.nativeElement.focus(), {
            injector: this.injector,
          });
        },
        error: (error: HttpErrorResponse) => {
          if (error.status === 401) {
            void this.router.navigate(['/login']);
            return;
          }
          this.deleteError =
            error.status === 0
              ? 'Não foi possível confirmar a exclusão. Confira sua conexão e atualize a lista antes de tentar novamente.'
              : ((error.error as ApiError)?.mensagem ??
                'Não foi possível excluir. Tente novamente.');
        },
      });
  }
}
