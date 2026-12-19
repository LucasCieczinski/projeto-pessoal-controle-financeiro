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

import java.time.LocalDate;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
class PurchaseRecommendationFlowIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Test
    void panoramaESimulacaoComValidacoesCsrfAntiIdorEDividaAtrasada() throws Exception {
        register("ana.rec@teste.com");
        register("bia.rec@teste.com");
        Cookie ana = login("ana.rec@teste.com");
        Cookie bia = login("bia.rec@teste.com");
        Cookie csrf = csrf();

        // 401 sem sessão
        mockMvc.perform(get("/api/v1/recomendacoes/panorama"))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(post("/api/v1/recomendacoes/simular")
                        .cookie(csrf)
                        .header("X-XSRF-TOKEN", csrf.getValue())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"descricao":"Mouse","valor":200.00,"formaPagamento":"A_VISTA","parcelas":1}
                                """))
                .andExpect(status().isUnauthorized());

        // 403 sem X-XSRF-TOKEN em POST
        mockMvc.perform(post("/api/v1/recomendacoes/simular")
                        .cookie(ana)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"descricao":"Mouse","valor":200.00,"formaPagamento":"A_VISTA","parcelas":1}
                                """))
                .andExpect(status().isForbidden());

        // 400 para Bean Validation e regras de entrada
        mockMvc.perform(post("/api/v1/recomendacoes/simular")
                        .cookie(ana, csrf)
                        .header("X-XSRF-TOKEN", csrf.getValue())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"valor":0,"parcelas":49}
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.campos.formaPagamento").exists())
                .andExpect(jsonPath("$.campos.valor").exists())
                .andExpect(jsonPath("$.campos.parcelas").exists());

        mockMvc.perform(post("/api/v1/recomendacoes/simular")
                        .cookie(ana, csrf)
                        .header("X-XSRF-TOKEN", csrf.getValue())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"formaPagamento":"A_VISTA","parcelas":1}
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.mensagem").value("Descrição da compra é obrigatória"));

        // Cadastra base financeira para ana
        String today = LocalDate.now().toString();
        mockMvc.perform(post("/api/v1/movimentacoes")
                        .cookie(ana, csrf)
                        .header("X-XSRF-TOKEN", csrf.getValue())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"descricao":"Saldo inicial","valor":6000.00,"tipo":"ENTRADA","categoria":"Salário","dataMovimentacao":"%s"}
                                """.formatted(today)))
                .andExpect(status().isCreated());

        mockMvc.perform(post("/api/v1/rendas")
                        .cookie(ana, csrf)
                        .header("X-XSRF-TOKEN", csrf.getValue())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"fonte":"Salário","valorBase":5000.00,"ativo":true}
                                """))
                .andExpect(status().isCreated());

        mockMvc.perform(post("/api/v1/gastos-recorrentes")
                        .cookie(ana, csrf)
                        .header("X-XSRF-TOKEN", csrf.getValue())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"descricao":"Aluguel","valor":1800.00,"diaVencimento":5,"ativo":true}
                                """))
                .andExpect(status().isCreated());

        mockMvc.perform(post("/api/v1/metas")
                        .cookie(ana, csrf)
                        .header("X-XSRF-TOKEN", csrf.getValue())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"nome":"Reserva","valorAlvo":5000.00,"valorAtual":1000.00}
                                """))
                .andExpect(status().isCreated());

        String cardJson = mockMvc.perform(post("/api/v1/cartoes")
                        .cookie(ana, csrf)
                        .header("X-XSRF-TOKEN", csrf.getValue())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"nomeCartao":"Cartão Principal","limite":5000.00,"diaFechamento":10,"diaVencimento":20}
                                """))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        String cardId = JsonPath.read(cardJson, "$.id");

        String wishJson = mockMvc.perform(post("/api/v1/desejos")
                        .cookie(ana, csrf)
                        .header("X-XSRF-TOKEN", csrf.getValue())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"nome":"Monitor 27","valorEstimado":1200.00,"prioridade":"ALTA"}
                                """))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        String wishId = JsonPath.read(wishJson, "$.id");

        // Anti-IDOR: bia não pode simular usando desejoId ou cartaoId de ana (404)
        mockMvc.perform(post("/api/v1/recomendacoes/simular")
                        .cookie(bia, csrf)
                        .header("X-XSRF-TOKEN", csrf.getValue())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"desejoId":"%s","formaPagamento":"A_VISTA","parcelas":1}
                                """.formatted(wishId)))
                .andExpect(status().isNotFound());

        mockMvc.perform(post("/api/v1/recomendacoes/simular")
                        .cookie(bia, csrf)
                        .header("X-XSRF-TOKEN", csrf.getValue())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"descricao":"Teste","valor":300.00,"formaPagamento":"CARTAO_CREDITO","parcelas":3,"cartaoId":"%s"}
                                """.formatted(cardId)))
                .andExpect(status().isNotFound());

        // GET /panorama de ana -> caixaLivre = 6000 - 1000 = 5000; reservaMinima = 1800
        mockMvc.perform(get("/api/v1/recomendacoes/panorama").cookie(ana))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.panoramaAtual.saldoAcumulado").value(6000.0))
                .andExpect(jsonPath("$.panoramaAtual.totalReservadoMetas").value(1000.0))
                .andExpect(jsonPath("$.panoramaAtual.caixaLivre").value(5000.0))
                .andExpect(jsonPath("$.panoramaAtual.origemRenda").value("RENDAS_ATIVAS"))
                .andExpect(jsonPath("$.desejosAvaliados.length()").value(1))
                .andExpect(jsonPath("$.desejosAvaliados[0].desejoId").value(wishId))
                .andExpect(jsonPath("$.desejosAvaliados[0].vereditoSugerido").value("COMPRAR_A_VISTA"));

        // Anti-IDOR de leitura: GET /panorama de bia não deve enxergar saldos, metas ou desejos de ana
        mockMvc.perform(get("/api/v1/recomendacoes/panorama").cookie(bia))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.panoramaAtual.saldoAcumulado").value(0.0))
                .andExpect(jsonPath("$.panoramaAtual.totalReservadoMetas").value(0.0))
                .andExpect(jsonPath("$.desejosAvaliados.length()").value(0));

        // Simulação vinculada a desejoId (à vista -> COMPRAR_A_VISTA)
        mockMvc.perform(post("/api/v1/recomendacoes/simular")
                        .cookie(ana, csrf)
                        .header("X-XSRF-TOKEN", csrf.getValue())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"desejoId":"%s","formaPagamento":"A_VISTA","parcelas":1,"cartaoId":"%s"}
                                """.formatted(wishId, cardId)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.descricao").value("Monitor 27"))
                .andExpect(jsonPath("$.veredito").value("COMPRAR_A_VISTA"))
                .andExpect(jsonPath("$.melhorCartao.cartaoId").value(cardId))
                .andExpect(jsonPath("$.melhorCartao.melhorDiaCompra").value(11))
                .andExpect(jsonPath("$.cenariosAlternativos.length()").value(3));

        // Cadastra dívida ATRASADA para ana -> bloqueia simulação para AGUARDAR
        mockMvc.perform(post("/api/v1/dividas")
                        .cookie(ana, csrf)
                        .header("X-XSRF-TOKEN", csrf.getValue())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"credor":"Banco","valorTotal":600.00,"totalParcelas":2,"parcelasPagas":0,"status":"ATRASADA"}
                                """))
                .andExpect(status().isCreated());

        mockMvc.perform(post("/api/v1/recomendacoes/simular")
                        .cookie(ana, csrf)
                        .header("X-XSRF-TOKEN", csrf.getValue())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"descricao":"Monitor 27","valor":1200.00,"formaPagamento":"A_VISTA","parcelas":1}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.veredito").value("AGUARDAR"))
                .andExpect(jsonPath("$.panoramaAtual.possuiDividaAtrasada").value(true));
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
