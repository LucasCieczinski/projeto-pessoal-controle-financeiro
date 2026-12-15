package peres.lucas.apifinanceira.domain.port;

import java.util.UUID;

/**
 * Porta de saída para emissão de tokens de acesso da sessão autenticada.
 */
public interface TokenProviderPort {

    String generateAccessToken(String email, UUID sessionId);

    long getAccessTokenExpirationMs();
}
