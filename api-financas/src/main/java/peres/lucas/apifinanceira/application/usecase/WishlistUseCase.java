package peres.lucas.apifinanceira.application.usecase;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import peres.lucas.apifinanceira.application.dto.WishlistItemRequestDto;
import peres.lucas.apifinanceira.application.dto.WishlistItemResponseDto;
import peres.lucas.apifinanceira.domain.exception.UserNotFoundException;
import peres.lucas.apifinanceira.domain.exception.WishlistItemNotFoundException;
import peres.lucas.apifinanceira.domain.model.User;
import peres.lucas.apifinanceira.domain.model.WishlistItem;
import peres.lucas.apifinanceira.domain.port.TelemetryPort;
import peres.lucas.apifinanceira.domain.port.UserRepositoryPort;
import peres.lucas.apifinanceira.domain.port.WishlistRepositoryPort;

import java.util.List;
import java.util.UUID;

@Service
public class WishlistUseCase {

    private final WishlistRepositoryPort wishlistRepository;
    private final UserRepositoryPort userRepository;
    private final TelemetryPort telemetryPort;

    public WishlistUseCase(WishlistRepositoryPort wishlistRepository, UserRepositoryPort userRepository) {
        this(wishlistRepository, userRepository, TelemetryPort.noop());
    }

    @Autowired
    public WishlistUseCase(WishlistRepositoryPort wishlistRepository, UserRepositoryPort userRepository,
                           TelemetryPort telemetryPort) {
        this.wishlistRepository = wishlistRepository;
        this.userRepository = userRepository;
        this.telemetryPort = telemetryPort != null ? telemetryPort : TelemetryPort.noop();
    }

    @Transactional(readOnly = true)
    public List<WishlistItemResponseDto> listar(String email) {
        User user = user(email);
        return wishlistRepository.findByUserId(user.getId())
                .stream()
                .map(this::toResponse)
                .toList();
    }

    @Transactional
    public WishlistItemResponseDto criar(WishlistItemRequestDto dto, String email) {
        User user = user(email);
        WishlistItem item = WishlistItem.novo(
                user.getId(),
                dto.nome(),
                dto.valorEstimado(),
                dto.prioridade(),
                dto.status(),
                dto.observacao()
        );
        WishlistItem saved = wishlistRepository.save(item);
        telemetryPort.recordFinancialOperation("wishlist", "create");
        return toResponse(saved);
    }

    @Transactional
    public WishlistItemResponseDto atualizar(UUID id, WishlistItemRequestDto dto, String email) {
        WishlistItem item = ownedItem(id, email);
        item.atualizarDados(
                dto.nome(),
                dto.valorEstimado(),
                dto.prioridade(),
                dto.status(),
                dto.observacao()
        );
        WishlistItem saved = wishlistRepository.save(item);
        telemetryPort.recordFinancialOperation("wishlist", "update");
        return toResponse(saved);
    }

    @Transactional
    public WishlistItemResponseDto marcarComoComprado(UUID id, String email) {
        WishlistItem item = ownedItem(id, email);
        item.marcarComoComprado();
        WishlistItem saved = wishlistRepository.save(item);
        telemetryPort.recordFinancialOperation("wishlist", "purchase");
        return toResponse(saved);
    }

    @Transactional
    public void excluir(UUID id, String email) {
        wishlistRepository.delete(ownedItem(id, email));
        telemetryPort.recordFinancialOperation("wishlist", "delete");
    }

    private WishlistItem ownedItem(UUID id, String email) {
        return wishlistRepository.findByIdAndUserId(id, user(email).getId())
                .orElseThrow(WishlistItemNotFoundException::new);
    }

    private User user(String email) {
        return userRepository.findByEmail(email)
                .orElseThrow(() -> new UserNotFoundException("Usuário não encontrado"));
    }

    private WishlistItemResponseDto toResponse(WishlistItem item) {
        return new WishlistItemResponseDto(
                item.getId(),
                item.getNome(),
                item.getValorEstimado(),
                item.getPrioridade(),
                item.getStatus(),
                item.getObservacao(),
                item.getDataCriacao()
        );
    }
}
