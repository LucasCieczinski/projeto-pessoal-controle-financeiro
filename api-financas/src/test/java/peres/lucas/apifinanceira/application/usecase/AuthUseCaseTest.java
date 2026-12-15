package peres.lucas.apifinanceira.application.usecase;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.crypto.password.PasswordEncoder;
import peres.lucas.apifinanceira.application.dto.LoginDto;
import peres.lucas.apifinanceira.domain.exception.InvalidCredentialException;
import peres.lucas.apifinanceira.domain.model.AuthSession;
import peres.lucas.apifinanceira.domain.model.User;
import peres.lucas.apifinanceira.domain.port.AuthSessionRepositoryPort;
import peres.lucas.apifinanceira.domain.port.TelemetryPort;
import peres.lucas.apifinanceira.domain.port.TokenProviderPort;
import peres.lucas.apifinanceira.domain.port.UserRepositoryPort;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Instant;
import java.time.LocalDateTime;
import java.util.HexFormat;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AuthUseCaseTest {

    @Mock private UserRepositoryPort userRepository;
    @Mock private AuthSessionRepositoryPort sessionRepository;
    @Mock private PasswordEncoder passwordEncoder;
    @Mock private TokenProviderPort tokenProvider;
    @Mock private TelemetryPort telemetryPort;

    private AuthUseCase authUseCase;

    @BeforeEach
    void setUp() {
        authUseCase = new AuthUseCase(userRepository, sessionRepository, passwordEncoder, tokenProvider,
                86400000L, 2592000000L, telemetryPort);
    }

    private User buildUser() {
        return new User(
                UUID.randomUUID(),
                "Lucas Peres",
                "lucas@teste.com",
                "hashBcryptSimulado",
                LocalDateTime.now()
        );
    }

    private LoginDto login(String email, String senha) {
        LoginDto dto = new LoginDto();
        dto.setEmail(email);
        dto.setSenha(senha);
        return dto;
    }

    @Test
    void credenciaisValidasCriamSessaoComHashENaoRetornamSenha() {
        when(userRepository.findByEmail("lucas@teste.com")).thenReturn(Optional.of(buildUser()));
        when(passwordEncoder.matches("senha123", "hashBcryptSimulado")).thenReturn(true);
        when(tokenProvider.generateAccessToken(eq("lucas@teste.com"), any(UUID.class))).thenReturn("jwt-gerado");
        when(tokenProvider.getAccessTokenExpirationMs()).thenReturn(900000L);

        SessionTokens tokens = authUseCase.login(login("Lucas@Teste.com", "senha123"));

        assertThat(tokens.accessToken()).isEqualTo("jwt-gerado");
        assertThat(tokens.refreshToken()).isNotBlank();
        assertThat(tokens.persistent()).isFalse();
        var saved = ArgumentCaptor.forClass(AuthSession.class);
        verify(sessionRepository).save(saved.capture());
        verify(telemetryPort).recordLogin(true);
        assertThat(saved.getValue().getRefreshTokenHash()).isNotEqualTo(tokens.refreshToken()).hasSize(64);
    }

    @Test
    void emailInexistenteRejeitado() {
        LoginDto request = login("naoexiste@teste.com", "senha123");
        when(userRepository.findByEmail("naoexiste@teste.com")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> authUseCase.login(request))
                .isInstanceOf(InvalidCredentialException.class);
        verify(telemetryPort).recordLogin(false);
    }

    @Test
    void senhaIncorretaRejeitada() {
        LoginDto request = login("lucas@teste.com", "senhaErrada");
        when(userRepository.findByEmail("lucas@teste.com")).thenReturn(Optional.of(buildUser()));
        when(passwordEncoder.matches("senhaErrada", "hashBcryptSimulado")).thenReturn(false);

        assertThatThrownBy(() -> authUseCase.login(request))
                .isInstanceOf(InvalidCredentialException.class);
        verify(telemetryPort).recordLogin(false);
    }

    @Test
    void reusoDeRefreshTokenAposRotacaoRevogaSessaoERegistraMetrica() throws Exception {
        UUID sessionId = UUID.randomUUID();
        String currentToken = sessionId + ".tokenAtualValido";
        String currentHash = HexFormat.of().formatHex(
                MessageDigest.getInstance("SHA-256").digest(currentToken.getBytes(StandardCharsets.UTF_8)));

        AuthSession session = new AuthSession(
                sessionId,
                UUID.randomUUID(),
                "lucas@teste.com",
                currentHash,
                Instant.now().plusSeconds(3600),
                Instant.now().minusSeconds(60),
                true
        );
        when(sessionRepository.findForUpdate(sessionId)).thenReturn(Optional.of(session));

        Optional<SessionTokens> result = authUseCase.refresh(sessionId + ".tokenAntigoRoubado");

        assertThat(result).isEmpty();
        verify(sessionRepository).deleteById(sessionId);
        verify(telemetryPort).recordRefresh("reuse_detected");
    }

    @Test
    void refreshDeSessaoExpiradaRemoveSessaoERegistraExpired() {
        UUID sessionId = UUID.randomUUID();
        AuthSession expired = new AuthSession(
                sessionId,
                UUID.randomUUID(),
                "lucas@teste.com",
                "hashQualquer",
                Instant.now().minusSeconds(10),
                Instant.now().minusSeconds(3600),
                false
        );
        when(sessionRepository.findForUpdate(sessionId)).thenReturn(Optional.of(expired));

        Optional<SessionTokens> result = authUseCase.refresh(sessionId + ".qualquerToken");

        assertThat(result).isEmpty();
        verify(sessionRepository).deleteById(sessionId);
        verify(telemetryPort).recordRefresh("expired");
    }

    @Test
    void purgeExpiredSessionsDelegaParaRepositorio() {
        when(sessionRepository.deleteExpired(any(Instant.class))).thenReturn(3L);

        long removed = authUseCase.purgeExpiredSessions();

        assertThat(removed).isEqualTo(3L);
        verify(sessionRepository).deleteExpired(any(Instant.class));
    }
}
