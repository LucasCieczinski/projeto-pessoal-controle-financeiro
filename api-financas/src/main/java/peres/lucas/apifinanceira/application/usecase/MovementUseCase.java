package peres.lucas.apifinanceira.application.usecase;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import peres.lucas.apifinanceira.application.dto.CreateMovementRequestDto;
import peres.lucas.apifinanceira.application.dto.MonthlyHistoryItemDto;
import peres.lucas.apifinanceira.application.dto.MovementHistoryResponseDto;
import peres.lucas.apifinanceira.application.dto.MovementResponseDto;
import peres.lucas.apifinanceira.application.dto.MovementSummaryDto;
import peres.lucas.apifinanceira.domain.exception.InvalidRequestException;
import peres.lucas.apifinanceira.domain.exception.MovementNotFoundException;
import peres.lucas.apifinanceira.domain.exception.UserNotFoundException;
import peres.lucas.apifinanceira.domain.model.MonthlyMovementTotal;
import peres.lucas.apifinanceira.domain.model.Movement;
import peres.lucas.apifinanceira.domain.model.MovementTotals;
import peres.lucas.apifinanceira.domain.model.MovementType;
import peres.lucas.apifinanceira.domain.model.User;
import peres.lucas.apifinanceira.domain.port.MovementRepositoryPort;
import peres.lucas.apifinanceira.domain.port.TelemetryPort;
import peres.lucas.apifinanceira.domain.port.UserRepositoryPort;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Clock;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;

@Service
public class MovementUseCase {

    private final MovementRepositoryPort movementRepository;
    private final UserRepositoryPort userRepository;
    private final TelemetryPort telemetryPort;
    private final Clock clock;

    @Autowired
    public MovementUseCase(MovementRepositoryPort movementRepository,
                           UserRepositoryPort userRepository,
                           TelemetryPort telemetryPort) {
        this(movementRepository, userRepository, telemetryPort, Clock.systemDefaultZone());
    }

    MovementUseCase(MovementRepositoryPort movementRepository, UserRepositoryPort userRepository, Clock clock) {
        this(movementRepository, userRepository, TelemetryPort.noop(), clock);
    }

    MovementUseCase(MovementRepositoryPort movementRepository,
                    UserRepositoryPort userRepository,
                    TelemetryPort telemetryPort,
                    Clock clock) {
        this.movementRepository = movementRepository;
        this.userRepository = userRepository;
        this.telemetryPort = telemetryPort != null ? telemetryPort : TelemetryPort.noop();
        this.clock = Objects.requireNonNull(clock);
    }

    @Transactional(readOnly = true)
    public List<MovementResponseDto> findForMonth(String email, YearMonth month) {
        User user = user(email);
        return movementRepository.findForMonth(user.getId(), month.atDay(1), month.plusMonths(1).atDay(1))
                .stream()
                .map(this::toResponse)
                .toList();
    }

    @Transactional
    public MovementResponseDto create(String email, CreateMovementRequestDto request) {
        User user = user(email);
        Movement movement = Movement.nova(
                user.getId(),
                request.descricao(),
                request.valor(),
                request.tipo(),
                request.categoria(),
                request.dataMovimentacao()
        );
        Movement saved = movementRepository.save(movement);
        telemetryPort.recordFinancialOperation("movement", "create");
        return toResponse(saved);
    }

    @Transactional
    public MovementResponseDto update(String email, UUID id, CreateMovementRequestDto request) {
        Movement movement = ownedMovement(email, id);
        movement.atualizarDados(
                request.descricao(),
                request.valor(),
                request.tipo(),
                request.categoria(),
                request.dataMovimentacao()
        );
        Movement saved = movementRepository.save(movement);
        telemetryPort.recordFinancialOperation("movement", "update");
        return toResponse(saved);
    }

    @Transactional
    public void delete(String email, UUID id) {
        movementRepository.delete(ownedMovement(email, id));
        telemetryPort.recordFinancialOperation("movement", "delete");
    }

    @Transactional(readOnly = true)
    public MovementSummaryDto summary(String email, YearMonth month) {
        UUID userId = user(email).getId();
        var start = month.atDay(1);
        var end = month.plusMonths(1).atDay(1);
        BigDecimal income = BigDecimal.ZERO, expense = BigDecimal.ZERO, balance = BigDecimal.ZERO;
        long count = 0, historyCount = 0;

        for (MovementTotals totals : movementRepository.summarize(userId, start, end)) {
            boolean isIncome = totals.tipo() == MovementType.ENTRADA;
            if (isIncome) {
                income = totals.monthTotal();
            } else {
                expense = totals.monthTotal();
            }
            balance = balance.add(isIncome ? totals.total() : totals.total().negate());
            count += totals.monthCount();
            historyCount += totals.historyCount();
        }

        BigDecimal result = income.subtract(expense);
        var recent = movementRepository.findRecentForMonth(userId, start, end, 5)
                .stream()
                .map(this::toResponse)
                .toList();

        return new MovementSummaryDto(month.toString(), income, expense, result, balance.subtract(result),
                balance, count, historyCount, recent);
    }

    @Transactional(readOnly = true)
    public MovementHistoryResponseDto historicoMensal(YearMonth referencia, int meses, String email) {
        if (meses < 1 || meses > 24) {
            throw new InvalidRequestException("Informe um intervalo entre 1 e 24 meses");
        }

        YearMonth ref = referencia != null ? referencia : YearMonth.now(clock);
        UUID userId = user(email).getId();
        YearMonth firstMonth = ref.minusMonths(meses - 1L);
        LocalDate start = firstMonth.atDay(1);
        LocalDate end = ref.plusMonths(1).atDay(1);

        Map<YearMonth, MonthlyMovementTotal> byMonth = new HashMap<>();
        for (MonthlyMovementTotal item : movementRepository.summarizeByMonth(userId, start, end)) {
            byMonth.put(YearMonth.of(item.ano(), item.mes()), item);
        }

        List<MonthlyHistoryItemDto> itens = new ArrayList<>(meses);
        for (int i = 0; i < meses; i++) {
            YearMonth current = firstMonth.plusMonths(i);
            MonthlyMovementTotal total = byMonth.get(current);
            BigDecimal entradas = scale2(total != null ? total.entradas() : BigDecimal.ZERO);
            BigDecimal saidas = scale2(total != null ? total.saidas() : BigDecimal.ZERO);
            BigDecimal resultado = scale2(entradas.subtract(saidas));
            itens.add(new MonthlyHistoryItemDto(
                    current.getYear(),
                    current.getMonthValue(),
                    entradas,
                    saidas,
                    resultado
            ));
        }

        return new MovementHistoryResponseDto(ref.toString(), meses, itens);
    }

    private static BigDecimal scale2(BigDecimal value) {
        return value.setScale(2, RoundingMode.HALF_UP);
    }

    private Movement ownedMovement(String email, UUID id) {
        return movementRepository.findByIdAndUserId(id, user(email).getId())
                .orElseThrow(MovementNotFoundException::new);
    }

    private User user(String email) {
        return userRepository.findByEmail(email)
                .orElseThrow(() -> new UserNotFoundException("Usuário não encontrado"));
    }

    private MovementResponseDto toResponse(Movement movement) {
        return new MovementResponseDto(
                movement.getId(),
                movement.getDescricao(),
                movement.getValor(),
                movement.getTipo(),
                movement.getCategoria(),
                movement.getDataMovimentacao(),
                movement.getDataCadastro()
        );
    }
}
