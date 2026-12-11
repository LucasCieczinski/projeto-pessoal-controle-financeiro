package peres.lucas.apifinanceira.adapter.web.controller;

import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import peres.lucas.apifinanceira.application.dto.WishlistItemRequestDto;
import peres.lucas.apifinanceira.application.dto.WishlistItemResponseDto;
import peres.lucas.apifinanceira.application.usecase.WishlistUseCase;
import peres.lucas.apifinanceira.infrastructure.config.ApiPaths;

import java.security.Principal;
import java.util.List;
import java.util.UUID;

@Tag(name = "Lista de Desejos", description = "Controle de desejos de compra e prioridades do usuário autenticado")
@SecurityRequirement(name = "cookieAuth")
@RestController
@RequestMapping(ApiPaths.WISHLIST)
public class WishlistController {

    private final WishlistUseCase wishlistUseCase;

    public WishlistController(WishlistUseCase wishlistUseCase) {
        this.wishlistUseCase = wishlistUseCase;
    }

    @GetMapping
    public List<WishlistItemResponseDto> listar(Principal principal) {
        return wishlistUseCase.listar(principal.getName());
    }

    @PostMapping
    public ResponseEntity<WishlistItemResponseDto> criar(@Valid @RequestBody WishlistItemRequestDto request,
                                                         Principal principal) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(wishlistUseCase.criar(request, principal.getName()));
    }

    @PutMapping("/{id}")
    public WishlistItemResponseDto atualizar(@PathVariable UUID id,
                                             @Valid @RequestBody WishlistItemRequestDto request,
                                             Principal principal) {
        return wishlistUseCase.atualizar(id, request, principal.getName());
    }

    @PatchMapping("/{id}/comprar")
    public WishlistItemResponseDto marcarComoComprado(@PathVariable UUID id, Principal principal) {
        return wishlistUseCase.marcarComoComprado(id, principal.getName());
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> excluir(@PathVariable UUID id, Principal principal) {
        wishlistUseCase.excluir(id, principal.getName());
        return ResponseEntity.noContent().build();
    }
}
