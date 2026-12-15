package peres.lucas.apifinanceira.application.usecase;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import peres.lucas.apifinanceira.application.dto.GoalAmountOperationRequestDto;
import peres.lucas.apifinanceira.application.dto.GoalRequestDto;
import peres.lucas.apifinanceira.application.dto.GoalResponseDto;
import peres.lucas.apifinanceira.domain.exception.GoalNotFoundException;
import peres.lucas.apifinanceira.domain.exception.UserNotFoundException;
import peres.lucas.apifinanceira.domain.model.Goal;
import peres.lucas.apifinanceira.domain.model.User;
import peres.lucas.apifinanceira.domain.port.GoalRepositoryPort;
import peres.lucas.apifinanceira.domain.port.TelemetryPort;
import peres.lucas.apifinanceira.domain.port.UserRepositoryPort;

import java.util.List;
import java.util.UUID;

@Service
public class GoalUseCase {

    private final GoalRepositoryPort goalRepository;
    private final UserRepositoryPort userRepository;
    private final TelemetryPort telemetryPort;

    public GoalUseCase(GoalRepositoryPort goalRepository, UserRepositoryPort userRepository) {
        this(goalRepository, userRepository, TelemetryPort.noop());
    }

    @Autowired
    public GoalUseCase(GoalRepositoryPort goalRepository, UserRepositoryPort userRepository,
                       TelemetryPort telemetryPort) {
        this.goalRepository = goalRepository;
        this.userRepository = userRepository;
        this.telemetryPort = telemetryPort != null ? telemetryPort : TelemetryPort.noop();
    }

    @Transactional(readOnly = true)
    public List<GoalResponseDto> listar(String email) {
        User user = user(email);
        return goalRepository.findByUserId(user.getId())
                .stream()
                .map(this::toResponse)
                .toList();
    }

    @Transactional
    public GoalResponseDto criar(GoalRequestDto dto, String email) {
        User user = user(email);
        Goal goal = Goal.nova(
                user.getId(),
                dto.nome(),
                dto.valorAlvo(),
                dto.valorAtual(),
                dto.prazo(),
                dto.status()
        );
        Goal saved = goalRepository.save(goal);
        telemetryPort.recordFinancialOperation("goal", "create");
        return toResponse(saved);
    }

    @Transactional
    public GoalResponseDto atualizar(UUID id, GoalRequestDto dto, String email) {
        Goal goal = ownedGoal(id, email);
        goal.atualizarDados(
                dto.nome(),
                dto.valorAlvo(),
                dto.valorAtual(),
                dto.prazo(),
                dto.status()
        );
        Goal saved = goalRepository.save(goal);
        telemetryPort.recordFinancialOperation("goal", "update");
        return toResponse(saved);
    }

    @Transactional
    public GoalResponseDto aportar(UUID id, GoalAmountOperationRequestDto dto, String email) {
        Goal goal = ownedGoal(id, email);
        goal.aportar(dto.valor());
        Goal saved = goalRepository.save(goal);
        telemetryPort.recordFinancialOperation("goal", "deposit");
        return toResponse(saved);
    }

    @Transactional
    public GoalResponseDto resgatar(UUID id, GoalAmountOperationRequestDto dto, String email) {
        Goal goal = ownedGoal(id, email);
        goal.resgatar(dto.valor());
        Goal saved = goalRepository.save(goal);
        telemetryPort.recordFinancialOperation("goal", "withdraw");
        return toResponse(saved);
    }

    @Transactional
    public void excluir(UUID id, String email) {
        goalRepository.delete(ownedGoal(id, email));
        telemetryPort.recordFinancialOperation("goal", "delete");
    }

    private Goal ownedGoal(UUID id, String email) {
        return goalRepository.findByIdAndUserId(id, user(email).getId())
                .orElseThrow(GoalNotFoundException::new);
    }

    private User user(String email) {
        return userRepository.findByEmail(email)
                .orElseThrow(() -> new UserNotFoundException("Usuário não encontrado"));
    }

    private GoalResponseDto toResponse(Goal goal) {
        return new GoalResponseDto(
                goal.getId(),
                goal.getNome(),
                goal.getValorAlvo(),
                goal.getValorAtual(),
                goal.getPrazo(),
                goal.getStatus(),
                goal.getDataCriacao()
        );
    }
}
