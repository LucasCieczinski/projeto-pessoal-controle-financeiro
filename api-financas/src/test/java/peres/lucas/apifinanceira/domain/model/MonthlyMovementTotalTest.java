package peres.lucas.apifinanceira.domain.model;

import org.junit.jupiter.api.Test;
import peres.lucas.apifinanceira.domain.exception.InvalidRequestException;

import java.math.BigDecimal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class MonthlyMovementTotalTest {

    @Test
    void calculaResultadoComPrecisaoBigDecimalENormalizaNulos() {
        var positivo = new MonthlyMovementTotal(2025, 2, new BigDecimal("1500.55"), new BigDecimal("420.15"));
        assertThat(positivo.resultado()).isEqualByComparingTo("1080.40");

        var negativo = new MonthlyMovementTotal(2025, 3, new BigDecimal("100.00"), new BigDecimal("250.75"));
        assertThat(negativo.resultado()).isEqualByComparingTo("-150.75");

        var comNulos = new MonthlyMovementTotal(2025, 4, null, null);
        assertThat(comNulos.entradas()).isEqualByComparingTo("0.00");
        assertThat(comNulos.saidas()).isEqualByComparingTo("0.00");
        assertThat(comNulos.resultado()).isEqualByComparingTo("0.00");
    }

    @Test
    void rejeitaMesForaDoIntervaloValido() {
        assertThatThrownBy(() -> new MonthlyMovementTotal(2025, 0, BigDecimal.ZERO, BigDecimal.ZERO))
                .isInstanceOf(InvalidRequestException.class);
        assertThatThrownBy(() -> new MonthlyMovementTotal(2025, 13, BigDecimal.ZERO, BigDecimal.ZERO))
                .isInstanceOf(InvalidRequestException.class);
    }
}
