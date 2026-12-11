package peres.lucas.apifinanceira.application.usecase;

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
import peres.lucas.apifinanceira.domain.port.UserRepositoryPort;

import java.util.List;
import java.util.UUID;

@Service
public class GoalUseCase {

    private final GoalRepositoryPort goalRepository;
    private final UserRepositoryPort userRepository;

    public GoalUseCase(GoalRepositoryPort goalRepository, UserRepositoryPort userRepository) {
        this.goalRepository = goalRepository;
        this.userRepository = userRepository;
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
        return toResponse(goalRepository.save(goal));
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
        return toResponse(goalRepository.save(goal));
    }

    @Transactional
    public GoalResponseDto aportar(UUID id, GoalAmountOperationRequestDto dto, String email) {
        Goal goal = ownedGoal(id, email);
        goal.aportar(dto.valor());
        return toResponse(goalRepository.save(goal));
    }

    @Transactional
    public GoalResponseDto resgatar(UUID id, GoalAmountOperationRequestDto dto, String email) {
        Goal goal = ownedGoal(id, email);
        goal.resgatar(dto.valor());
        return toResponse(goalRepository.save(goal));
    }

    @Transactional
    public void excluir(UUID id, String email) {
        goalRepository.delete(ownedGoal(id, email));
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
