package peres.lucas.apifinanceira.infrastructure.security;

import org.junit.jupiter.api.Test;
import peres.lucas.apifinanceira.application.usecase.AuthUseCase;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class AuthSessionCleanupSchedulerTest {

    @Test
    void chamaExpurgoDeSessoesExpiradas() {
        AuthUseCase authUseCase = mock(AuthUseCase.class);
        when(authUseCase.purgeExpiredSessions()).thenReturn(2L);

        AuthSessionCleanupScheduler scheduler = new AuthSessionCleanupScheduler(authUseCase);
        scheduler.cleanUpExpiredSessions();

        verify(authUseCase).purgeExpiredSessions();
    }
}
