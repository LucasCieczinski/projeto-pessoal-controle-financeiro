package peres.lucas.apifinanceira.infrastructure.security;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import peres.lucas.apifinanceira.application.usecase.AuthUseCase;

@Component
public class AuthSessionCleanupScheduler {

    private static final Logger LOGGER = LoggerFactory.getLogger(AuthSessionCleanupScheduler.class);

    private final AuthUseCase authUseCase;

    public AuthSessionCleanupScheduler(AuthUseCase authUseCase) {
        this.authUseCase = authUseCase;
    }

    @Scheduled(fixedDelayString = "${app.auth.session-cleanup-ms:3600000}")
    public void cleanUpExpiredSessions() {
        long removed = authUseCase.purgeExpiredSessions();
        if (removed > 0) {
            LOGGER.info("Expurgo agendado removeu {} sessão(ões) expirada(s)", removed);
        }
    }
}
