package peres.lucas.apifinanceira.application.usecase;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import peres.lucas.apifinanceira.application.dto.MovementHistoryResponseDto;
import peres.lucas.apifinanceira.domain.exception.InvalidRequestException;
import peres.lucas.apifinanceira.domain.exception.UserNotFoundException;
import peres.lucas.apifinanceira.domain.model.MonthlyMovementTotal;
import peres.lucas.apifinanceira.domain.model.User;
import peres.lucas.apifinanceira.domain.port.MovementRepositoryPort;
import peres.lucas.apifinanceira.domain.port.UserRepositoryPort;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.YearMonth;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class MovementUseCaseHistoryTest {

    private static final UUID USER_ID = UUID.fromString("00000000-0000-0000-0000-000000000001");
    private static final String EMAIL = "ana@teste.com";
    private static final Clock FIXED_CLOCK = Clock.fixed(Instant.parse("2026-06-15T12:00:00Z"), ZoneOffset.UTC);

    private MovementRepositoryPort movementRepository;
    private UserRepositoryPort userRepository;
    private MovementUseCase useCase;

    @BeforeEach
    void setUp() {
        movementRepository = mock(MovementRepositoryPort.class);
        userRepository = mock(UserRepositoryPort.class);
        useCase = new MovementUseCase(movementRepository, userRepository, FIXED_CLOCK);
    }

    @Test
    void preencheMesesVaziosEmOrdemCronologicaAtravesDeViradaDeAno() {
        when(userRepository.findByEmail(EMAIL)).thenReturn(Optional.of(testUser()));
        LocalDate start = LocalDate.of(2024, 3, 1);
        LocalDate end = LocalDate.of(2025, 3, 1);
        when(movementRepository.summarizeByMonth(USER_ID, start, end)).thenReturn(List.of(
                new MonthlyMovementTotal(2024, 3, new BigDecimal("5000.0"), new BigDecimal("1200.25")),
                new MonthlyMovementTotal(2025, 2, new BigDecimal("1000.00"), new BigDecimal("1450.50"))
        ));

        MovementHistoryResponseDto result = useCase.historicoMensal(YearMonth.of(2025, 2), 12, EMAIL);

        verify(movementRepository).summarizeByMonth(USER_ID, start, end);
        assertThat(result.referencia()).isEqualTo("2025-02");
        assertThat(result.meses()).isEqualTo(12);
        assertThat(result.itens()).hasSize(12);

        assertThat(result.itens().get(0).ano()).isEqualTo(2024);
        assertThat(result.itens().get(0).mes()).isEqualTo(3);
        assertThat(result.itens().get(0).entradas()).isEqualByComparingTo("5000.00");
        assertThat(result.itens().get(0).saidas()).isEqualByComparingTo("1200.25");
        assertThat(result.itens().get(0).resultado()).isEqualByComparingTo("3799.75");

        assertThat(result.itens().get(1).ano()).isEqualTo(2024);
        assertThat(result.itens().get(1).mes()).isEqualTo(4);
        assertThat(result.itens().get(1).entradas()).isEqualByComparingTo("0.00");
        assertThat(result.itens().get(1).saidas()).isEqualByComparingTo("0.00");
        assertThat(result.itens().get(1).resultado()).isEqualByComparingTo("0.00");

        assertThat(result.itens().get(11).ano()).isEqualTo(2025);
        assertThat(result.itens().get(11).mes()).isEqualTo(2);
        assertThat(result.itens().get(11).resultado()).isEqualByComparingTo("-450.50");
    }

    @Test
    void usaClockInjetadoQuandoReferenciaNaoInformada() {
        when(userRepository.findByEmail(EMAIL)).thenReturn(Optional.of(testUser()));
        LocalDate start = LocalDate.of(2026, 6, 1);
        LocalDate end = LocalDate.of(2026, 7, 1);
        when(movementRepository.summarizeByMonth(USER_ID, start, end)).thenReturn(List.of());

        MovementHistoryResponseDto result = useCase.historicoMensal(null, 1, EMAIL);

        verify(movementRepository).summarizeByMonth(USER_ID, start, end);
        assertThat(result.referencia()).isEqualTo("2026-06");
        assertThat(result.itens()).hasSize(1);
        assertThat(result.itens().get(0).ano()).isEqualTo(2026);
        assertThat(result.itens().get(0).mes()).isEqualTo(6);
    }

    @Test
    void aceitaLimiteMaximoDeVinteEQuatroMesesERejeitaIntervalosInvalidos() {
        when(userRepository.findByEmail(EMAIL)).thenReturn(Optional.of(testUser()));
        when(movementRepository.summarizeByMonth(USER_ID, LocalDate.of(2024, 7, 1), LocalDate.of(2026, 7, 1)))
                .thenReturn(List.of());

        MovementHistoryResponseDto maxRange = useCase.historicoMensal(YearMonth.of(2026, 6), 24, EMAIL);
        assertThat(maxRange.itens()).hasSize(24);
        assertThat(maxRange.itens().get(0).ano()).isEqualTo(2024);
        assertThat(maxRange.itens().get(0).mes()).isEqualTo(7);

        assertThatThrownBy(() -> useCase.historicoMensal(YearMonth.of(2026, 6), 0, EMAIL))
                .isInstanceOf(InvalidRequestException.class);
        assertThatThrownBy(() -> useCase.historicoMensal(YearMonth.of(2026, 6), -1, EMAIL))
                .isInstanceOf(InvalidRequestException.class);
        assertThatThrownBy(() -> useCase.historicoMensal(YearMonth.of(2026, 6), 25, EMAIL))
                .isInstanceOf(InvalidRequestException.class);
    }

    @Test
    void lancaExcecaoQuandoUsuarioNaoEncontrado() {
        when(userRepository.findByEmail(EMAIL)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> useCase.historicoMensal(YearMonth.of(2026, 6), 12, EMAIL))
                .isInstanceOf(UserNotFoundException.class);
        verifyNoInteractions(movementRepository);
    }

    private static User testUser() {
        return new User(USER_ID, "Ana", EMAIL, "hash", LocalDateTime.of(2026, 1, 1, 10, 0));
    }
}
