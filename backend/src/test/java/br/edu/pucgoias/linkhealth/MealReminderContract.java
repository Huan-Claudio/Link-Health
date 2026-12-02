package br.edu.pucgoias.linkhealth;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.request;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import com.fasterxml.jackson.databind.*;
import java.util.*;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.*;
import org.springframework.test.web.servlet.MockMvc;

@SpringBootTest(properties={
    "link-health.security.api-key=meal-reminder-test-api-key-12345678901234567890",
    "link-health.photos.encryption-key=AQEBAQEBAQEBAQEBAQEBAQEBAQEBAQEBAQEBAQEBAQE=",
    "link-health.security.rate-limit-per-minute=10000"
})
@AutoConfigureMockMvc
abstract class MealReminderContract {
    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;
    record Account(String id,String token) {}
    Account p,p2,n;
    String link;
    @BeforeEach void setup() throws Exception {
        p=account("PACIENTE");p2=account("PACIENTE");n=account("NUTRICIONISTA");
        link=call("POST","/api/v1/follow-ups",n,Map.of("nutritionistId",n.id(),"patientId",p.id()),201).path("id").asText();
        call("POST","/api/v1/follow-ups/"+link+"/response",p,Map.of("patientId",p.id(),"accept",true),200);
    }
    @Test void preferencePersistsIndependentlyForBothRoles() throws Exception {
        for(Account a:List.of(p,n)) {
            assertTrue(preference(a));
            call("PATCH","/api/v1/me/notification-preferences",a,Map.of("enabled",false),200);
            assertFalse(preference(a));assertFalse(preference(a));
            call("PATCH","/api/v1/me/notification-preferences",a,Map.of("enabled",true),200);
            assertTrue(preference(a));
        }
        call("GET","/api/v1/me/meal-reminders",n,null,403);
    }
    @Test void authenticationAndAccountIdentityAreEnforcedByServer() throws Exception {
        call("GET","/api/v1/me/notification-preferences",null,null,401);
        call("PATCH","/api/v1/me/notification-preferences",null,Map.of("enabled",false),401);
        call("GET","/api/v1/me/meal-reminders",null,null,401);
        call("PATCH","/api/v1/me/notification-preferences",p2,Map.of("enabled",false,"userId",p.id()),200);
        assertFalse(preference(p2));assertTrue(preference(p));assertTrue(preference(n));
        var admin=request(HttpMethod.GET,"/api/v1/me/meal-reminders").header("X-API-Key","meal-reminder-test-api-key-12345678901234567890");
        mvc.perform(admin).andExpect(status().isForbidden());
    }
    @Test void snapshotContainsOnlyPublishedMealsOfAuthenticatedPatient() throws Exception {
        JsonNode draft=draft(),published=save(draft,null,"Almoço","13:00:00");
        String snapshot=call("GET","/api/v1/me/meal-reminders",p,null,200).toString();
        JsonNode copy=copy(published);
        call("PUT",path(copy)+"/meals/"+copy.path("meals").get(0).path("id").asText(),n,Map.of("name","Rascunho","time","14:00:00"),200);
        JsonNode value=call("GET","/api/v1/me/meal-reminders",p,null,200);
        assertEquals(snapshot,value.toString());
        assertEquals(p.id(),value.path("patientId").asText());
        assertEquals("America/Sao_Paulo",value.path("zoneId").asText());
        assertEquals("Almoço",value.path("meals").get(0).path("name").asText());
        assertEquals("13:00:00",value.path("meals").get(0).path("time").asText());
        assertEquals(p2.id(),call("GET","/api/v1/me/meal-reminders?patientId="+p.id(),p2,null,200).path("patientId").asText());
        assertEquals(0,call("GET","/api/v1/me/meal-reminders",p2,null,200).path("meals").size());
    }
    @Test void changesInTimeInclusionAndDeletionProduceUpdatedSnapshotWithoutOtherPatients() throws Exception {
        JsonNode published=save(draft(),null,"Almoço","13:00:00");
        JsonNode before=call("GET","/api/v1/me/meal-reminders",p,null,200);
        JsonNode copy=copy(published);
        published=save(copy,copy.path("meals").get(0),"Almoço","14:30:00");
        JsonNode edited=call("GET","/api/v1/me/meal-reminders",p,null,200);
        assertNotEquals(before.path("revision"),edited.path("revision"));
        assertEquals(before.path("meals").get(0).path("logicalId"),edited.path("meals").get(0).path("logicalId"));
        assertEquals("14:30:00",edited.path("meals").get(0).path("time").asText());
        published=save(copy(published),null,"Almoço","14:30:00");
        JsonNode two=call("GET","/api/v1/me/meal-reminders",p,null,200);
        assertEquals(2,two.path("meals").size());
        assertNotEquals(two.path("meals").get(0).path("logicalId"),two.path("meals").get(1).path("logicalId"));
        while(published.path("meals").size()>0) {
            copy=copy(published);
            published=call("DELETE",path(copy)+"/meals/"+copy.path("meals").get(0).path("id").asText()+"?publish=true",n,null,200);
        }
        assertEquals(0,call("GET","/api/v1/me/meal-reminders",p,null,200).path("meals").size());
        assertEquals(0,call("GET","/api/v1/me/meal-reminders",p2,null,200).path("meals").size());
    }
    @Test void disabledPreferenceTravelsWithSnapshotAndCanBeReenabled() throws Exception {
        save(draft(),null,"Lanche","16:00:00");
        call("PATCH","/api/v1/me/notification-preferences",p,Map.of("enabled",false),200);
        assertFalse(call("GET","/api/v1/me/meal-reminders",p,null,200).path("enabled").asBoolean());
        call("PATCH","/api/v1/me/notification-preferences",p,Map.of("enabled",true),200);
        assertTrue(call("GET","/api/v1/me/meal-reminders",p,null,200).path("enabled").asBoolean());
        call("PATCH","/api/v1/me/notification-preferences",p,Map.of(),400);
        assertTrue(preference(p));
    }
    @Test void endingTheLinkRemovesItsMealsFromTheSnapshot() throws Exception {
        save(draft(),null,"Almoço","13:00:00");
        call("POST","/api/v1/follow-ups/"+link+"/deactivate",p,Map.of("patientId",p.id()),200);
        assertEquals(0,call("GET","/api/v1/me/meal-reminders",p,null,200).path("meals").size());
        assertTrue(preference(p));
    }
    private boolean preference(Account a) throws Exception { return call("GET","/api/v1/me/notification-preferences",a,null,200).path("enabled").asBoolean(); }
    private JsonNode draft() throws Exception { return call("POST","/api/v1/follow-ups/"+link+"/meal-plans",n,null,201); }
    private JsonNode copy(JsonNode plan) throws Exception { return call("POST",path(plan)+"/copy",n,null,201); }
    private String path(JsonNode plan) { return "/api/v1/meal-plans/"+plan.path("id").asText(); }
    private JsonNode save(JsonNode plan,JsonNode meal,String name,String time) throws Exception {
        Map<String,Object> body=new HashMap<>(Map.of("name",name,"time",time,"items",List.of(Map.of("description","Alimento"))));
        if(meal!=null)body.put("mealId",meal.path("id").asText());
        return call("POST",path(plan)+"/save-meal",n,body,200);
    }
    private Account account(String role) throws Exception {
        String id=UUID.randomUUID().toString(),email=id+"@example.org";
        JsonNode account=call("POST","/api/v1/auth/register",null,Map.of("fullName","Lembretes teste","email",email,"password","SenhaTeste123","role",role,"document",id.substring(0,28)),201);
        JsonNode session=call("POST","/api/v1/auth/mobile-session",null,Map.of("email",email,"password","SenhaTeste123","role",role),200);
        return new Account(account.path("id").asText(),session.path("accessToken").asText());
    }
    private JsonNode call(String method,String path,Account a,Object body,int expected) throws Exception {
        var r=request(HttpMethod.valueOf(method),path).contentType(MediaType.APPLICATION_JSON);
        if(a!=null)r.header("Authorization","Bearer "+a.token());
        if(body!=null)r.content(json.writeValueAsBytes(body));
        String value=mvc.perform(r).andExpect(status().is(expected)).andReturn().getResponse().getContentAsString();
        return value.isEmpty()?json.nullNode():json.readTree(value);
    }
}
