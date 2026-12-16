package peres.lucas.apifinanceira.application.usecase;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import peres.lucas.apifinanceira.application.dto.PurchaseSimulationRequestDto;
import peres.lucas.apifinanceira.application.dto.PurchaseSimulationResponseDto;
import peres.lucas.apifinanceira.application.dto.RecommendationOverviewResponseDto;
import peres.lucas.apifinanceira.domain.exception.CreditCardNotFoundException;
import peres.lucas.apifinanceira.domain.exception.InvalidRequestException;
import peres.lucas.apifinanceira.domain.exception.UserNotFoundException;
import peres.lucas.apifinanceira.domain.exception.WishlistItemNotFoundException;
import peres.lucas.apifinanceira.domain.model.CreditCard;
import peres.lucas.apifinanceira.domain.model.Income;
import peres.lucas.apifinanceira.domain.model.IncomeSourceType;
import peres.lucas.apifinanceira.domain.model.MonthlyMovementTotal;
import peres.lucas.apifinanceira.domain.model.MovementTotals;
import peres.lucas.apifinanceira.domain.model.MovementType;
import peres.lucas.apifinanceira.domain.model.PaymentMethod;
import peres.lucas.apifinanceira.domain.model.RecommendationVerdict;
import peres.lucas.apifinanceira.domain.model.RecurringExpense;
import peres.lucas.apifinanceira.domain.model.User;
import peres.lucas.apifinanceira.domain.model.WishlistItem;
import peres.lucas.apifinanceira.domain.model.WishlistPriority;
import peres.lucas.apifinanceira.domain.model.WishlistStatus;
import peres.lucas.apifinanceira.domain.port.CreditCardRepositoryPort;
import peres.lucas.apifinanceira.domain.port.DebtRepositoryPort;
import peres.lucas.apifinanceira.domain.port.GoalRepositoryPort;
import peres.lucas.apifinanceira.domain.port.IncomeRepositoryPort;
import peres.lucas.apifinanceira.domain.port.MovementRepositoryPort;
import peres.lucas.apifinanceira.domain.port.RecurringExpenseRepositoryPort;
import peres.lucas.apifinanceira.domain.port.TelemetryPort;
import peres.lucas.apifinanceira.domain.port.UserRepositoryPort;
import peres.lucas.apifinanceira.domain.port.WishlistRepositoryPort;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class PurchaseRecommendationUseCaseTest {

    private static final UUID USER_ID = UUID.randomUUID();
    private static final String EMAIL = "ana@teste.com";
    private static final Clock FIXED_CLOCK = Clock.fixed(Instant.parse("2026-12-15T12:00:00Z"), ZoneOffset.UTC);

    @Mock
    private UserRepositoryPort userRepository;
    @Mock
    private MovementRepositoryPort movementRepository;
    @Mock
    private IncomeRepositoryPort incomeRepository;
    @Mock
    private RecurringExpenseRepositoryPort recurringExpenseRepository;
    @Mock
    private DebtRepositoryPort debtRepository;
    @Mock
    private CreditCardRepositoryPort creditCardRepository;
    @Mock
    private GoalRepositoryPort goalRepository;
    @Mock
    private WishlistRepositoryPort wishlistRepository;
    @Mock
    private TelemetryPort telemetryPort;

    private PurchaseRecommendationUseCase useCase;

    @BeforeEach
    void setUp() {
        useCase = new PurchaseRecommendationUseCase(
                userRepository,
                movementRepository,
                incomeRepository,
                recurringExpenseRepository,
                debtRepository,
                creditCardRepository,
                goalRepository,
                wishlistRepository,
                telemetryPort,
                FIXED_CLOCK
        );
    }

    @Test
    void obterPanoramaUsaFallbackDeTresMesesEAvaliaDesejos() {
        stubUser();
        when(movementRepository.summarize(eq(USER_ID), eq(LocalDate.of(2026, 12, 1)), eq(LocalDate.of(2027, 1, 1))))
                .thenReturn(List.of(
                        new MovementTotals(MovementType.ENTRADA, new BigDecimal("9000.00"), new BigDecimal("3000.00"), 1, 3),
                        new MovementTotals(MovementType.SAIDA, new BigDecimal("4000.00"), new BigDecimal("1000.00"), 1, 3)
                ));
        when(movementRepository.summarizeByMonth(eq(USER_ID), eq(LocalDate.of(2026, 10, 1)), eq(LocalDate.of(2027, 1, 1))))
                .thenReturn(List.of(
                        new MonthlyMovementTotal(2026, 10, new BigDecimal("3000.00"), BigDecimal.ZERO),
                        new MonthlyMovementTotal(2026, 11, new BigDecimal("3000.00"), BigDecimal.ZERO),
                        new MonthlyMovementTotal(2026, 12, new BigDecimal("3000.00"), BigDecimal.ZERO)
                ));
        when(incomeRepository.findByUserId(USER_ID)).thenReturn(List.of());
        when(recurringExpenseRepository.findByUserId(USER_ID))
                .thenReturn(List.of(new RecurringExpense(UUID.randomUUID(), USER_ID, "Aluguel", new BigDecimal("1200.00"), 5, true)));
        when(debtRepository.findByUserId(USER_ID)).thenReturn(List.of());
        when(goalRepository.findByUserId(USER_ID)).thenReturn(List.of());
        when(creditCardRepository.findByUserId(USER_ID)).thenReturn(List.of());
        WishlistItem item = new WishlistItem(UUID.randomUUID(), USER_ID, "Teclado", new BigDecimal("500.00"),
                WishlistPriority.ALTA, WishlistStatus.DESEJADO, null, LocalDateTime.now());
        when(wishlistRepository.findByUserId(USER_ID)).thenReturn(List.of(item));

        RecommendationOverviewResponseDto overview = useCase.obterPanorama(EMAIL);

        assertThat(overview.dataReferencia()).isEqualTo(LocalDate.of(2026, 12, 15));
        assertThat(overview.panoramaAtual().saldoAcumulado()).isEqualByComparingTo("5000.00");
        assertThat(overview.panoramaAtual().origemRenda()).isEqualTo(IncomeSourceType.HISTORICO_MOVIMENTACOES);
        assertThat(overview.panoramaAtual().rendaMensalBase()).isEqualByComparingTo("3000.00");
        assertThat(overview.desejosAvaliados()).hasSize(1);
        assertThat(overview.alertas()).anyMatch(a -> "RENDA_ESTIMADA_HISTORICO".equals(a.codigo()));
        verify(telemetryPort).recordFinancialOperation("recommendation", "overview");
    }

    @Test
    void simularComDesejoIdECartaoIdHerdaNomeValorERegistraTelemetria() {
        stubUser();
        UUID desejoId = UUID.randomUUID();
        UUID cartaoId = UUID.randomUUID();

        WishlistItem item = new WishlistItem(desejoId, USER_ID, "Monitor Ultrawide", new BigDecimal("2400.00"),
                WishlistPriority.ALTA, WishlistStatus.DESEJADO, null, LocalDateTime.now());
        CreditCard card = new CreditCard(cartaoId, USER_ID, "Cartão Principal", new BigDecimal("5000.00"), 10, 17);

        when(wishlistRepository.findByIdAndUserId(desejoId, USER_ID)).thenReturn(Optional.of(item));
        when(creditCardRepository.findByIdAndUserId(cartaoId, USER_ID)).thenReturn(Optional.of(card));
        when(creditCardRepository.findByUserId(USER_ID)).thenReturn(List.of(card));
        when(movementRepository.summarize(eq(USER_ID), any(), any()))
                .thenReturn(List.of(new MovementTotals(MovementType.ENTRADA, new BigDecimal("4000.00"), new BigDecimal("4000.00"), 1, 1)));
        when(movementRepository.summarizeByMonth(eq(USER_ID), any(), any())).thenReturn(List.of());
        when(incomeRepository.findByUserId(USER_ID))
                .thenReturn(List.of(new Income(UUID.randomUUID(), USER_ID, "Salário", new BigDecimal("6000.00"), true)));
        when(recurringExpenseRepository.findByUserId(USER_ID))
                .thenReturn(List.of(new RecurringExpense(UUID.randomUUID(), USER_ID, "Fixos", new BigDecimal("2000.00"), 5, true)));
        when(debtRepository.findByUserId(USER_ID)).thenReturn(List.of());
        when(goalRepository.findByUserId(USER_ID)).thenReturn(List.of());

        PurchaseSimulationRequestDto request = new PurchaseSimulationRequestDto(
                desejoId,
                null,
                null,
                PaymentMethod.CARTAO_CREDITO,
                6,
                cartaoId,
                false
        );

        PurchaseSimulationResponseDto response = useCase.simular(request, EMAIL);

        assertThat(response.descricao()).isEqualTo("Monitor Ultrawide");
        assertThat(response.valor()).isEqualByComparingTo("2400.00");
        assertThat(response.valorParcela()).isEqualByComparingTo("400.00");
        assertThat(response.veredito()).isEqualTo(RecommendationVerdict.COMPRAR_PARCELADO);
        assertThat(response.melhorCartao()).isNotNull();
        assertThat(response.melhorCartao().cartaoId()).isEqualTo(cartaoId);
        verify(telemetryPort).recordFinancialOperation("recommendation", "simulate");
    }

    @Test
    void lancaNotFoundEBadsRequestsQuandoRecursosAusentesOuInvalidos() {
        when(userRepository.findByEmail("naoexiste@teste.com")).thenReturn(Optional.empty());
        assertThatThrownBy(() -> useCase.obterPanorama("naoexiste@teste.com"))
                .isInstanceOf(UserNotFoundException.class);

        stubUser();
        UUID missingWishId = UUID.randomUUID();
        when(wishlistRepository.findByIdAndUserId(missingWishId, USER_ID)).thenReturn(Optional.empty());
        assertThatThrownBy(() -> useCase.simular(
                new PurchaseSimulationRequestDto(missingWishId, null, null, PaymentMethod.A_VISTA, 1, null, false),
                EMAIL
        )).isInstanceOf(WishlistItemNotFoundException.class);

        UUID missingCardId = UUID.randomUUID();
        when(creditCardRepository.findByIdAndUserId(missingCardId, USER_ID)).thenReturn(Optional.empty());
        assertThatThrownBy(() -> useCase.simular(
                new PurchaseSimulationRequestDto(null, "Mouse", new BigDecimal("200.00"), PaymentMethod.CARTAO_CREDITO, 2, missingCardId, false),
                EMAIL
        )).isInstanceOf(CreditCardNotFoundException.class);

        assertThatThrownBy(() -> useCase.simular(
                new PurchaseSimulationRequestDto(null, null, null, PaymentMethod.A_VISTA, 1, null, false),
                EMAIL
        )).isInstanceOf(InvalidRequestException.class);
    }

    private void stubUser() {
        User user = new User(USER_ID, "Ana", EMAIL, "hash", LocalDateTime.now());
        when(userRepository.findByEmail(EMAIL)).thenReturn(Optional.of(user));
    }
}
