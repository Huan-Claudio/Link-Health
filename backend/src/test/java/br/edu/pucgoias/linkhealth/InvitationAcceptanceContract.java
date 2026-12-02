package br.edu.pucgoias.linkhealth;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.request;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import com.fasterxml.jackson.databind.*;
import java.util.*;
import org.junit.jupiter.api.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.*;
import org.springframework.test.web.servlet.MockMvc;

@SpringBootTest(properties={"link-health.security.api-key=acceptance-test-key-1234567890123456789012345",
        "link-health.photos.encryption-key=AQEBAQEBAQEBAQEBAQEBAQEBAQEBAQEBAQEBAQEBAQE=",
        "link-health.security.rate-limit-per-minute=10000"})
@AutoConfigureMockMvc
abstract class InvitationAcceptanceContract {
    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;
    record Account(String id,String token) {}
    Account p,p2,n,n2;
    @BeforeEach void accounts() throws Exception { p=account("PACIENTE");p2=account("PACIENTE");n=account("NUTRICIONISTA");n2=account("NUTRICIONISTA"); }
    @Test void onlyAcceptanceCreatesNoticeForTheInvitingNutritionist() throws Exception {
        String id=invite(n,p);assertEquals(0,inbox(n).size());
        respond(id,p,false,200);assertEquals(0,inbox(n).size());
        id=invite(n,p);respond(id,p,true,200);
        JsonNode notices=inbox(n);assertEquals(1,notices.size());
        assertEquals(id,notices.get(0).path("followUpId").asText());assertEquals(p.id(),notices.get(0).path("patientId").asText());
        assertEquals("Pessoa de teste",notices.get(0).path("patientName").asText());
        assertFalse(notices.get(0).path("acceptedAt").asText().isEmpty());assertEquals(0,inbox(n2).size());
    }
    @Test void authenticationRoleAndRecipientProtectTheWholeAcknowledgementBatch() throws Exception {
        respond(invite(n,p),p,true,200);respond(invite(n2,p2),p2,true,200);
        String own=inbox(n).get(0).path("id").asText(),other=inbox(n2).get(0).path("id").asText();
        call("GET","/api/v1/me/invitation-acceptances",null,null,401);
        call("GET","/api/v1/me/invitation-acceptances",p,null,403);
        ack(p,List.of(own),403);ack(n,List.of(own,other),403);assertEquals(1,inbox(n).size());assertEquals(1,inbox(n2).size());
        mvc.perform(request(HttpMethod.GET,"/api/v1/me/invitation-acceptances")
                .header("X-API-Key","acceptance-test-key-1234567890123456789012345")).andExpect(status().isForbidden());
    }
    @Test void repeatedAcceptanceAndAcknowledgementDoNotDuplicateTheNotice() throws Exception {
        String id=invite(n,p);respond(id,p,true,200);respond(id,p,true,400);
        String notice=inbox(n).get(0).path("id").asText();assertEquals(1,inbox(n).size());
        ack(n,List.of(notice),200);ack(n,List.of(notice),200);assertEquals(0,inbox(n).size());
    }
    @Test void disablingSuppressesPendingAndNewNoticesUntilReenabled() throws Exception {
        respond(invite(n,p),p,true,200);assertEquals(1,inbox(n).size());preference(n,false);
        assertEquals(0,inbox(n).size());respond(invite(n,p2),p2,true,200);assertEquals(0,inbox(n).size());
        preference(n,true);assertEquals(0,inbox(n).size());
        Account p3=account("PACIENTE");respond(invite(n,p3),p3,true,200);assertEquals(1,inbox(n).size());
        assertEquals(p3.id(),inbox(n).get(0).path("patientId").asText());
    }
    @Test void invalidResponseAndInvalidAcknowledgementsLeaveStateIntact() throws Exception {
        String id=invite(n,p);respond(id,p2,true,400);assertEquals(0,inbox(n).size());
        respond(id,p,true,200);ack(n,List.of(),400);
        call("POST","/api/v1/me/invitation-acceptances/acknowledgements",n,Map.of("ids",List.of("invalid")),400);
        assertEquals(1,inbox(n).size());
    }
    Account account(String role) throws Exception {
        String doc=UUID.randomUUID().toString(),email=doc+"@example.org";
        JsonNode user=call("POST","/api/v1/auth/register",null,Map.of("fullName","Pessoa de teste","email",email,
                "password","SenhaTeste123","role",role,"document",doc.substring(0,28)),201);
        JsonNode session=call("POST","/api/v1/auth/mobile-session",null,Map.of("email",email,"password","SenhaTeste123","role",role),200);
        return new Account(user.path("id").asText(),session.path("accessToken").asText());
    }
    String invite(Account nutritionist,Account patient) throws Exception {
        return call("POST","/api/v1/follow-ups",nutritionist,Map.of("nutritionistId",nutritionist.id(),"patientId",patient.id()),201).path("id").asText();
    }
    void respond(String id,Account patient,boolean accept,int expected) throws Exception {
        call("POST","/api/v1/follow-ups/"+id+"/response",patient,Map.of("patientId",patient.id(),"accept",accept),expected);
    }
    JsonNode inbox(Account a) throws Exception { return call("GET","/api/v1/me/invitation-acceptances",a,null,200).path("notices"); }
    void preference(Account a,boolean enabled) throws Exception { call("PATCH","/api/v1/me/notification-preferences",a,Map.of("enabled",enabled),200); }
    void ack(Account a,List<String> ids,int expected) throws Exception { call("POST","/api/v1/me/invitation-acceptances/acknowledgements",a,Map.of("ids",ids),expected); }
    JsonNode call(String method,String path,Account actor,Object body,int expected) throws Exception {
        var req=request(HttpMethod.valueOf(method),path).contentType(MediaType.APPLICATION_JSON);
        if(actor!=null)req.header("Authorization","Bearer "+actor.token());if(body!=null)req.content(json.writeValueAsBytes(body));
        String result=mvc.perform(req).andExpect(status().is(expected)).andReturn().getResponse().getContentAsString();
        return result.isEmpty()?json.nullNode():json.readTree(result);
    }
}
