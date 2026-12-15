package peres.lucas.apifinanceira.infrastructure.persistence.adapter;

import org.springframework.stereotype.Component;
import peres.lucas.apifinanceira.domain.model.WishlistItem;
import peres.lucas.apifinanceira.domain.port.WishlistRepositoryPort;
import peres.lucas.apifinanceira.infrastructure.persistence.entity.WishlistItemEntity;
import peres.lucas.apifinanceira.infrastructure.persistence.repository.UserJpaRepository;
import peres.lucas.apifinanceira.infrastructure.persistence.repository.WishlistItemJpaRepository;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Component
public class WishlistPersistenceAdapter implements WishlistRepositoryPort {

    private final WishlistItemJpaRepository wishlistRepository;
    private final UserJpaRepository userRepository;

    public WishlistPersistenceAdapter(WishlistItemJpaRepository wishlistRepository,
                                      UserJpaRepository userRepository) {
        this.wishlistRepository = wishlistRepository;
        this.userRepository = userRepository;
    }

    @Override
    public WishlistItem save(WishlistItem item) {
        WishlistItemEntity entity = toEntity(item);
        WishlistItemEntity saved = wishlistRepository.saveAndFlush(entity);
        return toDomain(saved);
    }

    @Override
    public List<WishlistItem> findByUserId(UUID userId) {
        return wishlistRepository.findByUser_IdOrderByNomeAsc(userId)
                .stream()
                .map(this::toDomain)
                .toList();
    }

    @Override
    public Optional<WishlistItem> findByIdAndUserId(UUID id, UUID userId) {
        return wishlistRepository.findByIdAndUser_Id(id, userId)
                .map(this::toDomain);
    }

    @Override
    public void delete(WishlistItem item) {
        wishlistRepository.deleteById(item.getId());
    }

    private WishlistItemEntity toEntity(WishlistItem domain) {
        WishlistItemEntity entity;
        if (domain.getId() != null) {
            entity = wishlistRepository.findById(domain.getId())
                    .orElseGet(WishlistItemEntity::new);
            entity.setId(domain.getId());
            if (entity.getDataCriacao() == null) {
                entity.setDataCriacao(domain.getDataCriacao() != null ? domain.getDataCriacao() : LocalDateTime.now());
            }
        } else {
            entity = new WishlistItemEntity();
            entity.setDataCriacao(domain.getDataCriacao() != null ? domain.getDataCriacao() : LocalDateTime.now());
        }
        entity.setUser(userRepository.getReferenceById(domain.getUsuarioId()));
        entity.setNome(domain.getNome());
        entity.setValorEstimado(domain.getValorEstimado());
        entity.setPrioridade(domain.getPrioridade());
        entity.setStatus(domain.getStatus());
        entity.setObservacao(domain.getObservacao());
        return entity;
    }

    private WishlistItem toDomain(WishlistItemEntity entity) {
        return new WishlistItem(
                entity.getId(),
                entity.getUser().getId(),
                entity.getNome(),
                entity.getValorEstimado(),
                entity.getPrioridade(),
                entity.getStatus(),
                entity.getObservacao(),
                entity.getDataCriacao()
        );
    }
}
