package peres.lucas.apifinanceira.domain.model;

import peres.lucas.apifinanceira.domain.exception.InvalidRequestException;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.Objects;
import java.util.UUID;

/**
 * Entidade de domínio pura representando um item na Lista de Desejos.
 * <p>
 * Organiza desejos e prioridades de compra sem alterar o saldo realizado
 * ({@link Movement}) automaticamente.
 */
public class WishlistItem {

    private final UUID id;
    private final UUID usuarioId;
    private String nome;
    private BigDecimal valorEstimado;
    private WishlistPriority prioridade;
    private WishlistStatus status;
    private String observacao;
    private final LocalDateTime dataCriacao;

    public WishlistItem(UUID id,
                        UUID usuarioId,
                        String nome,
                        BigDecimal valorEstimado,
                        WishlistPriority prioridade,
                        WishlistStatus status,
                        String observacao,
                        LocalDateTime dataCriacao) {
        this.id = id;
        this.usuarioId = Objects.requireNonNull(usuarioId, "ID do usuário é obrigatório");
        this.dataCriacao = dataCriacao;
        atualizarDados(nome, valorEstimado, prioridade, status, observacao);
    }

    public static WishlistItem novo(UUID usuarioId,
                                    String nome,
                                    BigDecimal valorEstimado,
                                    WishlistPriority prioridade,
                                    WishlistStatus status,
                                    String observacao) {
        return new WishlistItem(null, usuarioId, nome, valorEstimado, prioridade, status, observacao, LocalDateTime.now());
    }

    public void atualizarDados(String nome,
                               BigDecimal valorEstimado,
                               WishlistPriority prioridade,
                               WishlistStatus status,
                               String observacao) {
        if (nome == null) {
            throw new InvalidRequestException("Nome do desejo deve ter entre 1 e 120 caracteres");
        }
        String nomeLimpo = nome.trim();
        if (nomeLimpo.isEmpty() || nomeLimpo.length() > 120) {
            throw new InvalidRequestException("Nome do desejo deve ter entre 1 e 120 caracteres");
        }
        if (valorEstimado == null || valorEstimado.compareTo(BigDecimal.ZERO) <= 0) {
            throw new InvalidRequestException("Valor estimado deve ser maior que zero");
        }

        String observacaoLimpa = null;
        if (observacao != null) {
            String trimmed = observacao.trim();
            if (trimmed.length() > 255) {
                throw new InvalidRequestException("Observação deve ter no máximo 255 caracteres");
            }
            if (!trimmed.isEmpty()) {
                observacaoLimpa = trimmed;
            }
        }

        this.nome = nomeLimpo;
        this.valorEstimado = valorEstimado;
        this.prioridade = prioridade == null ? WishlistPriority.MEDIA : prioridade;
        this.status = status == null ? WishlistStatus.DESEJADO : status;
        this.observacao = observacaoLimpa;
    }

    public void marcarComoComprado() {
        if (this.status == WishlistStatus.COMPRADO) {
            throw new InvalidRequestException("Item já está marcado como comprado");
        }
        if (this.status == WishlistStatus.CANCELADO) {
            throw new InvalidRequestException("Não é possível comprar um item cancelado");
        }
        this.status = WishlistStatus.COMPRADO;
    }

    public void cancelar() {
        if (this.status == WishlistStatus.COMPRADO) {
            throw new InvalidRequestException("Não é possível cancelar um item já comprado");
        }
        this.status = WishlistStatus.CANCELADO;
    }

    public UUID getId() {
        return id;
    }

    public UUID getUsuarioId() {
        return usuarioId;
    }

    public String getNome() {
        return nome;
    }

    public BigDecimal getValorEstimado() {
        return valorEstimado;
    }

    public WishlistPriority getPrioridade() {
        return prioridade;
    }

    public WishlistStatus getStatus() {
        return status;
    }

    public String getObservacao() {
        return observacao;
    }

    public LocalDateTime getDataCriacao() {
        return dataCriacao;
    }
}
