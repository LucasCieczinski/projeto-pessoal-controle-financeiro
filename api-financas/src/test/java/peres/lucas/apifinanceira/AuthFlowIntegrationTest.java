package peres.lucas.apifinanceira;

import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;
import peres.lucas.apifinanceira.domain.model.AuthSession;
import peres.lucas.apifinanceira.domain.port.AuthSessionRepositoryPort;
import peres.lucas.apifinanceira.domain.port.UserRepositoryPort;
import peres.lucas.apifinanceira.domain.model.User;

import java.time.Instant;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
class AuthFlowIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private AuthSessionRepositoryPort sessionRepository;

    @Autowired
    private UserRepositoryPort userRepository;

    @Test
    void cadastroLoginRefreshRotacaoELogout() throws Exception {
        String email = "fluxo.integracao@teste.com";
        register(email);

        MockHttpServletResponse login = login(email);
        Cookie access = cookie(login, "atona_access");
        Cookie refresh = cookie(login, "atona_refresh");
        assertThat(login.getContentAsString()).isEmpty();
        assertThat(login.getHeaders(HttpHeaders.SET_COOKIE))
                .anyMatch(value -> value.startsWith("atona_access=") && value.contains("HttpOnly"))
                .anyMatch(value -> value.startsWith("atona_refresh=") && value.contains("HttpOnly"))
                .anyMatch(value -> value.startsWith("XSRF-TOKEN=") && !value.contains("HttpOnly"));

        mockMvc.perform(get("/api/v1/users/me"))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/v1/users/me").header(HttpHeaders.AUTHORIZATION, "Bearer " + access.getValue()))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/v1/users/me").cookie(new Cookie("atona_access", "invalido")))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/v1/users/me").cookie(access))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.nome").value("Usuário Integração"))
                .andExpect(jsonPath("$.senha").doesNotExist());

        Cookie csrf = csrf();

        mockMvc.perform(post("/api/v1/auth/refresh").cookie(refresh, csrf))
                .andExpect(status().isForbidden());
        MockHttpServletResponse renewed = mockMvc.perform(post("/api/v1/auth/refresh")
                        .cookie(refresh, csrf)
                        .header("X-XSRF-TOKEN", csrf.getValue()))
                .andExpect(status().isNoContent())
                .andReturn().getResponse();
        Cookie newAccess = cookie(renewed, "atona_access");
        Cookie newRefresh = cookie(renewed, "atona_refresh");
        assertThat(newRefresh.getValue()).isNotEqualTo(refresh.getValue());

        mockMvc.perform(get("/api/v1/users/me").cookie(newAccess))
                .andExpect(status().isOk());

        mockMvc.perform(post("/api/v1/auth/logout")
                        .cookie(newRefresh, csrf)
                        .header("X-XSRF-TOKEN", csrf.getValue()))
                .andExpect(status().isNoContent());
        mockMvc.perform(get("/api/v1/users/me").cookie(newAccess))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void reusoDeRefreshTokenAposRotacaoRevogaSessaoImediatamente() throws Exception {
        String email = "reuso.integracao@teste.com";
        register(email);

        MockHttpServletResponse login = login(email);
        Cookie oldRefresh = cookie(login, "atona_refresh");
        Cookie csrf = csrf();

        MockHttpServletResponse renewed = mockMvc.perform(post("/api/v1/auth/refresh")
                        .cookie(oldRefresh, csrf)
                        .header("X-XSRF-TOKEN", csrf.getValue()))
                .andExpect(status().isNoContent())
                .andReturn().getResponse();
        Cookie newAccess = cookie(renewed, "atona_access");
        Cookie newRefresh = cookie(renewed, "atona_refresh");

        // Sessão ativa antes do reuso
        mockMvc.perform(get("/api/v1/users/me").cookie(newAccess))
                .andExpect(status().isOk());

        // Replay do token antigo deve retornar 401 E revogar toda a sessão
        mockMvc.perform(post("/api/v1/auth/refresh")
                        .cookie(oldRefresh, csrf)
                        .header("X-XSRF-TOKEN", csrf.getValue()))
                .andExpect(status().isUnauthorized());

        // Tanto o access token atual quanto o refresh token rotacionado ficam inválidos
        mockMvc.perform(get("/api/v1/users/me").cookie(newAccess))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(post("/api/v1/auth/refresh")
                        .cookie(newRefresh, csrf)
                        .header("X-XSRF-TOKEN", csrf.getValue()))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void expurgoRemoveApenasSessoesExpiradas() throws Exception {
        String email = "expurgo.integracao@teste.com";
        register(email);
        User user = userRepository.findByEmail(email).orElseThrow();

        UUID expiredId = UUID.randomUUID();
        UUID activeId = UUID.randomUUID();
        Instant now = Instant.now();

        sessionRepository.save(new AuthSession(
                expiredId,
                user.getId(),
                user.getEmail(),
                "a".repeat(64),
                now.minusSeconds(120),
                now.minusSeconds(3600),
                false
        ));
        sessionRepository.save(new AuthSession(
                activeId,
                user.getId(),
                user.getEmail(),
                "b".repeat(64),
                now.plusSeconds(3600),
                now.minusSeconds(60),
                false
        ));

        long removed = sessionRepository.deleteExpired(now);

        assertThat(removed).isEqualTo(1L);
        assertThat(sessionRepository.existsActiveForUser(expiredId, email, now.minusSeconds(7200))).isFalse();
        assertThat(sessionRepository.existsActiveForUser(activeId, email, now)).isTrue();
    }

    private void register(String email) throws Exception {
        mockMvc.perform(post("/api/v1/users")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"nome":"Usuário Integração","email":"%s","senha":"senha123"}
                                """.formatted(email)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.email").value(email))
                .andExpect(jsonPath("$.senha").doesNotExist());
    }

    private MockHttpServletResponse login(String email) throws Exception {
        return mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"email":"%s","senha":"senha123","remember":true}
                                """.formatted(email)))
                .andExpect(status().isNoContent())
                .andReturn().getResponse();
    }

    private Cookie csrf() throws Exception {
        return cookie(mockMvc.perform(get("/api/v1/auth/csrf"))
                .andExpect(status().isNoContent())
                .andReturn().getResponse(), "XSRF-TOKEN");
    }

    private Cookie cookie(MockHttpServletResponse response, String name) {
        String prefix = name + "=";
        String header = response.getHeaders(HttpHeaders.SET_COOKIE).stream()
                .filter(value -> value.startsWith(prefix))
                .findFirst()
                .orElseThrow(() -> new AssertionError("Cookie ausente: " + name));
        return new Cookie(name, header.substring(prefix.length()).split(";", 2)[0]);
    }
}
