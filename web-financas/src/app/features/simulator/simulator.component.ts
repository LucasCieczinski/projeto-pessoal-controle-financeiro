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
import {
  AbstractControl,
  NonNullableFormBuilder,
  ReactiveFormsModule,
  ValidationErrors,
  ValidatorFn,
  Validators,
} from '@angular/forms';
import { ActivatedRoute, Router, RouterLink } from '@angular/router';
import { finalize, forkJoin } from 'rxjs';
import { ApiError } from '../../core/auth/auth.models';
import { CreditCard } from '../../core/credit-cards/credit-card.models';
import { CreditCardService } from '../../core/credit-cards/credit-card.service';
import { PageContextService } from '../../core/layout/page-context.service';
import {
  IncomeSourceType,
  PaymentMethod,
  PurchaseSimulationResponse,
  ReasonSeverity,
  RecommendationOverviewResponse,
  RecommendationVerdict,
  WishlistReadiness,
} from '../../core/recommendations/recommendation.models';
import { RecommendationService } from '../../core/recommendations/recommendation.service';
import { formatAmountInput, formatMoney, parsePositiveAmount } from '../../core/utils/money';
import { WishlistPriority } from '../../core/wishlist/wishlist.models';
import { WishlistService } from '../../core/wishlist/wishlist.service';

const PERCENT_FORMATTER = new Intl.NumberFormat('pt-BR', {
  minimumFractionDigits: 2,
  maximumFractionDigits: 2,
});

const amountValidator: ValidatorFn = (control: AbstractControl): ValidationErrors | null =>
  parsePositiveAmount(String(control.value ?? '')) === null ? { amount: true } : null;

const installmentsValidator: ValidatorFn = (control: AbstractControl): ValidationErrors | null => {
  const raw = String(control.value ?? '').trim();
  if (!/^\d+$/.test(raw)) {
    return { installments: true };
  }
  const value = Number(raw);
  return Number.isInteger(value) && value >= 1 && value <= 48 ? null : { installments: true };
};

@Component({
  selector: 'app-simulator',
  imports: [ReactiveFormsModule, RouterLink],
  templateUrl: './simulator.component.html',
  styleUrl: './simulator.component.scss',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class SimulatorComponent implements OnInit {
  private readonly formBuilder = inject(NonNullableFormBuilder);
  private readonly recommendationService = inject(RecommendationService);
  private readonly creditCardService = inject(CreditCardService);
  private readonly wishlistService = inject(WishlistService);
  private readonly route = inject(ActivatedRoute);
  private readonly router = inject(Router);
  private readonly changeDetector = inject(ChangeDetectorRef);
  private readonly destroyRef = inject(DestroyRef);
  private readonly pageContext = inject(PageContextService, { optional: true });

  private loadSequence = 0;
  private initialWishlistId: string | null = null;
  private initialAutoSimulated = false;

  readonly simulationForm = this.formBuilder.group({
    desejoId: this.formBuilder.control(''),
    descricao: this.formBuilder.control('', [
      Validators.required,
      Validators.pattern(/\S/),
      Validators.maxLength(120),
    ]),
    valor: this.formBuilder.control('', [Validators.required, amountValidator]),
    formaPagamento: this.formBuilder.control<PaymentMethod>('A_VISTA', [Validators.required]),
    parcelas: this.formBuilder.control<string | number | null>('1', [installmentsValidator]),
    cartaoId: this.formBuilder.control(''),
    considerarSaldoMetas: this.formBuilder.control(false),
  });

  overview: RecommendationOverviewResponse | null = null;
  creditCards: CreditCard[] = [];
  simulationResult: PurchaseSimulationResponse | null = null;

  isLoading = true;
  isSimulating = false;
  isSavingWishlist = false;
  submitted = false;
  lastSimulatedFromWishlist = false;
  savedAsWishlist = false;

  loadError = '';
  simulationError = '';
  wishlistShortcutError = '';
  sessionError = '';
  successMessage = '';

  ngOnInit(): void {
    this.pageContext?.set('Simulador de compra');
    this.initialWishlistId = this.route.snapshot.queryParamMap.get('desejoId');
    this.loadInitialData();
  }

  get canSaveAsWishlist(): boolean {
    if (!this.simulationResult || this.lastSimulatedFromWishlist || this.savedAsWishlist) {
      return false;
    }
    return (
      this.simulationResult.veredito === 'AGUARDAR' ||
      this.simulationResult.veredito === 'COMPRAR_COM_CAUTELA'
    );
  }

  get showInstallmentsField(): boolean {
    return this.simulationForm.controls.formaPagamento.value !== 'A_VISTA';
  }

  get showCardSelector(): boolean {
    return (
      this.simulationForm.controls.formaPagamento.value === 'CARTAO_CREDITO' &&
      this.creditCards.length > 0
    );
  }

  loadInitialData(): void {
    const seq = ++this.loadSequence;
    this.isLoading = true;
    this.loadError = '';
    this.sessionError = '';
    this.changeDetector.markForCheck();

    forkJoin({
      overview: this.recommendationService.getOverview(),
      cards: this.creditCardService.listCreditCards(),
    })
      .pipe(
        finalize(() => {
          if (seq === this.loadSequence) {
            this.isLoading = false;
            this.changeDetector.markForCheck();
          }
        }),
        takeUntilDestroyed(this.destroyRef),
      )
      .subscribe({
        next: ({ overview, cards }) => {
          if (seq !== this.loadSequence) {
            return;
          }
          this.overview = overview;
          this.creditCards = cards;

          if (this.initialWishlistId && !this.initialAutoSimulated) {
            const matched = overview.desejosAvaliados.find(
              (item) => item.desejoId === this.initialWishlistId,
            );
            this.initialAutoSimulated = true;
            if (matched) {
              this.selectWishlistItem(matched, true);
              return;
            }
          }
          this.changeDetector.markForCheck();
        },
        error: (error: HttpErrorResponse) => {
          if (seq !== this.loadSequence) {
            return;
          }
          if (error.status === 401) {
            this.handleUnauthorized();
            return;
          }
          this.loadError = this.extractApiError(
            error,
            'Não foi possível carregar o panorama do simulador.',
          );
        },
      });
  }

  onPaymentMethodChange(method: PaymentMethod): void {
    this.simulationForm.controls.formaPagamento.setValue(method);
    if (method === 'A_VISTA') {
      this.simulationForm.controls.parcelas.setValue('1');
      this.simulationForm.controls.cartaoId.setValue('');
    } else {
      const current = String(this.simulationForm.controls.parcelas.value ?? '').trim();
      if (!current || current === '1') {
        this.simulationForm.controls.parcelas.setValue('6');
      }
      if (method === 'PARCELADO') {
        this.simulationForm.controls.cartaoId.setValue('');
      }
    }
    this.changeDetector.markForCheck();
  }

  onWishlistSelectionChange(desejoId: string): void {
    this.simulationForm.controls.desejoId.setValue(desejoId);
    if (!desejoId || !this.overview) {
      this.changeDetector.markForCheck();
      return;
    }
    const matched = this.overview.desejosAvaliados.find((item) => item.desejoId === desejoId);
    if (matched) {
      this.selectWishlistItem(matched, false);
    }
  }

  selectWishlistItem(item: WishlistReadiness, autoSubmit = true): void {
    const method = item.melhorFormaPagamento;
    const installments = method === 'A_VISTA' ? '1' : '6';
    this.simulationForm.patchValue({
      desejoId: item.desejoId,
      descricao: item.nome,
      valor: formatAmountInput(item.valorEstimado),
      formaPagamento: method,
      parcelas: installments,
      cartaoId: '',
    });
    this.simulationForm.markAsPristine();
    this.submitted = false;
    this.simulationError = '';
    this.changeDetector.markForCheck();

    if (autoSubmit) {
      this.simulate();
    }
  }

  simulate(): void {
    this.submitted = true;
    this.simulationError = '';
    this.wishlistShortcutError = '';
    this.successMessage = '';

    const formaPagamento = this.simulationForm.controls.formaPagamento.value;
    if (formaPagamento === 'A_VISTA') {
      this.simulationForm.controls.parcelas.setValue('1');
    }

    if (this.simulationForm.invalid || this.isSimulating) {
      this.simulationForm.markAllAsTouched();
      this.changeDetector.markForCheck();
      return;
    }

    const raw = this.simulationForm.getRawValue();
    const valor = parsePositiveAmount(raw.valor);
    const parcelas = formaPagamento === 'A_VISTA' ? 1 : Number(String(raw.parcelas ?? '').trim());
    if (valor === null || !Number.isInteger(parcelas) || parcelas < 1 || parcelas > 48) {
      this.simulationForm.markAllAsTouched();
      this.changeDetector.markForCheck();
      return;
    }

    const desejoId = raw.desejoId.trim() || null;
    const cartaoId =
      formaPagamento === 'CARTAO_CREDITO' && raw.cartaoId.trim() ? raw.cartaoId.trim() : null;

    this.isSimulating = true;
    this.changeDetector.markForCheck();

    this.recommendationService
      .simulate({
        desejoId,
        descricao: raw.descricao.trim(),
        valor,
        formaPagamento,
        parcelas,
        cartaoId,
        considerarSaldoMetas: raw.considerarSaldoMetas,
      })
      .pipe(
        finalize(() => {
          this.isSimulating = false;
          this.changeDetector.markForCheck();
        }),
        takeUntilDestroyed(this.destroyRef),
      )
      .subscribe({
        next: (response) => {
          this.simulationResult = response;
          this.lastSimulatedFromWishlist = Boolean(desejoId);
          this.savedAsWishlist = false;
        },
        error: (error: HttpErrorResponse) => {
          if (error.status === 401) {
            this.handleUnauthorized();
            return;
          }
          this.simulationError = this.extractApiError(
            error,
            'Não foi possível simular esta compra agora.',
          );
        },
      });
  }

  saveResultAsWishlist(): void {
    if (!this.simulationResult || !this.canSaveAsWishlist || this.isSavingWishlist) {
      return;
    }

    const result = this.simulationResult;
    const note = `Simulado em ${result.formaPagamento === 'A_VISTA' ? 'à vista' : `${result.parcelas}x`} (${this.verdictLabel(result.veredito)}, score ${result.scoreSaudeCompra}/100).`;

    this.isSavingWishlist = true;
    this.wishlistShortcutError = '';
    this.successMessage = '';
    this.changeDetector.markForCheck();

    this.wishlistService
      .createItem({
        nome: result.descricao,
        valorEstimado: result.valor,
        prioridade: 'MEDIA',
        status: 'DESEJADO',
        observacao: note.slice(0, 255),
      })
      .pipe(
        finalize(() => {
          this.isSavingWishlist = false;
          this.changeDetector.markForCheck();
        }),
        takeUntilDestroyed(this.destroyRef),
      )
      .subscribe({
        next: (created) => {
          this.savedAsWishlist = true;
          this.successMessage = `"${created.nome}" adicionado à sua Lista de Desejos.`;
          this.refreshOverviewAfterSave();
        },
        error: (error: HttpErrorResponse) => {
          if (error.status === 401) {
            this.handleUnauthorized();
            return;
          }
          this.wishlistShortcutError = this.extractApiError(
            error,
            'Não foi possível salvar o item na lista de desejos.',
          );
        },
      });
  }

  fieldInvalid(name: 'descricao' | 'valor' | 'parcelas'): boolean {
    const control = this.simulationForm.controls[name];
    return control.invalid && (control.touched || this.submitted);
  }

  formatMoney(value: number): string {
    return formatMoney(value);
  }

  formatPercent(value: number): string {
    return `${PERCENT_FORMATTER.format(value)}%`;
  }

  verdictLabel(verdict: RecommendationVerdict): string {
    switch (verdict) {
      case 'COMPRAR_A_VISTA':
        return 'Comprar à vista';
      case 'COMPRAR_PARCELADO':
        return 'Comprar parcelado';
      case 'COMPRAR_COM_CAUTELA':
        return 'Comprar com cautela';
      case 'AGUARDAR':
        return 'Aguardar';
    }
  }

  verdictModifier(verdict: RecommendationVerdict): string {
    switch (verdict) {
      case 'COMPRAR_A_VISTA':
        return 'cash';
      case 'COMPRAR_PARCELADO':
        return 'installment';
      case 'COMPRAR_COM_CAUTELA':
        return 'caution';
      case 'AGUARDAR':
        return 'wait';
    }
  }

  paymentMethodLabel(method: PaymentMethod): string {
    switch (method) {
      case 'A_VISTA':
        return 'À vista';
      case 'PARCELADO':
        return 'Parcelado';
      case 'CARTAO_CREDITO':
        return 'Cartão de crédito';
    }
  }

  incomeSourceLabel(source: IncomeSourceType): string {
    switch (source) {
      case 'RENDAS_ATIVAS':
        return 'Rendas fixas ativas';
      case 'HISTORICO_MOVIMENTACOES':
        return 'Média das entradas (3 meses)';
      case 'SEM_DADOS':
        return 'Sem renda cadastrada';
    }
  }

  priorityLabel(priority: WishlistPriority): string {
    switch (priority) {
      case 'ALTA':
        return 'Alta';
      case 'MEDIA':
        return 'Média';
      case 'BAIXA':
        return 'Baixa';
    }
  }

  severityLabel(severity: ReasonSeverity): string {
    switch (severity) {
      case 'POSITIVO':
        return 'Favorável';
      case 'ATENCAO':
        return 'Atenção';
      case 'BLOQUEIO':
        return 'Restrição';
    }
  }

  private refreshOverviewAfterSave(): void {
    this.recommendationService
      .getOverview()
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe({
        next: (overview) => {
          this.overview = overview;
          this.changeDetector.markForCheck();
        },
        error: () => {
          // Mantém o estado atual caso a atualização secundária falhe silenciosamente.
        },
      });
  }

  private handleUnauthorized(): void {
    this.sessionError = 'Sua sessão expirou. Redirecionando para o login...';
    this.changeDetector.markForCheck();
    void this.router.navigate(['/login']);
  }

  private extractApiError(error: HttpErrorResponse, fallback: string): string {
    if (error.status === 0) {
      return 'Não foi possível conectar ao servidor. Verifique se a API está em execução.';
    }
    const payload = error.error as ApiError | null;
    if (payload?.campos && typeof payload.campos === 'object') {
      const firstFieldError = Object.values(payload.campos)[0];
      if (firstFieldError) {
        return firstFieldError;
      }
    }
    return payload?.mensagem || fallback;
  }
}
