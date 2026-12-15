package peres.lucas.apifinanceira;

import com.jayway.jsonpath.JsonPath;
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

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
class GoalFlowIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Test
    void crudCompletoAportesResgatesEIsolamentoMultiTenantDeMetas() throws Exception {
        register("ana.metas@teste.com");
        register("bia.metas@teste.com");
        Cookie ana = login("ana.metas@teste.com");
        Cookie bia = login("bia.metas@teste.com");
        Cookie csrf = csrf();

        // 401 sem sessão
        mockMvc.perform(get("/api/v1/metas"))
                .andExpect(status().isUnauthorized());

        // 403 sem X-XSRF-TOKEN em POST
        mockMvc.perform(post("/api/v1/metas")
                        .cookie(ana)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"nome":"Reserva","valorAlvo":5000.00,"valorAtual":0}
                                """))
                .andExpect(status().isForbidden());

        // 400 Bad Request para validações de DTO
        mockMvc.perform(post("/api/v1/metas")
                        .cookie(ana, csrf)
                        .header("X-XSRF-TOKEN", csrf.getValue())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"nome":"  ","valorAlvo":0,"valorAtual":-1}
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.campos.nome").exists())
                .andExpect(jsonPath("$.campos.valorAlvo").exists())
                .andExpect(jsonPath("$.campos.valorAtual").exists());

        // 201 Created com trim(), valorAtual=0 default e ignorando usuarioId espúrio
        String createdJson = mockMvc.perform(post("/api/v1/metas")
                        .cookie(ana, csrf)
                        .header("X-XSRF-TOKEN", csrf.getValue())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"nome":"  Reserva de Emergência  ","valorAlvo":1000.00,"prazo":"2027-12-31","usuarioId":"outro-id"}
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.nome").value("Reserva de Emergência"))
                .andExpect(jsonPath("$.valorAlvo").value(1000.0))
                .andExpect(jsonPath("$.valorAtual").value(0.0))
                .andExpect(jsonPath("$.prazo").value("2027-12-31"))
                .andExpect(jsonPath("$.status").value("EM_ANDAMENTO"))
                .andExpect(jsonPath("$.dataCriacao").exists())
                .andReturn().getResponse().getContentAsString();
        String id = JsonPath.read(createdJson, "$.id");

        // Listagem isolada por usuário (ana vê 1, bia vê 0)
        mockMvc.perform(get("/api/v1/metas").cookie(ana))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].id").value(id));
        mockMvc.perform(get("/api/v1/metas").cookie(bia))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(0));

        // 403 sem CSRF em PUT, PATCH /aportar, PATCH /resgatar e DELETE
        mockMvc.perform(put("/api/v1/metas/{id}", id)
                        .cookie(ana)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"nome":"Reserva","valorAlvo":1000.00,"valorAtual":100.00}
                                """))
                .andExpect(status().isForbidden());
        mockMvc.perform(patch("/api/v1/metas/{id}/aportar", id)
                        .cookie(ana)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"valor":100.00}
                                """))
                .andExpect(status().isForbidden());
        mockMvc.perform(patch("/api/v1/metas/{id}/resgatar", id)
                        .cookie(ana)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"valor":50.00}
                                """))
                .andExpect(status().isForbidden());
        mockMvc.perform(delete("/api/v1/metas/{id}", id).cookie(ana))
                .andExpect(status().isForbidden());

        // Anti-IDOR: bia tentando editar, aportar, resgatar ou excluir meta de ana recebe 404 Not Found
        mockMvc.perform(put("/api/v1/metas/{id}", id)
                        .cookie(bia, csrf)
                        .header("X-XSRF-TOKEN", csrf.getValue())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"nome":"Fraude","valorAlvo":100.00,"valorAtual":0}
                                """))
                .andExpect(status().isNotFound());
        mockMvc.perform(patch("/api/v1/metas/{id}/aportar", id)
                        .cookie(bia, csrf)
                        .header("X-XSRF-TOKEN", csrf.getValue())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"valor":100.00}
                                """))
                .andExpect(status().isNotFound());
        mockMvc.perform(patch("/api/v1/metas/{id}/resgatar", id)
                        .cookie(bia, csrf)
                        .header("X-XSRF-TOKEN", csrf.getValue())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"valor":50.00}
                                """))
                .andExpect(status().isNotFound());
        mockMvc.perform(delete("/api/v1/metas/{id}", id)
                        .cookie(bia, csrf)
                        .header("X-XSRF-TOKEN", csrf.getValue()))
                .andExpect(status().isNotFound());

        // 200 OK na atualização pelo dono
        mockMvc.perform(put("/api/v1/metas/{id}", id)
                        .cookie(ana, csrf)
                        .header("X-XSRF-TOKEN", csrf.getValue())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"nome":"  Reserva Atualizada  ","valorAlvo":1000.00,"valorAtual":400.00,"prazo":"2028-01-15","status":"EM_ANDAMENTO"}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(id))
                .andExpect(jsonPath("$.nome").value("Reserva Atualizada"))
                .andExpect(jsonPath("$.valorAlvo").value(1000.0))
                .andExpect(jsonPath("$.valorAtual").value(400.0))
                .andExpect(jsonPath("$.status").value("EM_ANDAMENTO"));

        // PATCH /{id}/aportar -> atinge valorAlvo e promove para CONCLUIDA
        mockMvc.perform(patch("/api/v1/metas/{id}/aportar", id)
                        .cookie(ana, csrf)
                        .header("X-XSRF-TOKEN", csrf.getValue())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"valor":600.00}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.valorAtual").value(1000.0))
                .andExpect(jsonPath("$.status").value("CONCLUIDA"));

        // PATCH /{id}/resgatar com valor maior que saldo retorna 400 Bad Request
        mockMvc.perform(patch("/api/v1/metas/{id}/resgatar", id)
                        .cookie(ana, csrf)
                        .header("X-XSRF-TOKEN", csrf.getValue())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"valor":1200.00}
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.mensagem").value("Valor do resgate não pode exceder o saldo acumulado na meta"));

        // PATCH /{id}/resgatar válido reduz valorAtual e reabre para EM_ANDAMENTO
        mockMvc.perform(patch("/api/v1/metas/{id}/resgatar", id)
                        .cookie(ana, csrf)
                        .header("X-XSRF-TOKEN", csrf.getValue())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"valor":250.00}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.valorAtual").value(750.0))
                .andExpect(jsonPath("$.status").value("EM_ANDAMENTO"));

        // 204 No Content na exclusão pelo dono e 404 ao tentar excluir novamente
        mockMvc.perform(delete("/api/v1/metas/{id}", id)
                        .cookie(ana, csrf)
                        .header("X-XSRF-TOKEN", csrf.getValue()))
                .andExpect(status().isNoContent());
        mockMvc.perform(delete("/api/v1/metas/{id}", id)
                        .cookie(ana, csrf)
                        .header("X-XSRF-TOKEN", csrf.getValue()))
                .andExpect(status().isNotFound());
    }

    private void register(String email) throws Exception {
        mockMvc.perform(post("/api/v1/users")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"nome":"Pessoa Teste","email":"%s","senha":"senha123"}
                                """.formatted(email)))
                .andExpect(status().isCreated());
    }

    private Cookie login(String email) throws Exception {
        MockHttpServletResponse response = mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"email":"%s","senha":"senha123","remember":false}
                                """.formatted(email)))
                .andExpect(status().isNoContent())
                .andReturn().getResponse();
        return cookie(response, "atona_access");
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
