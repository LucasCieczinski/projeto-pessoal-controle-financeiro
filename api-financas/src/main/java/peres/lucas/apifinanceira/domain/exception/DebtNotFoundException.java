package peres.lucas.apifinanceira.domain.exception;

public class DebtNotFoundException extends ResourceNotFoundException {

    public DebtNotFoundException() {
        super("Dívida não encontrada");
    }

    public DebtNotFoundException(String message) {
        super(message);
    }
}
