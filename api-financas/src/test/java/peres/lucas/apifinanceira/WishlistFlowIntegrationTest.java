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
class WishlistFlowIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Test
    void crudCompletoCompraEIsolamentoMultiTenantDaListaDeDesejos() throws Exception {
        register("ana.desejos@teste.com");
        register("bia.desejos@teste.com");
        Cookie ana = login("ana.desejos@teste.com");
        Cookie bia = login("bia.desejos@teste.com");
        Cookie csrf = csrf();

        // 401 sem sessão
        mockMvc.perform(get("/api/v1/desejos"))
                .andExpect(status().isUnauthorized());

        // 403 sem X-XSRF-TOKEN em POST
        mockMvc.perform(post("/api/v1/desejos")
                        .cookie(ana)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"nome":"Teclado Mecânico","valorEstimado":650.00,"prioridade":"MEDIA"}
                                """))
                .andExpect(status().isForbidden());

        // 400 Bad Request para validações de DTO
        mockMvc.perform(post("/api/v1/desejos")
                        .cookie(ana, csrf)
                        .header("X-XSRF-TOKEN", csrf.getValue())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"nome":"  ","valorEstimado":0}
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.campos.nome").exists())
                .andExpect(jsonPath("$.campos.valorEstimado").exists());

        // 201 Created com trim(), defaults (MEDIA, DESEJADO) e ignorando usuarioId espúrio
        String createdJson = mockMvc.perform(post("/api/v1/desejos")
                        .cookie(ana, csrf)
                        .header("X-XSRF-TOKEN", csrf.getValue())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"nome":"  Cadeira Ergonômica  ","valorEstimado":1899.90,"observacao":"  Aguardar Black Friday  ","usuarioId":"outro-id"}
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.nome").value("Cadeira Ergonômica"))
                .andExpect(jsonPath("$.valorEstimado").value(1899.9))
                .andExpect(jsonPath("$.prioridade").value("MEDIA"))
                .andExpect(jsonPath("$.status").value("DESEJADO"))
                .andExpect(jsonPath("$.observacao").value("Aguardar Black Friday"))
                .andExpect(jsonPath("$.dataCriacao").exists())
                .andReturn().getResponse().getContentAsString();
        String id = JsonPath.read(createdJson, "$.id");

        // Listagem isolada por usuário (ana vê 1, bia vê 0)
        mockMvc.perform(get("/api/v1/desejos").cookie(ana))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].id").value(id));
        mockMvc.perform(get("/api/v1/desejos").cookie(bia))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(0));

        // 403 sem CSRF em PUT, PATCH /comprar e DELETE
        mockMvc.perform(put("/api/v1/desejos/{id}", id)
                        .cookie(ana)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"nome":"Cadeira","valorEstimado":1800.00,"prioridade":"ALTA","status":"DESEJADO"}
                                """))
                .andExpect(status().isForbidden());
        mockMvc.perform(patch("/api/v1/desejos/{id}/comprar", id).cookie(ana))
                .andExpect(status().isForbidden());
        mockMvc.perform(delete("/api/v1/desejos/{id}", id).cookie(ana))
                .andExpect(status().isForbidden());

        // Anti-IDOR: bia tentando editar, comprar ou excluir desejo de ana recebe 404 Not Found
        mockMvc.perform(put("/api/v1/desejos/{id}", id)
                        .cookie(bia, csrf)
                        .header("X-XSRF-TOKEN", csrf.getValue())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"nome":"Fraude","valorEstimado":100.00,"prioridade":"BAIXA","status":"DESEJADO"}
                                """))
                .andExpect(status().isNotFound());
        mockMvc.perform(patch("/api/v1/desejos/{id}/comprar", id)
                        .cookie(bia, csrf)
                        .header("X-XSRF-TOKEN", csrf.getValue()))
                .andExpect(status().isNotFound());
        mockMvc.perform(delete("/api/v1/desejos/{id}", id)
                        .cookie(bia, csrf)
                        .header("X-XSRF-TOKEN", csrf.getValue()))
                .andExpect(status().isNotFound());

        // 200 OK na atualização pelo dono
        mockMvc.perform(put("/api/v1/desejos/{id}", id)
                        .cookie(ana, csrf)
                        .header("X-XSRF-TOKEN", csrf.getValue())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"nome":"  Cadeira Herman Miller  ","valorEstimado":4200.00,"prioridade":"ALTA","status":"DESEJADO","observacao":""}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(id))
                .andExpect(jsonPath("$.nome").value("Cadeira Herman Miller"))
                .andExpect(jsonPath("$.valorEstimado").value(4200.0))
                .andExpect(jsonPath("$.prioridade").value("ALTA"))
                .andExpect(jsonPath("$.status").value("DESEJADO"))
                .andExpect(jsonPath("$.observacao").doesNotExist());

        // PATCH /{id}/comprar -> transiciona DESEJADO para COMPRADO
        mockMvc.perform(patch("/api/v1/desejos/{id}/comprar", id)
                        .cookie(ana, csrf)
                        .header("X-XSRF-TOKEN", csrf.getValue()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(id))
                .andExpect(jsonPath("$.status").value("COMPRADO"));

        // Segunda tentativa de comprar retorna 400 Bad Request
        mockMvc.perform(patch("/api/v1/desejos/{id}/comprar", id)
                        .cookie(ana, csrf)
                        .header("X-XSRF-TOKEN", csrf.getValue()))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.mensagem").value("Item já está marcado como comprado"));

        // 204 No Content na exclusão pelo dono e 404 ao tentar excluir novamente
        mockMvc.perform(delete("/api/v1/desejos/{id}", id)
                        .cookie(ana, csrf)
                        .header("X-XSRF-TOKEN", csrf.getValue()))
                .andExpect(status().isNoContent());
        mockMvc.perform(delete("/api/v1/desejos/{id}", id)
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
