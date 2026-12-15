package peres.lucas.apifinanceira.domain.port;

import peres.lucas.apifinanceira.domain.model.WishlistItem;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * Porta de persistência para itens da lista de desejos.
 */
public interface WishlistRepositoryPort {

    WishlistItem save(WishlistItem item);

    List<WishlistItem> findByUserId(UUID userId);

    Optional<WishlistItem> findByIdAndUserId(UUID id, UUID userId);

    void delete(WishlistItem item);
}
