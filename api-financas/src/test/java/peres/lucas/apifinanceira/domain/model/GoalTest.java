package peres.lucas.apifinanceira.domain.model;

import org.junit.jupiter.api.Test;
import peres.lucas.apifinanceira.domain.exception.InvalidRequestException;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class GoalTest {

    @Test
    void criaMetaComTrimEDefaultsEValorAtualZero() {
        UUID userId = UUID.randomUUID();
        LocalDate prazo = LocalDate.of(2027, 12, 31);

        Goal goal = Goal.nova(userId, "  Reserva de Emergência  ", new BigDecimal("10000.00"), null, prazo, null);

        assertThat(goal.getId()).isNull();
        assertThat(goal.getUsuarioId()).isEqualTo(userId);
        assertThat(goal.getNome()).isEqualTo("Reserva de Emergência");
        assertThat(goal.getValorAlvo()).isEqualByComparingTo("10000.00");
        assertThat(goal.getValorAtual()).isEqualByComparingTo("0.00");
        assertThat(goal.getPrazo()).isEqualTo(prazo);
        assertThat(goal.getStatus()).isEqualTo(GoalStatus.EM_ANDAMENTO);
        assertThat(goal.getDataCriacao()).isNotNull();
    }

    @Test
    void promoveAutomaticamenteParaConcluidaQuandoValorAtualAtingeValorAlvoNaCriacaoOuAtualizacao() {
        UUID userId = UUID.randomUUID();
        Goal goal = Goal.nova(
                userId,
                "Notebook",
                new BigDecimal("5000.00"),
                new BigDecimal("5000.00"),
                null,
                GoalStatus.EM_ANDAMENTO
        );

        assertThat(goal.getStatus()).isEqualTo(GoalStatus.CONCLUIDA);

        goal.atualizarDados("Notebook", new BigDecimal("6000.00"), new BigDecimal("3000.00"), null, GoalStatus.EM_ANDAMENTO);
        assertThat(goal.getStatus()).isEqualTo(GoalStatus.EM_ANDAMENTO);

        goal.atualizarDados("Notebook", new BigDecimal("6000.00"), new BigDecimal("6500.00"), null, null);
        assertThat(goal.getStatus()).isEqualTo(GoalStatus.CONCLUIDA);

        goal.atualizarDados("Notebook", new BigDecimal("6000.00"), new BigDecimal("6500.00"), null, GoalStatus.CANCELADA);
        assertThat(goal.getStatus()).isEqualTo(GoalStatus.CANCELADA);
    }

    @Test
    void aportarSomaValorEPromoveParaConcluidaEResgatarSubtraiEReabre() {
        Goal goal = Goal.nova(
                UUID.randomUUID(),
                "Viagem",
                new BigDecimal("3000.00"),
                new BigDecimal("1000.00"),
                null,
                GoalStatus.EM_ANDAMENTO
        );

        goal.aportar(new BigDecimal("500.00"));
        assertThat(goal.getValorAtual()).isEqualByComparingTo("1500.00");
        assertThat(goal.getStatus()).isEqualTo(GoalStatus.EM_ANDAMENTO);

        goal.aportar(new BigDecimal("1500.00"));
        assertThat(goal.getValorAtual()).isEqualByComparingTo("3000.00");
        assertThat(goal.getStatus()).isEqualTo(GoalStatus.CONCLUIDA);

        goal.resgatar(new BigDecimal("200.00"));
        assertThat(goal.getValorAtual()).isEqualByComparingTo("2800.00");
        assertThat(goal.getStatus()).isEqualTo(GoalStatus.EM_ANDAMENTO);
    }

    @Test
    void rejeitaDadosInvalidosEOperacoesEmMetaCanceladaOuSaldoInsuficiente() {
        UUID userId = UUID.randomUUID();

        assertThatThrownBy(() -> Goal.nova(userId, "   ", new BigDecimal("100.00"), BigDecimal.ZERO, null, null))
                .isInstanceOf(InvalidRequestException.class);
        assertThatThrownBy(() -> Goal.nova(userId, null, new BigDecimal("100.00"), BigDecimal.ZERO, null, null))
                .isInstanceOf(InvalidRequestException.class);
        assertThatThrownBy(() -> Goal.nova(userId, "a".repeat(101), new BigDecimal("100.00"), BigDecimal.ZERO, null, null))
                .isInstanceOf(InvalidRequestException.class);
        assertThatThrownBy(() -> Goal.nova(userId, "Meta", BigDecimal.ZERO, BigDecimal.ZERO, null, null))
                .isInstanceOf(InvalidRequestException.class);
        assertThatThrownBy(() -> Goal.nova(userId, "Meta", new BigDecimal("100.00"), new BigDecimal("-1.00"), null, null))
                .isInstanceOf(InvalidRequestException.class);

        Goal goal = Goal.nova(userId, "Reserva", new BigDecimal("1000.00"), new BigDecimal("200.00"), null, GoalStatus.EM_ANDAMENTO);

        assertThatThrownBy(() -> goal.aportar(BigDecimal.ZERO))
                .isInstanceOf(InvalidRequestException.class);
        assertThatThrownBy(() -> goal.aportar(null))
                .isInstanceOf(InvalidRequestException.class);
        assertThatThrownBy(() -> goal.resgatar(BigDecimal.ZERO))
                .isInstanceOf(InvalidRequestException.class);
        assertThatThrownBy(() -> goal.resgatar(new BigDecimal("200.01")))
                .isInstanceOf(InvalidRequestException.class)
                .hasMessageContaining("saldo acumulado");

        goal.atualizarDados("Reserva", new BigDecimal("1000.00"), new BigDecimal("200.00"), null, GoalStatus.CANCELADA);
        assertThatThrownBy(() -> goal.aportar(new BigDecimal("10.00")))
                .isInstanceOf(InvalidRequestException.class)
                .hasMessageContaining("cancelada");
        assertThatThrownBy(() -> goal.resgatar(new BigDecimal("10.00")))
                .isInstanceOf(InvalidRequestException.class)
                .hasMessageContaining("cancelada");
    }
}
