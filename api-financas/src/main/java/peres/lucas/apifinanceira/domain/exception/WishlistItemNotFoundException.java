package peres.lucas.apifinanceira.domain.exception;

/**
 * Exceção lançada quando um item da lista de desejos não existe ou não pertence ao usuário autenticado.
 */
public class WishlistItemNotFoundException extends ResourceNotFoundException {

    public WishlistItemNotFoundException() {
        super("Item da lista de desejos não encontrado");
    }

    public WishlistItemNotFoundException(String message) {
        super(message);
    }
}
