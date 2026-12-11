package peres.lucas.apifinanceira.infrastructure.persistence.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import peres.lucas.apifinanceira.infrastructure.persistence.entity.GoalEntity;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface GoalJpaRepository extends JpaRepository<GoalEntity, UUID> {

    List<GoalEntity> findByUser_IdOrderByNomeAsc(UUID userId);

    Optional<GoalEntity> findByIdAndUser_Id(UUID id, UUID userId);
}
