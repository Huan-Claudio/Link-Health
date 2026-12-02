package br.edu.pucgoias.linkhealth;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.*;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.*;
import org.springframework.test.web.servlet.MockMvc;
import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(properties = {
    "link-health.security.api-key=invitation-flow-test-key-12345678901234567890",
    "link-health.photos.encryption-key=AQEBAQEBAQEBAQEBAQEBAQEBAQEBAQEBAQEBAQEBAQE=",
    "link-health.security.rate-limit-per-minute=10000"
})
@AutoConfigureMockMvc
abstract class InvitationFlowContract {
    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;
    record Account(String id, String name, String email, String document, String token) {}
    String unique() { return UUID.randomUUID().toString().replaceAll("[^a-f]", ""); }
    Account account(String role) throws Exception {
        return account(role, "Pessoa " + unique(), unique() + "@example.org", UUID.randomUUID().toString().substring(0, 25));
    }
    Account account(String role, String name, String email, String document) throws Exception {
        JsonNode created = call("POST", "/api/v1/auth/register", null, Map.of("fullName", name,
                "email", email, "document", document, "password", "ConviteTeste123!", "role", role), 201);
        String token = call("POST", "/api/v1/auth/mobile-session", null,
                Map.of("email", email, "password", "ConviteTeste123!", "role", role), 200).path("accessToken").asText();
        return new Account(created.path("id").asText(), name, email, document, token);
    }
    JsonNode call(String method, String path, String token, Object body, int expected) throws Exception {
        var request = request(HttpMethod.valueOf(method), path);
        if (token != null) request.header("Authorization", "Bearer " + token);
        if (body != null) request.contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsBytes(body));
        String response = mvc.perform(request).andExpect(status().is(expected)).andReturn().getResponse().getContentAsString();
        return response.isEmpty() ? json.nullNode() : json.readTree(response);
    }
    JsonNode search(Account nutritionist, String term) throws Exception {
        String response = mvc.perform(get("/api/v1/patients/search").param("query", term)
                .header("Authorization", "Bearer " + nutritionist.token()))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        return json.readTree(response);
    }
    JsonNode links(Account a) throws Exception { return call("GET", "/api/v1/me/follow-ups", a.token(), null, 200); }
    String invite(Account n, Account p) throws Exception {
        return call("POST", "/api/v1/follow-ups", n.token(),
                Map.of("nutritionistId", n.id(), "patientId", p.id()), 201).path("id").asText();
    }
    @Test void emailContainingDigitsDoesNotMatchSomeoneElsesCpfAndMaskedCpfWorks() throws Exception {
        Account n = account("NUTRICIONISTA");
        String cpf = "3" + String.format("%010d", Math.floorMod(System.nanoTime(), 10_000_000_000L));
        Account target = account("PACIENTE", "Paciente alvo", "paciente7@" + unique() + ".test", cpf);
        account("PACIENTE", "Outro paciente", unique() + "@example.org", "7" + cpf.substring(1));
        JsonNode result = search(n, "  " + target.email().toUpperCase(Locale.ROOT) + "  ");
        assertEquals(1, result.size(), "Os digitos do email nao podem virar busca por CPF.");
        assertEquals(target.id(), result.get(0).path("id").asText());
        String masked = cpf.substring(0,3) + "." + cpf.substring(3,6) + "." + cpf.substring(6,9) + "-" + cpf.substring(9);
        for (String query : List.of(cpf, masked)) {
            result = search(n, query); assertEquals(1, result.size());
            assertEquals(target.id(), result.get(0).path("id").asText());
        }
        assertEquals(0, search(n, n.email()).size());
        assertEquals(0, search(n, " ").size());
    }
    @Test void invitationNamesOwnershipAndActiveListUseTheCorrectAccounts() throws Exception {
        Account n = account("NUTRICIONISTA"), p = account("PACIENTE"), other = account("PACIENTE"), n2 = account("NUTRICIONISTA");
        call("GET", "/api/v1/patients/search?query=Pessoa", p.token(), null, 403);
        call("POST", "/api/v1/follow-ups", n2.token(), Map.of("nutritionistId", n.id(), "patientId", p.id()), 403);
        call("POST", "/api/v1/follow-ups", p.token(), Map.of("nutritionistId", n.id(), "patientId", p.id()), 403);
        String id = invite(n, p), responsePath = "/api/v1/follow-ups/" + id + "/response";
        JsonNode received = links(p).get(0);
        assertEquals(n.name(), received.path("nutritionistName").asText());
        assertEquals(p.name(), received.path("patientName").asText());
        assertEquals(n.id(), received.path("nutritionistId").asText());
        assertEquals(p.id(), received.path("patientId").asText());
        assertEquals("PENDENTE", received.path("status").asText());
        assertEquals(0, links(other).size()); assertEquals(0, links(n2).size());
        String patientsPath = "/api/v1/nutritionists/me/recommended-product-patients";
        assertEquals(0, call("GET", patientsPath, n.token(), null, 200).size());
        call("POST", responsePath, null, Map.of("patientId", p.id(), "accept", true), 401);
        call("POST", responsePath, other.token(), Map.of("patientId", p.id(), "accept", true), 403);
        call("POST", responsePath, other.token(), Map.of("patientId", other.id(), "accept", true), 400);
        call("POST", responsePath, n.token(), Map.of("patientId", p.id(), "accept", true), 403);
        assertEquals("PENDENTE", links(p).get(0).path("status").asText());
        call("POST", responsePath, p.token(), Map.of("patientId", p.id(), "accept", true), 200);
        assertEquals("ATIVO", links(n).get(0).path("status").asText());
        JsonNode patients = call("GET", patientsPath, n.token(), null, 200);
        assertEquals(1, patients.size()); assertEquals(p.id(), patients.get(0).path("id").asText());
        assertEquals(0, call("GET", patientsPath, n2.token(), null, 200).size());
    }
    @Test void pendingAndActivePairsCannotBeDuplicatedAndOldInvitationsCannotBeReaccepted() throws Exception {
        Account n = account("NUTRICIONISTA"), p = account("PACIENTE");
        String id = invite(n, p);
        Map<String,String> invitation = Map.of("nutritionistId", n.id(), "patientId", p.id());
        call("POST", "/api/v1/follow-ups", n.token(), invitation, 400);
        call("POST", "/api/v1/follow-ups/" + id + "/response", p.token(), Map.of("patientId", p.id(), "accept", false), 200);
        String second = invite(n, p);
        call("POST", "/api/v1/follow-ups/" + id + "/response", p.token(), Map.of("patientId", p.id(), "accept", true), 400);
        call("POST", "/api/v1/follow-ups/" + second + "/response", p.token(), Map.of("patientId", p.id(), "accept", true), 200);
        call("POST", "/api/v1/follow-ups/" + second + "/response", p.token(), Map.of("patientId", p.id(), "accept", true), 400);
        call("POST", "/api/v1/follow-ups", n.token(), invitation, 400);
        assertEquals(2, links(p).size());
        assertEquals(1, call("GET", "/api/v1/nutritionists/me/recommended-product-patients", n.token(), null, 200).size());
    }
    @Test void invalidRequestsPreserveTheExistingInvitation() throws Exception {
        Account n = account("NUTRICIONISTA"), p = account("PACIENTE");
        call("POST", "/api/v1/follow-ups", n.token(), Map.of("nutritionistId", n.id(), "patientId", p.id(), "waterGoalMl", -1), 400);
        call("POST", "/api/v1/follow-ups", n.token(), Map.of("nutritionistId", n.id(), "patientId", n.id()), 400);
        assertEquals(0, links(n).size());
        String id = invite(n, p);
        call("POST", "/api/v1/follow-ups/" + id + "/response", p.token(), Map.of("patientId", p.id()), 400);
        assertEquals(1, links(n).size()); assertEquals("PENDENTE", links(p).get(0).path("status").asText());
    }
    @Test void activePatientCannotReceiveAnotherInvitationAndEitherSideCanFreeThePatient() throws Exception {
        Account n = account("NUTRICIONISTA"), other = account("NUTRICIONISTA"), p = account("PACIENTE");
        String id = invite(n, p);
        call("POST", "/api/v1/follow-ups/" + id + "/response", p.token(), Map.of("patientId", p.id(), "accept", true), 200);
        assertFalse(search(other, p.email()).get(0).path("availableForInvitation").asBoolean());
        call("POST", "/api/v1/follow-ups", other.token(), Map.of("nutritionistId", other.id(), "patientId", p.id()), 400);
        assertEquals(0, links(other).size());
        call("POST", "/api/v1/follow-ups/" + id + "/deactivate", p.token(), Map.of("patientId", p.id()), 200);
        assertEquals("INATIVO", links(n).get(0).path("status").asText());
        call("GET", "/api/v1/patients/" + p.id() + "/records-summary", n.token(), null, 403);
        call("GET", "/api/v1/patients/" + p.id() + "/records-summary", p.token(), null, 200);
        assertTrue(search(other, p.email()).get(0).path("availableForInvitation").asBoolean());
        String next = invite(other, p);
        call("POST", "/api/v1/follow-ups/" + next + "/response", p.token(), Map.of("patientId", p.id(), "accept", true), 200);
        call("POST", "/api/v1/follow-ups/" + next + "/deactivate", other.token(), Map.of("nutritionistId", other.id()), 200);
        assertTrue(search(n, p.email()).get(0).path("availableForInvitation").asBoolean());
        assertEquals(2, links(p).size());
    }
    @Test void acceptingOneInvitationClosesOtherPendingInvitationsWithoutDeletingHistory() throws Exception {
        Account n = account("NUTRICIONISTA"), n2 = account("NUTRICIONISTA"), p = account("PACIENTE");
        String first = invite(n, p), other = invite(n2, p);
        call("POST", "/api/v1/follow-ups/" + first + "/response", p.token(), Map.of("patientId", p.id(), "accept", true), 200);
        assertEquals("INATIVO", links(n2).get(0).path("status").asText());
        call("POST", "/api/v1/follow-ups/" + other + "/response", p.token(), Map.of("patientId", p.id(), "accept", true), 400);
        call("POST", "/api/v1/follow-ups/" + first + "/deactivate", p.token(), Map.of("patientId", p.id()), 200);
        call("POST", "/api/v1/follow-ups/" + other + "/response", p.token(), Map.of("patientId", p.id(), "accept", true), 400);
        assertNotEquals(other, invite(n2, p));
        assertEquals(3, links(p).size());
    }
    @Test void strangersCannotEndAnotherPatientsFollowUpAndAmbiguousOwnerIsRejected() throws Exception {
        Account n = account("NUTRICIONISTA"), n2 = account("NUTRICIONISTA"), p = account("PACIENTE"), other = account("PACIENTE");
        String id = invite(n, p), path = "/api/v1/follow-ups/" + id + "/deactivate";
        call("POST", path, p.token(), Map.of("patientId", p.id()), 400); // Pendente ainda nao e vinculo ativo.
        call("POST", "/api/v1/follow-ups/" + id + "/response", p.token(), Map.of("patientId", p.id(), "accept", true), 200);
        call("POST", path, other.token(), Map.of("patientId", p.id()), 403);
        call("POST", path, other.token(), Map.of("patientId", other.id()), 400);
        call("POST", path, n2.token(), Map.of("nutritionistId", n.id()), 403);
        call("POST", path, n2.token(), Map.of("nutritionistId", n2.id()), 400);
        call("POST", path, n.token(), Map.of("patientId", p.id()), 403);
        call("POST", path, p.token(), Map.of("patientId", p.id(), "nutritionistId", n.id()), 400);
        call("POST", path, p.token(), Map.of(), 400);
        assertEquals("ATIVO", links(p).get(0).path("status").asText());
    }
    @Test void endingAFollowUpTwiceDoesNotAffectANewNutritionist() throws Exception {
        Account n = account("NUTRICIONISTA"), n2 = account("NUTRICIONISTA"), p = account("PACIENTE");
        String old = invite(n, p);
        call("POST", "/api/v1/follow-ups/" + old + "/response", p.token(), Map.of("patientId", p.id(), "accept", true), 200);
        call("POST", "/api/v1/follow-ups/" + old + "/deactivate", n.token(), Map.of("nutritionistId", n.id()), 200);
        String next = invite(n2, p);
        call("POST", "/api/v1/follow-ups/" + next + "/response", p.token(), Map.of("patientId", p.id(), "accept", true), 200);
        call("POST", "/api/v1/follow-ups/" + old + "/deactivate", p.token(), Map.of("patientId", p.id()), 400);
        assertEquals("ATIVO", links(n2).get(0).path("status").asText());
    }
}
