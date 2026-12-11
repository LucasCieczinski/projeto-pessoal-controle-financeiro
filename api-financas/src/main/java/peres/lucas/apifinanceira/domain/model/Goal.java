package peres.lucas.apifinanceira.domain.model;

import peres.lucas.apifinanceira.domain.exception.InvalidRequestException;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Objects;
import java.util.UUID;

/**
 * Entidade de domínio pura representando uma Meta Financeira (Cofrinho).
 * <p>
 * Organiza objetivos e reservas de economia sem alterar o saldo realizado
 * ({@link Movement}) automaticamente.
 */
public class Goal {

    private final UUID id;
    private final UUID usuarioId;
    private String nome;
    private BigDecimal valorAlvo;
    private BigDecimal valorAtual;
    private LocalDate prazo;
    private GoalStatus status;
    private final LocalDateTime dataCriacao;

    public Goal(UUID id,
                UUID usuarioId,
                String nome,
                BigDecimal valorAlvo,
                BigDecimal valorAtual,
                LocalDate prazo,
                GoalStatus status,
                LocalDateTime dataCriacao) {
        this.id = id;
        this.usuarioId = Objects.requireNonNull(usuarioId, "ID do usuário é obrigatório");
        this.dataCriacao = dataCriacao;
        atualizarDados(nome, valorAlvo, valorAtual, prazo, status);
    }

    public static Goal nova(UUID usuarioId,
                            String nome,
                            BigDecimal valorAlvo,
                            BigDecimal valorAtual,
                            LocalDate prazo,
                            GoalStatus status) {
        return new Goal(null, usuarioId, nome, valorAlvo, valorAtual, prazo, status, LocalDateTime.now());
    }

    public void atualizarDados(String nome,
                               BigDecimal valorAlvo,
                               BigDecimal valorAtual,
                               LocalDate prazo,
                               GoalStatus status) {
        if (nome == null) {
            throw new InvalidRequestException("Nome da meta deve ter entre 1 e 100 caracteres");
        }
        String nomeLimpo = nome.trim();
        if (nomeLimpo.isEmpty() || nomeLimpo.length() > 100) {
            throw new InvalidRequestException("Nome da meta deve ter entre 1 e 100 caracteres");
        }
        if (valorAlvo == null || valorAlvo.compareTo(BigDecimal.ZERO) <= 0) {
            throw new InvalidRequestException("Valor alvo deve ser maior que zero");
        }

        BigDecimal valorAtualFinal = valorAtual == null ? BigDecimal.ZERO : valorAtual;
        if (valorAtualFinal.compareTo(BigDecimal.ZERO) < 0) {
            throw new InvalidRequestException("Valor atual não pode ser negativo");
        }

        GoalStatus statusFinal = status == null ? GoalStatus.EM_ANDAMENTO : status;
        if (statusFinal != GoalStatus.CANCELADA && valorAtualFinal.compareTo(valorAlvo) >= 0) {
            statusFinal = GoalStatus.CONCLUIDA;
        }

        this.nome = nomeLimpo;
        this.valorAlvo = valorAlvo;
        this.valorAtual = valorAtualFinal;
        this.prazo = prazo;
        this.status = statusFinal;
    }

    public void aportar(BigDecimal valor) {
        if (this.status == GoalStatus.CANCELADA) {
            throw new InvalidRequestException("Não é possível aportar em uma meta cancelada");
        }
        if (valor == null || valor.compareTo(BigDecimal.ZERO) <= 0) {
            throw new InvalidRequestException("Valor do aporte deve ser maior que zero");
        }

        this.valorAtual = this.valorAtual.add(valor);
        if (this.valorAtual.compareTo(this.valorAlvo) >= 0) {
            this.status = GoalStatus.CONCLUIDA;
        }
    }

    public void resgatar(BigDecimal valor) {
        if (this.status == GoalStatus.CANCELADA) {
            throw new InvalidRequestException("Não é possível resgatar de uma meta cancelada");
        }
        if (valor == null || valor.compareTo(BigDecimal.ZERO) <= 0) {
            throw new InvalidRequestException("Valor do resgate deve ser maior que zero");
        }
        if (valor.compareTo(this.valorAtual) > 0) {
            throw new InvalidRequestException("Valor do resgate não pode exceder o saldo acumulado na meta");
        }

        this.valorAtual = this.valorAtual.subtract(valor);
        if (this.valorAtual.compareTo(this.valorAlvo) < 0) {
            this.status = GoalStatus.EM_ANDAMENTO;
        }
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

    public BigDecimal getValorAlvo() {
        return valorAlvo;
    }

    public BigDecimal getValorAtual() {
        return valorAtual;
    }

    public LocalDate getPrazo() {
        return prazo;
    }

    public GoalStatus getStatus() {
        return status;
    }

    public LocalDateTime getDataCriacao() {
        return dataCriacao;
    }
}
