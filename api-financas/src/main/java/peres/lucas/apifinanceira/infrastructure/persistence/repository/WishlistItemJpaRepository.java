package peres.lucas.apifinanceira.infrastructure.persistence.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import peres.lucas.apifinanceira.infrastructure.persistence.entity.WishlistItemEntity;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface WishlistItemJpaRepository extends JpaRepository<WishlistItemEntity, UUID> {

    List<WishlistItemEntity> findByUser_IdOrderByNomeAsc(UUID userId);

    Optional<WishlistItemEntity> findByIdAndUser_Id(UUID id, UUID userId);
}
