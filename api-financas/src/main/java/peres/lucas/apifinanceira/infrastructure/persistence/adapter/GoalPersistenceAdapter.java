package peres.lucas.apifinanceira.infrastructure.persistence.adapter;

import org.springframework.stereotype.Component;
import peres.lucas.apifinanceira.domain.model.Goal;
import peres.lucas.apifinanceira.domain.port.GoalRepositoryPort;
import peres.lucas.apifinanceira.infrastructure.persistence.entity.GoalEntity;
import peres.lucas.apifinanceira.infrastructure.persistence.repository.GoalJpaRepository;
import peres.lucas.apifinanceira.infrastructure.persistence.repository.UserJpaRepository;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Component
public class GoalPersistenceAdapter implements GoalRepositoryPort {

    private final GoalJpaRepository goalRepository;
    private final UserJpaRepository userRepository;

    public GoalPersistenceAdapter(GoalJpaRepository goalRepository, UserJpaRepository userRepository) {
        this.goalRepository = goalRepository;
        this.userRepository = userRepository;
    }

    @Override
    public Goal save(Goal goal) {
        GoalEntity entity = toEntity(goal);
        GoalEntity saved = goalRepository.saveAndFlush(entity);
        return toDomain(saved);
    }

    @Override
    public List<Goal> findByUserId(UUID userId) {
        return goalRepository.findByUser_IdOrderByNomeAsc(userId)
                .stream()
                .map(this::toDomain)
                .toList();
    }

    @Override
    public Optional<Goal> findByIdAndUserId(UUID id, UUID userId) {
        return goalRepository.findByIdAndUser_Id(id, userId)
                .map(this::toDomain);
    }

    @Override
    public void delete(Goal goal) {
        goalRepository.deleteById(goal.getId());
    }

    private GoalEntity toEntity(Goal domain) {
        GoalEntity entity;
        if (domain.getId() != null) {
            entity = goalRepository.findById(domain.getId())
                    .orElseGet(GoalEntity::new);
            entity.setId(domain.getId());
            if (entity.getDataCriacao() == null) {
                entity.setDataCriacao(domain.getDataCriacao() != null ? domain.getDataCriacao() : LocalDateTime.now());
            }
        } else {
            entity = new GoalEntity();
            entity.setDataCriacao(domain.getDataCriacao() != null ? domain.getDataCriacao() : LocalDateTime.now());
        }
        entity.setUser(userRepository.getReferenceById(domain.getUsuarioId()));
        entity.setNome(domain.getNome());
        entity.setValorAlvo(domain.getValorAlvo());
        entity.setValorAtual(domain.getValorAtual());
        entity.setPrazo(domain.getPrazo());
        entity.setStatus(domain.getStatus());
        return entity;
    }

    private Goal toDomain(GoalEntity entity) {
        return new Goal(
                entity.getId(),
                entity.getUser().getId(),
                entity.getNome(),
                entity.getValorAlvo(),
                entity.getValorAtual(),
                entity.getPrazo(),
                entity.getStatus(),
                entity.getDataCriacao()
        );
    }
}
