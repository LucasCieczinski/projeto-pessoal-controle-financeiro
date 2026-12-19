package peres.lucas.apifinanceira.application.usecase;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import peres.lucas.apifinanceira.application.dto.CardSuggestionDto;
import peres.lucas.apifinanceira.application.dto.FinancialImpactDto;
import peres.lucas.apifinanceira.application.dto.FinancialPanoramaDto;
import peres.lucas.apifinanceira.application.dto.PurchaseScenarioDto;
import peres.lucas.apifinanceira.application.dto.PurchaseSimulationRequestDto;
import peres.lucas.apifinanceira.application.dto.PurchaseSimulationResponseDto;
import peres.lucas.apifinanceira.application.dto.RecommendationOverviewResponseDto;
import peres.lucas.apifinanceira.application.dto.RecommendationReasonDto;
import peres.lucas.apifinanceira.application.dto.WishlistReadinessDto;
import peres.lucas.apifinanceira.domain.exception.CreditCardNotFoundException;
import peres.lucas.apifinanceira.domain.exception.UserNotFoundException;
import peres.lucas.apifinanceira.domain.exception.WishlistItemNotFoundException;
import peres.lucas.apifinanceira.domain.model.CardSuggestion;
import peres.lucas.apifinanceira.domain.model.CreditCard;
import peres.lucas.apifinanceira.domain.model.FinancialImpact;
import peres.lucas.apifinanceira.domain.model.FinancialSnapshot;
import peres.lucas.apifinanceira.domain.model.MonthlyMovementTotal;
import peres.lucas.apifinanceira.domain.model.MovementTotals;
import peres.lucas.apifinanceira.domain.model.MovementType;
import peres.lucas.apifinanceira.domain.model.PurchaseScenario;
import peres.lucas.apifinanceira.domain.model.PurchaseSimulationInput;
import peres.lucas.apifinanceira.domain.model.PurchaseSimulationResult;
import peres.lucas.apifinanceira.domain.model.RecommendationReason;
import peres.lucas.apifinanceira.domain.model.User;
import peres.lucas.apifinanceira.domain.model.WishlistItem;
import peres.lucas.apifinanceira.domain.model.WishlistReadiness;
import peres.lucas.apifinanceira.domain.port.CreditCardRepositoryPort;
import peres.lucas.apifinanceira.domain.port.DebtRepositoryPort;
import peres.lucas.apifinanceira.domain.port.GoalRepositoryPort;
import peres.lucas.apifinanceira.domain.port.IncomeRepositoryPort;
import peres.lucas.apifinanceira.domain.port.MovementRepositoryPort;
import peres.lucas.apifinanceira.domain.port.RecurringExpenseRepositoryPort;
import peres.lucas.apifinanceira.domain.port.TelemetryPort;
import peres.lucas.apifinanceira.domain.port.UserRepositoryPort;
import peres.lucas.apifinanceira.domain.port.WishlistRepositoryPort;
import peres.lucas.apifinanceira.domain.service.PurchaseRecommendationEngine;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Clock;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.List;
import java.util.Objects;
import java.util.UUID;

@Service
public class PurchaseRecommendationUseCase {

    private static final BigDecimal TRES = new BigDecimal("3");

    private final UserRepositoryPort userRepository;
    private final MovementRepositoryPort movementRepository;
    private final IncomeRepositoryPort incomeRepository;
    private final RecurringExpenseRepositoryPort recurringExpenseRepository;
    private final DebtRepositoryPort debtRepository;
    private final CreditCardRepositoryPort creditCardRepository;
    private final GoalRepositoryPort goalRepository;
    private final WishlistRepositoryPort wishlistRepository;
    private final TelemetryPort telemetryPort;
    private final Clock clock;
    private final PurchaseRecommendationEngine engine = new PurchaseRecommendationEngine();

    @Autowired
    public PurchaseRecommendationUseCase(UserRepositoryPort userRepository,
                                         MovementRepositoryPort movementRepository,
                                         IncomeRepositoryPort incomeRepository,
                                         RecurringExpenseRepositoryPort recurringExpenseRepository,
                                         DebtRepositoryPort debtRepository,
                                         CreditCardRepositoryPort creditCardRepository,
                                         GoalRepositoryPort goalRepository,
                                         WishlistRepositoryPort wishlistRepository,
                                         TelemetryPort telemetryPort) {
        this(
                userRepository,
                movementRepository,
                incomeRepository,
                recurringExpenseRepository,
                debtRepository,
                creditCardRepository,
                goalRepository,
                wishlistRepository,
                telemetryPort,
                Clock.systemDefaultZone()
        );
    }

    PurchaseRecommendationUseCase(UserRepositoryPort userRepository,
                                  MovementRepositoryPort movementRepository,
                                  IncomeRepositoryPort incomeRepository,
                                  RecurringExpenseRepositoryPort recurringExpenseRepository,
                                  DebtRepositoryPort debtRepository,
                                  CreditCardRepositoryPort creditCardRepository,
                                  GoalRepositoryPort goalRepository,
                                  WishlistRepositoryPort wishlistRepository,
                                  TelemetryPort telemetryPort,
                                  Clock clock) {
        this.userRepository = userRepository;
        this.movementRepository = movementRepository;
        this.incomeRepository = incomeRepository;
        this.recurringExpenseRepository = recurringExpenseRepository;
        this.debtRepository = debtRepository;
        this.creditCardRepository = creditCardRepository;
        this.goalRepository = goalRepository;
        this.wishlistRepository = wishlistRepository;
        this.telemetryPort = telemetryPort != null ? telemetryPort : TelemetryPort.noop();
        this.clock = Objects.requireNonNull(clock);
    }

    @Transactional(readOnly = true)
    public RecommendationOverviewResponseDto obterPanorama(String email) {
        UUID userId = resolveUserId(email);
        LocalDate referencia = LocalDate.now(clock);
        List<CreditCard> cards = creditCardRepository.findByUserId(userId);
        FinancialSnapshot snapshot = loadSnapshot(userId, referencia, cards);
        List<RecommendationReasonDto> alertas = engine.buildOverviewAlerts(snapshot).stream()
                .map(this::toReasonDto)
                .toList();
        List<WishlistReadinessDto> desejos = engine.evaluateWishlist(
                        snapshot,
                        wishlistRepository.findByUserId(userId),
                        cards
                ).stream()
                .map(this::toWishlistReadinessDto)
                .toList();

        telemetryPort.recordFinancialOperation("recommendation", "overview");
        return new RecommendationOverviewResponseDto(
                snapshot.dataReferencia(),
                toPanoramaDto(snapshot),
                alertas,
                desejos
        );
    }

    @Transactional(readOnly = true)
    public PurchaseSimulationResponseDto simular(PurchaseSimulationRequestDto request, String email) {
        UUID userId = resolveUserId(email);
        WishlistItem wishlistItem = null;
        if (request.desejoId() != null) {
            wishlistItem = wishlistRepository.findByIdAndUserId(request.desejoId(), userId)
                    .orElseThrow(WishlistItemNotFoundException::new);
        }

        CreditCard selectedCard = null;
        if (request.cartaoId() != null) {
            selectedCard = creditCardRepository.findByIdAndUserId(request.cartaoId(), userId)
                    .orElseThrow(CreditCardNotFoundException::new);
        }

        String descricao = resolveDescricao(request.descricao(), wishlistItem);
        BigDecimal valor = request.valor() != null
                ? request.valor()
                : (wishlistItem != null ? wishlistItem.getValorEstimado() : null);
        int parcelas = request.parcelas() != null ? request.parcelas() : 1;
        boolean considerarSaldoMetas = Boolean.TRUE.equals(request.considerarSaldoMetas());

        PurchaseSimulationInput input = new PurchaseSimulationInput(
                descricao,
                valor,
                request.formaPagamento(),
                parcelas,
                request.cartaoId(),
                considerarSaldoMetas
        );

        LocalDate referencia = LocalDate.now(clock);
        List<CreditCard> cards = creditCardRepository.findByUserId(userId);
        FinancialSnapshot snapshot = loadSnapshot(userId, referencia, cards);
        PurchaseSimulationResult result = engine.simulate(snapshot, input, cards, selectedCard);

        telemetryPort.recordFinancialOperation("recommendation", "simulate");
        return toSimulationResponseDto(result);
    }

    private FinancialSnapshot loadSnapshot(UUID userId, LocalDate referencia, List<CreditCard> cards) {
        YearMonth refYm = YearMonth.from(referencia);
        LocalDate monthStart = refYm.atDay(1);
        LocalDate endExclusive = refYm.plusMonths(1).atDay(1);

        BigDecimal saldoAcumulado = calculateAccumulatedBalance(userId, monthStart, endExclusive);
        BigDecimal mediaEntradas3Meses = calculateAverageIncomeLast3Months(userId, refYm, endExclusive);

        return engine.buildSnapshot(
                referencia,
                saldoAcumulado,
                mediaEntradas3Meses,
                incomeRepository.findByUserId(userId),
                recurringExpenseRepository.findByUserId(userId),
                debtRepository.findByUserId(userId),
                goalRepository.findByUserId(userId),
                cards
        );
    }

    private BigDecimal calculateAccumulatedBalance(UUID userId, LocalDate monthStart, LocalDate endExclusive) {
        BigDecimal balance = BigDecimal.ZERO;
        for (MovementTotals totals : movementRepository.summarize(userId, monthStart, endExclusive)) {
            if (totals.total() == null) {
                continue;
            }
            balance = totals.tipo() == MovementType.ENTRADA
                    ? balance.add(totals.total())
                    : balance.subtract(totals.total());
        }
        return balance;
    }

    private BigDecimal calculateAverageIncomeLast3Months(UUID userId, YearMonth refYm, LocalDate endExclusive) {
        LocalDate start = refYm.minusMonths(2).atDay(1);
        BigDecimal totalEntries = BigDecimal.ZERO;
        for (MonthlyMovementTotal monthly : movementRepository.summarizeByMonth(userId, start, endExclusive)) {
            totalEntries = totalEntries.add(monthly.entradas());
        }
        return totalEntries.divide(TRES, 2, RoundingMode.HALF_UP);
    }

    private UUID resolveUserId(String email) {
        User user = userRepository.findByEmail(email)
                .orElseThrow(() -> new UserNotFoundException("Usuário não encontrado"));
        return user.getId();
    }

    private String resolveDescricao(String requestDescricao, WishlistItem wishlistItem) {
        if (requestDescricao != null && !requestDescricao.trim().isEmpty()) {
            return requestDescricao;
        }
        return wishlistItem != null ? wishlistItem.getNome() : null;
    }

    private FinancialPanoramaDto toPanoramaDto(FinancialSnapshot snapshot) {
        return new FinancialPanoramaDto(
                snapshot.saldoAcumulado(),
                snapshot.totalReservadoMetas(),
                snapshot.caixaLivre(),
                snapshot.reservaMinimaRecomendada(),
                snapshot.rendaMensalBase(),
                snapshot.origemRenda(),
                snapshot.gastosFixosMensais(),
                snapshot.parcelasDividasMensais(),
                snapshot.aporteMensalMetas(),
                snapshot.margemMensalLivre(),
                snapshot.margemMensalAposMetas(),
                snapshot.comprometimentoAtualPct(),
                snapshot.possuiDividaAtrasada(),
                snapshot.dividasAtrasadasCount(),
                snapshot.limiteTotalCartoes()
        );
    }

    private RecommendationReasonDto toReasonDto(RecommendationReason reason) {
        return new RecommendationReasonDto(reason.severidade(), reason.codigo(), reason.mensagem());
    }

    private WishlistReadinessDto toWishlistReadinessDto(WishlistReadiness item) {
        return new WishlistReadinessDto(
                item.desejoId(),
                item.nome(),
                item.valorEstimado(),
                item.prioridade(),
                item.vereditoSugerido(),
                item.scoreSaudeCompra(),
                item.melhorFormaPagamento(),
                item.mesesParaEconomizar(),
                item.resumo()
        );
    }

    private PurchaseSimulationResponseDto toSimulationResponseDto(PurchaseSimulationResult result) {
        FinancialImpact impact = result.impactoFinanceiro();
        FinancialImpactDto impactDto = new FinancialImpactDto(
                impact.caixaLivreAntes(),
                impact.caixaLivreDepoisAvista(),
                impact.margemMensalAntes(),
                impact.margemMensalDepois(),
                impact.comprometimentoAtualPct(),
                impact.comprometimentoProjetadoPct()
        );

        List<PurchaseScenarioDto> scenarioDtos = result.cenariosAlternativos().stream()
                .map(this::toScenarioDto)
                .toList();

        CardSuggestion card = result.melhorCartao();
        CardSuggestionDto cardDto = card == null ? null : new CardSuggestionDto(
                card.cartaoId(),
                card.nomeCartao(),
                card.limiteNominal(),
                card.melhorDiaCompra(),
                card.diasAteVencimentoEstimado(),
                card.observacao()
        );

        return new PurchaseSimulationResponseDto(
                result.descricao(),
                result.valor(),
                result.formaPagamento(),
                result.parcelas(),
                result.valorParcela(),
                result.considerarSaldoMetas(),
                result.veredito(),
                result.scoreSaudeCompra(),
                result.titulo(),
                result.resumo(),
                result.mesesParaEconomizar(),
                result.motivos().stream().map(this::toReasonDto).toList(),
                impactDto,
                scenarioDtos,
                cardDto,
                toPanoramaDto(result.panoramaAtual())
        );
    }

    private PurchaseScenarioDto toScenarioDto(PurchaseScenario scenario) {
        return new PurchaseScenarioDto(
                scenario.rotulo(),
                scenario.formaPagamento(),
                scenario.parcelas(),
                scenario.valorParcela(),
                scenario.veredito(),
                scenario.observacao()
        );
    }
}
