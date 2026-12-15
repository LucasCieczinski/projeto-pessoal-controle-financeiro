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
import peres.lucas.apifinanceira.infrastructure.config.CorrelationIdFilter;

import static org.hamcrest.Matchers.blankOrNullString;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
public class ObservabilityIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Test
    void healthProbesEInfoDevemSerPublicosEGerarCorrelationIdAutomaticamente() throws Exception {
        mockMvc.perform(get("/actuator/health"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("UP"))
                .andExpect(header().exists(CorrelationIdFilter.CORRELATION_ID_HEADER))
                .andExpect(header().string(CorrelationIdFilter.CORRELATION_ID_HEADER, not(blankOrNullString())));

        mockMvc.perform(get("/actuator/health/liveness"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("UP"));

        mockMvc.perform(get("/actuator/health/readiness"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("UP"));

        mockMvc.perform(get("/actuator/info"))
                .andExpect(status().isOk());
    }

    @Test
    void devePreservarCorrelationIdEnviadoNaRequest() throws Exception {
        String customCorrelationId = "req-teste-portfolio-123";

        mockMvc.perform(get("/actuator/health")
                        .header(CorrelationIdFilter.CORRELATION_ID_HEADER, customCorrelationId))
                .andExpect(status().isOk())
                .andExpect(header().string(CorrelationIdFilter.CORRELATION_ID_HEADER, customCorrelationId));
    }

    @Test
    void metricsEPrometheusNaPortaPrincipalExigemAutenticacaoEExpoemMetricasAposLogin() throws Exception {
        mockMvc.perform(get("/actuator/metrics"))
                .andExpect(status().isUnauthorized())
                .andExpect(header().exists(CorrelationIdFilter.CORRELATION_ID_HEADER));

        mockMvc.perform(get("/actuator/prometheus"))
                .andExpect(status().isUnauthorized())
                .andExpect(header().exists(CorrelationIdFilter.CORRELATION_ID_HEADER));

        mockMvc.perform(post("/api/v1/users")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"nome":"Observabilidade","email":"obs.teste@atona.app","senha":"senha123"}
                                """))
                .andExpect(status().isCreated());

        MockHttpServletResponse loginResponse = mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"email":"obs.teste@atona.app","senha":"senha123","remember":false}
                                """))
                .andExpect(status().isNoContent())
                .andReturn().getResponse();

        String accessHeader = loginResponse.getHeaders(HttpHeaders.SET_COOKIE).stream()
                .filter(v -> v.startsWith("atona_access="))
                .findFirst()
                .orElseThrow();
        Cookie accessCookie = new Cookie("atona_access", accessHeader.substring("atona_access=".length()).split(";", 2)[0]);

        mockMvc.perform(get("/actuator/prometheus").cookie(accessCookie))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("atona_auth_login_total")))
                .andExpect(content().string(containsString("application=\"api-financeira\"")));
    }
}
