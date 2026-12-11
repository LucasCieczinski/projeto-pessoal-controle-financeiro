package peres.lucas.apifinanceira.domain.model;

import org.junit.jupiter.api.Test;
import peres.lucas.apifinanceira.domain.exception.InvalidRequestException;

import java.math.BigDecimal;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class WishlistItemTest {

    @Test
    void criaDesejoComTrimEDefaultsEObservacaoEmBrancoNula() {
        UUID userId = UUID.randomUUID();
        WishlistItem item = WishlistItem.novo(
                userId,
                "  Monitor Ultrawide  ",
                new BigDecimal("2499.90"),
                null,
                null,
                "   "
        );

        assertThat(item.getId()).isNull();
        assertThat(item.getUsuarioId()).isEqualTo(userId);
        assertThat(item.getNome()).isEqualTo("Monitor Ultrawide");
        assertThat(item.getValorEstimado()).isEqualByComparingTo("2499.90");
        assertThat(item.getPrioridade()).isEqualTo(WishlistPriority.MEDIA);
        assertThat(item.getStatus()).isEqualTo(WishlistStatus.DESEJADO);
        assertThat(item.getObservacao()).isNull();
        assertThat(item.getDataCriacao()).isNotNull();
    }

    @Test
    void marcaComoCompradoECancelaComTransicoesValidas() {
        WishlistItem item = WishlistItem.novo(
                UUID.randomUUID(),
                "Cadeira Ergonômica",
                new BigDecimal("1800.00"),
                WishlistPriority.ALTA,
                WishlistStatus.DESEJADO,
                "  Esperar promoção  "
        );

        assertThat(item.getObservacao()).isEqualTo("Esperar promoção");

        item.marcarComoComprado();
        assertThat(item.getStatus()).isEqualTo(WishlistStatus.COMPRADO);

        assertThatThrownBy(item::marcarComoComprado)
                .isInstanceOf(InvalidRequestException.class)
                .hasMessage("Item já está marcado como comprado");
        assertThatThrownBy(item::cancelar)
                .isInstanceOf(InvalidRequestException.class)
                .hasMessage("Não é possível cancelar um item já comprado");

        WishlistItem outro = WishlistItem.novo(
                UUID.randomUUID(),
                "Fone Bluetooth",
                new BigDecimal("600.00"),
                WishlistPriority.BAIXA,
                WishlistStatus.DESEJADO,
                null
        );
        outro.cancelar();
        assertThat(outro.getStatus()).isEqualTo(WishlistStatus.CANCELADO);

        assertThatThrownBy(outro::marcarComoComprado)
                .isInstanceOf(InvalidRequestException.class)
                .hasMessage("Não é possível comprar um item cancelado");
    }

    @Test
    void rejeitaDadosInvalidos() {
        UUID userId = UUID.randomUUID();

        assertThatThrownBy(() -> WishlistItem.novo(userId, null, new BigDecimal("100.00"), null, null, null))
                .isInstanceOf(InvalidRequestException.class);
        assertThatThrownBy(() -> WishlistItem.novo(userId, "   ", new BigDecimal("100.00"), null, null, null))
                .isInstanceOf(InvalidRequestException.class);
        assertThatThrownBy(() -> WishlistItem.novo(userId, "a".repeat(121), new BigDecimal("100.00"), null, null, null))
                .isInstanceOf(InvalidRequestException.class);
        assertThatThrownBy(() -> WishlistItem.novo(userId, "Item", BigDecimal.ZERO, null, null, null))
                .isInstanceOf(InvalidRequestException.class);
        assertThatThrownBy(() -> WishlistItem.novo(userId, "Item", null, null, null, null))
                .isInstanceOf(InvalidRequestException.class);
        assertThatThrownBy(() -> WishlistItem.novo(userId, "Item", new BigDecimal("100.00"), null, null, "x".repeat(256)))
                .isInstanceOf(InvalidRequestException.class);
    }
}
