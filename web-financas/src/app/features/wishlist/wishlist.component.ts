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
import { ActivatedRoute, Router, RouterLink } from '@angular/router';
import { finalize } from 'rxjs';
import { ApiError } from '../../core/auth/auth.models';
import { AuthService } from '../../core/auth/auth.service';
import { PageContextService } from '../../core/layout/page-context.service';
import {
  formatAmountInput,
  formatMoney,
  parsePositiveAmount,
  toCents,
} from '../../core/utils/money';
import {
  WishlistItem,
  WishlistPriority,
  WishlistStatus,
} from '../../core/wishlist/wishlist.models';
import { WishlistService } from '../../core/wishlist/wishlist.service';
import { ModalComponent } from '../../shared/modal/modal.component';

export type WishlistStatusFilter = 'TODOS' | WishlistStatus;
export type WishlistPriorityFilter = 'TODAS' | WishlistPriority;

const amountValidator: ValidatorFn = (control: AbstractControl): ValidationErrors | null =>
  parsePositiveAmount(String(control.value ?? '')) === null ? { amount: true } : null;

@Component({
  selector: 'app-wishlist',
  imports: [ReactiveFormsModule, ModalComponent, RouterLink],
  templateUrl: './wishlist.component.html',
  styleUrl: './wishlist.component.scss',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class WishlistComponent implements OnInit {
  readonly itemEditorOpen = signal(false);
  readonly itemDeleteOpen = signal(false);
  readonly statusFilter = signal<WishlistStatusFilter>('TODOS');
  readonly priorityFilter = signal<WishlistPriorityFilter>('TODAS');

  editingItem?: WishlistItem;
  deletingItem?: WishlistItem;

  private readonly itemFormElement = viewChild<ElementRef<HTMLFormElement>>('itemFormElement');

  private readonly formBuilder = inject(NonNullableFormBuilder);
  private readonly wishlistService = inject(WishlistService);
  private readonly authService = inject(AuthService);
  private readonly router = inject(Router);
  private readonly changeDetector = inject(ChangeDetectorRef);
  private readonly destroyRef = inject(DestroyRef);
  private readonly pageContext = inject(PageContextService, { optional: true });
  private loadSequence = 0;

  readonly itemForm = this.formBuilder.group({
    nome: this.formBuilder.control('', [
      Validators.required,
      Validators.pattern(/\S/),
      Validators.maxLength(120),
    ]),
    valorEstimado: this.formBuilder.control('', [Validators.required, amountValidator]),
    prioridade: this.formBuilder.control<WishlistPriority>('MEDIA', [Validators.required]),
    status: this.formBuilder.control<WishlistStatus>('DESEJADO', [Validators.required]),
    observacao: this.formBuilder.control('', [Validators.maxLength(255)]),
  });

  items: WishlistItem[] = [];

  isLoading = true;
  isSavingItem = false;
  isDeletingItem = false;
  purchasingItemId = '';

  itemSubmitted = false;

  loadError = '';
  itemSaveError = '';
  itemDeleteError = '';
  sessionError = '';
  successMessage = '';

  ngOnInit(): void {
    this.pageContext?.set('Lista de desejos');
    this.loadItems();
  }

  get pendingItems(): WishlistItem[] {
    return this.items.filter((item) => item.status === 'DESEJADO');
  }

  get purchasedItems(): WishlistItem[] {
    return this.items.filter((item) => item.status === 'COMPRADO');
  }

  get totalDesiredCents(): number {
    return this.pendingItems.reduce((sum, item) => sum + toCents(item.valorEstimado), 0);
  }

  get totalDesiredAmount(): number {
    return this.totalDesiredCents / 100;
  }

  get highPriorityPendingCount(): number {
    return this.pendingItems.filter((item) => item.prioridade === 'ALTA').length;
  }

  get purchasedTotalCents(): number {
    return this.purchasedItems.reduce((sum, item) => sum + toCents(item.valorEstimado), 0);
  }

  get purchasedTotalAmount(): number {
    return this.purchasedTotalCents / 100;
  }

  get purchasedCount(): number {
    return this.purchasedItems.length;
  }

  get filteredItems(): WishlistItem[] {
    const status = this.statusFilter();
    const priority = this.priorityFilter();
    return this.items.filter(
      (item) =>
        (status === 'TODOS' || item.status === status) &&
        (priority === 'TODAS' || item.prioridade === priority),
    );
  }

  setStatusFilter(filter: WishlistStatusFilter): void {
    this.statusFilter.set(filter);
  }

  setPriorityFilter(filter: WishlistPriorityFilter): void {
    this.priorityFilter.set(filter);
  }

  resetFilters(): void {
    this.statusFilter.set('TODOS');
    this.priorityFilter.set('TODAS');
  }

  statusLabel(status: WishlistStatus): string {
    switch (status) {
      case 'DESEJADO':
        return 'Desejado';
      case 'COMPRADO':
        return 'Comprado';
      case 'CANCELADO':
        return 'Cancelado';
    }
  }

  priorityLabel(priority: WishlistPriority): string {
    switch (priority) {
      case 'ALTA':
        return 'Prioridade alta';
      case 'MEDIA':
        return 'Prioridade média';
      case 'BAIXA':
        return 'Prioridade baixa';
    }
  }

  formatMoney(value: number): string {
    return formatMoney(value);
  }

  formatEstimatedAmountField(): void {
    const amount = parsePositiveAmount(this.itemForm.controls.valorEstimado.value);
    if (amount === null) return;
    this.itemForm.controls.valorEstimado.setValue(formatAmountInput(amount));
  }

  itemFieldInvalid(name: 'nome' | 'valorEstimado' | 'observacao'): boolean {
    const control = this.itemForm.controls[name];
    return control.invalid && (control.touched || this.itemSubmitted);
  }

  loadItems(): void {
    const sequence = ++this.loadSequence;
    this.isLoading = true;
    this.loadError = '';
    this.wishlistService
      .listItems()
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe({
        next: (items) => {
          if (sequence !== this.loadSequence) return;
          this.items = items;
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
              ? 'Não conseguimos carregar sua lista de desejos. Confira sua conexão e tente novamente.'
              : 'Não foi possível carregar sua lista de desejos agora. Tente novamente.';
        },
      });
  }

  openItemEditor(item?: WishlistItem): void {
    this.editingItem = item;
    this.successMessage = '';
    this.itemForm.reset({
      nome: item?.nome ?? '',
      valorEstimado: item ? item.valorEstimado.toFixed(2).replace('.', ',') : '',
      prioridade: item?.prioridade ?? 'MEDIA',
      status: item?.status ?? 'DESEJADO',
      observacao: item?.observacao ?? '',
    });
    this.itemSubmitted = false;
    this.itemSaveError = '';
    this.itemEditorOpen.set(true);
  }

  closeItemEditor(): void {
    if (this.isSavingItem) return;
    this.itemEditorOpen.set(false);
    this.itemSaveError = '';
  }

  saveItem(): void {
    if (this.isSavingItem) return;
    this.itemSubmitted = true;
    this.itemSaveError = '';
    if (this.itemForm.invalid) {
      this.itemForm.markAllAsTouched();
      this.itemFormElement()
        ?.nativeElement.querySelector<HTMLElement>(
          'input.ng-invalid, textarea.ng-invalid, select.ng-invalid',
        )
        ?.focus();
      return;
    }

    const value = this.itemForm.getRawValue();
    const valorEstimado = parsePositiveAmount(value.valorEstimado);
    if (valorEstimado === null) return;

    const obsLimpa = value.observacao.trim();
    const request = {
      nome: value.nome.trim(),
      valorEstimado,
      prioridade: value.prioridade,
      status: value.status,
      observacao: obsLimpa ? obsLimpa : null,
    };

    this.isSavingItem = true;
    const action$ = this.editingItem
      ? this.wishlistService.updateItem(this.editingItem.id, request)
      : this.wishlistService.createItem(request);

    action$
      .pipe(
        takeUntilDestroyed(this.destroyRef),
        finalize(() => {
          this.isSavingItem = false;
          this.changeDetector.markForCheck();
        }),
      )
      .subscribe({
        next: () => {
          this.isSavingItem = false;
          this.closeItemEditor();
          this.successMessage = this.editingItem
            ? 'Desejo atualizado com sucesso.'
            : 'Desejo adicionado à lista com sucesso.';
          this.loadItems();
        },
        error: (error: HttpErrorResponse) => {
          if (error.status === 401) {
            void this.router.navigate(['/login']);
            return;
          }
          const apiError = error.error as ApiError | undefined;
          this.itemSaveError =
            error.status === 0
              ? 'Não foi possível confirmar o registro. Confira sua conexão e tente novamente.'
              : (Object.values(apiError?.campos ?? {})[0] ??
                apiError?.mensagem ??
                'Não foi possível salvar o desejo. Tente novamente.');
        },
      });
  }

  markAsPurchased(item: WishlistItem): void {
    if (this.purchasingItemId || item.status !== 'DESEJADO') return;
    this.purchasingItemId = item.id;
    this.sessionError = '';
    this.successMessage = '';
    this.wishlistService
      .markAsPurchased(item.id)
      .pipe(
        takeUntilDestroyed(this.destroyRef),
        finalize(() => {
          this.purchasingItemId = '';
          this.changeDetector.markForCheck();
        }),
      )
      .subscribe({
        next: (updated) => {
          this.items = this.items.map((current) => (current.id === updated.id ? updated : current));
          this.successMessage = `"${updated.nome}" marcado como comprado!`;
        },
        error: (error: HttpErrorResponse) => {
          if (error.status === 401) {
            void this.router.navigate(['/login']);
            return;
          }
          const apiError = error.error as ApiError | undefined;
          this.sessionError =
            error.status === 0
              ? 'Não foi possível atualizar o desejo. Confira sua conexão e tente novamente.'
              : (apiError?.mensagem ?? 'Não foi possível marcar o desejo como comprado.');
        },
      });
  }

  requestDeleteItem(item: WishlistItem): void {
    this.deletingItem = item;
    this.itemDeleteError = '';
    this.successMessage = '';
    this.itemDeleteOpen.set(true);
  }

  deleteItem(): void {
    if (!this.deletingItem || this.isDeletingItem) return;
    this.isDeletingItem = true;
    this.itemDeleteError = '';
    this.wishlistService
      .deleteItem(this.deletingItem.id)
      .pipe(
        takeUntilDestroyed(this.destroyRef),
        finalize(() => {
          this.isDeletingItem = false;
          this.changeDetector.markForCheck();
        }),
      )
      .subscribe({
        next: () => {
          this.itemDeleteOpen.set(false);
          this.successMessage = 'Desejo excluído com sucesso.';
          this.loadItems();
        },
        error: (error: HttpErrorResponse) => {
          if (error.status === 401) {
            void this.router.navigate(['/login']);
            return;
          }
          this.itemDeleteError =
            error.status === 0
              ? 'Não foi possível confirmar a exclusão. Confira sua conexão e tente novamente.'
              : ((error.error as ApiError)?.mensagem ??
                'Não foi possível excluir o desejo. Tente novamente.');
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
}
