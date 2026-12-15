package peres.lucas.apifinanceira.application.usecase;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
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
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Instant;
import java.util.Base64;
import java.util.HexFormat;
import java.util.Optional;
import java.util.UUID;

@Service
public class AuthUseCase {

    private static final Logger LOGGER = LoggerFactory.getLogger(AuthUseCase.class);

    private final UserRepositoryPort userRepository;
    private final AuthSessionRepositoryPort sessionRepository;
    private final PasswordEncoder passwordEncoder;
    private final TokenProviderPort tokenProvider;
    private final long sessionDurationMs;
    private final long rememberDurationMs;
    private final TelemetryPort telemetryPort;
    private final SecureRandom secureRandom = new SecureRandom();

    public AuthUseCase(UserRepositoryPort userRepository, AuthSessionRepositoryPort sessionRepository,
                       PasswordEncoder passwordEncoder, TokenProviderPort tokenProvider,
                       @Value("${app.auth.refresh-session-ms}") long sessionDurationMs,
                       @Value("${app.auth.refresh-remember-ms}") long rememberDurationMs) {
        this(userRepository, sessionRepository, passwordEncoder, tokenProvider,
                sessionDurationMs, rememberDurationMs, TelemetryPort.noop());
    }

    @Autowired
    public AuthUseCase(UserRepositoryPort userRepository, AuthSessionRepositoryPort sessionRepository,
                       PasswordEncoder passwordEncoder, TokenProviderPort tokenProvider,
                       @Value("${app.auth.refresh-session-ms}") long sessionDurationMs,
                       @Value("${app.auth.refresh-remember-ms}") long rememberDurationMs,
                       TelemetryPort telemetryPort) {
        if (sessionDurationMs <= 0 || rememberDurationMs <= 0) {
            throw new IllegalArgumentException("A duração do refresh token deve ser positiva");
        }
        this.userRepository = userRepository;
        this.sessionRepository = sessionRepository;
        this.passwordEncoder = passwordEncoder;
        this.tokenProvider = tokenProvider;
        this.sessionDurationMs = sessionDurationMs;
        this.rememberDurationMs = rememberDurationMs;
        this.telemetryPort = telemetryPort != null ? telemetryPort : TelemetryPort.noop();
    }

    @Transactional
    public SessionTokens login(LoginDto request) {
        String normalizedEmail = User.normalizeEmail(request.getEmail());
        User user = userRepository.findByEmail(normalizedEmail)
                .orElseThrow(() -> {
                    telemetryPort.recordLogin(false);
                    return new InvalidCredentialException("Email ou senha inválidos");
                });

        if (!passwordEncoder.matches(request.getSenha(), user.getSenhaHash())) {
            telemetryPort.recordLogin(false);
            throw new InvalidCredentialException("Email ou senha inválidos");
        }

        Instant now = Instant.now();
        UUID sessionId = UUID.randomUUID();
        boolean persistent = request.isRemember();
        long refreshMaxAgeMs = refreshDuration(persistent);
        String refreshToken = newRefreshToken(sessionId);

        AuthSession session = new AuthSession(
                sessionId,
                user.getId() != null ? user.getId() : UUID.randomUUID(),
                user.getEmail(),
                hash(refreshToken),
                now.plusMillis(refreshMaxAgeMs),
                now,
                persistent
        );
        sessionRepository.save(session);
        telemetryPort.recordLogin(true);

        return tokensFor(session, refreshToken, refreshMaxAgeMs);
    }

    @Transactional
    public Optional<SessionTokens> refresh(String refreshToken) {
        Optional<UUID> id = sessionIdFromRefreshToken(refreshToken);
        if (id.isEmpty()) {
            telemetryPort.recordRefresh("invalid");
            return Optional.empty();
        }
        Optional<AuthSession> found = sessionRepository.findForUpdate(id.get());
        if (found.isEmpty()) {
            telemetryPort.recordRefresh("invalid");
            return Optional.empty();
        }
        AuthSession session = found.get();
        Instant now = Instant.now();
        if (session.isExpired(now)) {
            sessionRepository.deleteById(session.getId());
            telemetryPort.recordRefresh("expired");
            return Optional.empty();
        }
        if (!matches(refreshToken, session.getRefreshTokenHash())) {
            sessionRepository.deleteById(session.getId());
            telemetryPort.recordRefresh("reuse_detected");
            LOGGER.warn("Reuso de refresh token detectado; sessão {} revogada", session.getId());
            return Optional.empty();
        }

        long refreshMaxAgeMs = refreshDuration(session.isPersistent());
        String rotatedToken = newRefreshToken(session.getId());
        session.rotate(hash(rotatedToken), now.plusMillis(refreshMaxAgeMs));
        sessionRepository.save(session);
        telemetryPort.recordRefresh("success");

        return Optional.of(tokensFor(session, rotatedToken, refreshMaxAgeMs));
    }

    @Transactional
    public void logout(String refreshToken) {
        sessionIdFromRefreshToken(refreshToken)
                .flatMap(sessionRepository::findForUpdate)
                .filter(session -> matches(refreshToken, session.getRefreshTokenHash()))
                .ifPresent(session -> sessionRepository.deleteById(session.getId()));
    }

    @Transactional
    public long purgeExpiredSessions() {
        return sessionRepository.deleteExpired(Instant.now());
    }

    private SessionTokens tokensFor(AuthSession session, String refreshToken, long refreshMaxAgeMs) {
        String accessToken = tokenProvider.generateAccessToken(session.getUsuarioEmail(), session.getId());
        return new SessionTokens(accessToken, refreshToken, session.isPersistent(),
                tokenProvider.getAccessTokenExpirationMs(), refreshMaxAgeMs);
    }

    private long refreshDuration(boolean persistent) {
        return persistent ? rememberDurationMs : sessionDurationMs;
    }

    private String newRefreshToken(UUID id) {
        byte[] randomBytes = new byte[32];
        secureRandom.nextBytes(randomBytes);
        return id + "." + Base64.getUrlEncoder().withoutPadding().encodeToString(randomBytes);
    }

    private Optional<UUID> sessionIdFromRefreshToken(String token) {
        if (token == null || token.length() < 38 || token.charAt(36) != '.') {
            return Optional.empty();
        }
        try {
            return Optional.of(UUID.fromString(token.substring(0, 36)));
        } catch (IllegalArgumentException e) {
            return Optional.empty();
        }
    }

    private boolean matches(String rawToken, String expectedHash) {
        return MessageDigest.isEqual(hash(rawToken).getBytes(StandardCharsets.US_ASCII),
                expectedHash.getBytes(StandardCharsets.US_ASCII));
    }

    private String hash(String rawToken) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256")
                    .digest(rawToken.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 não disponível", e);
        }
    }
}
