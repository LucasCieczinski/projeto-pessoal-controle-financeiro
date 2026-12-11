package peres.lucas.apifinanceira.domain.port;

import peres.lucas.apifinanceira.domain.model.Goal;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * Porta de persistência para metas financeiras (cofrinhos).
 */
public interface GoalRepositoryPort {

    Goal save(Goal goal);

    List<Goal> findByUserId(UUID userId);

    Optional<Goal> findByIdAndUserId(UUID id, UUID userId);

    void delete(Goal goal);
}
