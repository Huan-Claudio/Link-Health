package br.edu.pucgoias.linkhealth;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.request;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.time.*;
import java.util.*;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
import org.springframework.http.*;
import org.springframework.test.web.servlet.MockMvc;

@SpringBootTest(properties={
    "link-health.security.api-key=meal-history-test-key-12345678901234567890",
    "link-health.photos.encryption-key=AQEBAQEBAQEBAQEBAQEBAQEBAQEBAQEBAQEBAQEBAQE=",
    "link-health.security.rate-limit-per-minute=10000"
})
@AutoConfigureMockMvc
@Import(MealHistoryContract.TimeConfiguration.class)
abstract class MealHistoryContract {
    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;
    @Autowired TestClock clock;
    @Autowired br.edu.pucgoias.linkhealth.domain.MealPlanRepository planRepository;
    @Autowired br.edu.pucgoias.linkhealth.domain.MealRecordRepository recordRepository;
    static final ZoneId ZONE=ZoneId.of("America/Sao_Paulo");
    Account n,p,p2,outsider;
    String link,link2,base,base2;
    record Account(String id,String token) {}
    @TestConfiguration static class TimeConfiguration {
        @Bean @Primary TestClock testClock() { return new TestClock(); }
    }
    static class TestClock extends Clock {
        private volatile Instant now=Instant.now();
        void set(Instant value) { now=value; }
        public Instant instant() { return now; }
        public ZoneId getZone() { return ZoneOffset.UTC; }
        public Clock withZone(ZoneId zone) { return Clock.fixed(now,zone); }
    }
    @BeforeEach void prepare() throws Exception {
        clock.set(LocalDate.now(ZONE).minusDays(7).atTime(23,50).atZone(ZONE).toInstant());
        n=account("NUTRICIONISTA");p=account("PACIENTE");p2=account("PACIENTE");outsider=account("NUTRICIONISTA");
        link=link(n,p);link2=link(n,p2);base="/api/v1/patients/"+p.id();base2="/api/v1/patients/"+p2.id();
    }
    @Test void requiresTimeAndAcceptsExplicitMidnightWithoutChangingOtherPatients() throws Exception {
        JsonNode draft=draft(link);
        String savePath=path(draft)+"/save-meal";
        Map<String,Object> body=new HashMap<>(Map.of("name","Ceia","items",List.of(Map.of("description","Leite"))));
        call("POST",savePath,n,body,400);
        body.put("time",null);call("POST",savePath,n,body,400);
        assertTrue(planned(p).isEmpty());
        save(draft,null,"Ceia","00:00:00","Leite");
        assertEquals("00:00:00",planned(p).get(0).path("time").asText());
        assertTrue(planned(p2).isEmpty());
    }
    @Test void publishesOneOrTwoMealsAndEveryRemovalIncludingLastMeal() throws Exception {
        JsonNode plan=save(draft(link),null,"Café","08:00:00","Pão");
        assertEquals(1,planned(p).size());assertTrue(plan.path("published").asBoolean());
        JsonNode copy=copy(plan);
        plan=save(copy,null,"Almoço","12:00:00","Arroz");
        assertEquals(2,planned(p).size());
        copy=copy(plan);
        plan=call("DELETE",path(copy)+"/meals/"+copy.path("meals").get(0).path("id").asText()+"?publish=true",n,null,200);
        assertEquals(1,planned(p).size());assertEquals("Almoço",planned(p).get(0).path("name").asText());
        copy=copy(plan);
        plan=call("DELETE",path(copy)+"/meals/"+copy.path("meals").get(0).path("id").asText()+"?publish=true",n,null,200);
        assertTrue(plan.path("active").asBoolean());assertTrue(planned(p).isEmpty());
        assertTrue(planned(p2).isEmpty());
    }
    @Test void stableIdentityPreservesCompletionAndSeparatesEqualNamesAcrossVersions() throws Exception {
        JsonNode plan=save(draft(link),null,"Lanche","08:00:00","Maçã");
        plan=save(copy(plan),null,"Lanche","16:00:00","Banana");
        JsonNode first=planned(p).get(0),second=planned(p).get(1);
        String record=complete(p,first,true).path("id").asText();
        JsonNode copy=copy(plan),m=copy.path("meals").get(0);
        plan=save(copy,m,"Novo café","09:15:00","Aveia");
        assertEquals(first.path("logicalId"),planned(p).get(0).path("logicalId"));
        assertNotEquals(first.path("id"),planned(p).get(0).path("id"));
        assertEquals(record,complete(p,planned(p).get(0),true).path("id").asText());
        JsonNode day=history(p).get(0);
        assertEquals(2,day.path("meals").size());
        assertTrue(day.path("meals").get(0).path("completed").asBoolean());
        assertFalse(day.path("meals").get(1).path("completed").asBoolean());
        assertNotEquals(first.path("logicalId"),second.path("logicalId"));
        assertEquals("Novo café",day.path("meals").get(0).path("name").asText());
        assertEquals("09:15:00",day.path("meals").get(0).path("time").asText());
        assertEquals("Aveia",day.path("meals").get(0).path("foods").get(0).asText());
        assertEquals(1,call("GET",base+"/meal-records",p,null,200).size());
        call("POST",path(plan)+"/meals",n,Map.of("name","Não pode editar publicado","time","10:00:00"),400);
    }
    @Test void rejectsForeignPatientsMealsItemsAndWritesFromPatientOrUnlinkedNutritionist() throws Exception {
        JsonNode plan=save(draft(link),null,"Café","08:00:00","Pão");
        JsonNode other=save(draft(link2),null,"Jantar de outro paciente","19:00:00","Sopa");
        String before=planned(p2).toString();
        call("POST",path(plan)+"/copy",p,null,403);
        call("POST",path(plan)+"/copy",outsider,null,403);
        call("POST",base+"/meal-completions",n,Map.of("plannedMealId",planned(p).get(0).path("id").asText(),"completed",true),403);
        call("POST",base+"/meal-completions",p2,Map.of("plannedMealId",planned(p).get(0).path("id").asText(),"completed",true),403);
        call("POST",base+"/meal-completions",p,Map.of("plannedMealId",planned(p2).get(0).path("id").asText(),"completed",true),400);
        call("GET",base+"/records-history",outsider,null,403);
        call("GET",base+"/records-history",p2,null,403);
        JsonNode copy=copy(plan),m=copy.path("meals").get(0),foreign=other.path("meals").get(0);
        Map<String,Object> value=new HashMap<>(body(m,"Outra descrição","09:00:00","Fruta"));
        value.put("mealId",foreign.path("id").asText());
        call("POST",path(copy)+"/save-meal",n,value,404);
        value.put("mealId",m.path("id").asText());
        value.put("items",List.of(Map.of("id",foreign.path("items").get(0).path("id").asText(),"description","Tentativa")));
        call("POST",path(copy)+"/save-meal",n,value,404);
        call("DELETE",path(copy)+"/meals/"+foreign.path("id").asText()+"?publish=true",n,null,404);
        assertEquals(before,planned(p2).toString());
        assertEquals("Café",planned(p).get(0).path("name").asText());
        call("POST","/api/v1/follow-ups/"+link+"/deactivate",p,Map.of("patientId",p.id()),200);
        call("POST",path(copy)+"/save-meal",n,body(m,"Após fim","09:00:00","Fruta"),403);
    }
    @Test void completionIsIdempotentAndUnmarkKeepsObservationsAndDailyNote() throws Exception {
        save(draft(link),null,"Almoço","12:00:00","Arroz");
        JsonNode meal=planned(p).get(0),record=complete(p,meal,true);
        String id=record.path("id").asText();
        call("PATCH",base+"/meal-records/"+id,p,Map.of("notes","Comi menos arroz"),200);
        assertEquals(id,complete(p,meal,true).path("id").asText());
        record=complete(p,meal,false);
        assertEquals(id,record.path("id").asText());assertFalse(record.path("completed").asBoolean());
        assertEquals("Comi menos arroz",record.path("notes").asText());
        assertEquals(1,call("GET",base+"/meal-records",p,null,200).size());
        note(p,"Comi uma fruta a mais");
        note(p,"Anotação corrigida");
        JsonNode day=history(p).get(0);
        assertEquals(0,day.path("completedMeals").asInt());
        assertTrue(day.path("notes").asText().contains("Anotação corrigida"));
        assertTrue(day.path("notes").asText().contains("Comi menos arroz"));
        assertEquals(1,call("GET",base+"/daily-notes",p,null,200).size());
        note(p,"");
        assertFalse(history(p).get(0).path("notes").asText().contains("Anotação corrigida"));
        assertEquals(1,complete(p,meal,true).path("completed").asBoolean()?1:0);
        call("POST",base+"/daily-notes",p2,Map.of("notes","Indevido"),403);
        call("POST",base+"/daily-notes",n,Map.of("notes","Indevido"),403);
    }
    @Test void historicalDaysKeepOldPlanFoodsTimesAndUnmadeMealsAfterFutureEditsAndEndingLink() throws Exception {
        LocalDate firstDay=LocalDate.now(clock.withZone(ZONE));
        JsonNode plan=save(draft(link),null,"Café original","08:00:00","Pão original");
        plan=save(copy(plan),null,"Almoço original","12:00:00","Arroz original");
        complete(p,planned(p).get(0),true);note(p,"Comi mais salada");
        String snapshot=history(p).get(0).toString();
        clock.set(firstDay.plusDays(1).atTime(10,0).atZone(ZONE).toInstant());
        JsonNode copy=copy(plan);
        plan=save(copy,copy.path("meals").get(0),"Café novo","09:30:00","Aveia nova");
        assertEquals(snapshot,day(history(p),firstDay).toString());
        clock.set(firstDay.plusDays(3).atTime(10,0).atZone(ZONE).toInstant());
        JsonNode idle=day(history(p),firstDay.plusDays(2));
        assertEquals(2,idle.path("meals").size());
        assertEquals(0,idle.path("completedMeals").asInt());
        assertFalse(idle.path("meals").get(0).path("completed").asBoolean());
        copy=copy(plan);
        plan=call("DELETE",path(copy)+"/meals/"+copy.path("meals").get(0).path("id").asText()+"?publish=true",n,null,200);
        assertEquals(snapshot,day(history(p),firstDay).toString());
        assertEquals(history(p),call("GET",base+"/records-history",n,null,200));
        call("POST","/api/v1/follow-ups/"+link+"/deactivate",n,Map.of("nutritionistId",n.id()),200);
        clock.set(firstDay.plusDays(4).atTime(10,0).atZone(ZONE).toInstant());
        assertEquals(snapshot,day(history(p),firstDay).toString());
        assertFalse(containsDay(history(p),firstDay.plusDays(4)));
        assertTrue(history(p2).isEmpty());
    }
    @Test void midnightUsesSaoPauloAndFutureDatesAndUnscheduledPastMealsAreRejected() throws Exception {
        LocalDate day=LocalDate.now(clock.withZone(ZONE));
        clock.set(day.plusDays(1).atTime(2,59).toInstant(ZoneOffset.UTC));
        JsonNode plan=save(draft(link),null,"Ceia","23:00:00","Iogurte");
        JsonNode meal=planned(p).get(0);
        complete(p,meal,true);note(p,"Antes da meia-noite");
        clock.set(day.plusDays(1).atTime(3,1).toInstant(ZoneOffset.UTC));
        complete(p,meal,false);note(p,"Depois da meia-noite");
        JsonNode history=history(p);
        assertEquals(2,history.size());
        assertEquals("Antes da meia-noite",day(history,day).path("notes").asText());
        assertEquals("Depois da meia-noite",day(history,day.plusDays(1)).path("notes").asText());
        assertEquals(1,day(history,day).path("completedMeals").asInt());
        assertEquals(0,day(history,day.plusDays(1)).path("completedMeals").asInt());
        call("POST",base+"/meal-completions",p,Map.of("plannedMealId",meal.path("id").asText(),"completed",true,"date",day.plusDays(2).toString()),400);
        call("POST",base+"/daily-notes",p,Map.of("notes","Futuro","date",day.plusDays(2).toString()),400);
        call("POST",base+"/meal-completions",p,Map.of("plannedMealId",meal.path("id").asText(),"completed",true,"date",day.minusDays(1).toString()),400);
        call("POST",base+"/meal-records",p,Map.of("mealPlanItemId",meal.path("id").asText(),"mealName","Registro retroativo",
                "consumedAt",day.minusDays(1).atTime(12,0).atZone(ZONE).toInstant().toString()),400);
        JsonNode existing=call("GET",base+"/meal-records",p,null,200).get(0);
        call("PATCH",base+"/meal-records/"+existing.path("id").asText(),p,
                Map.of("consumedAt",day.minusDays(1).atTime(12,0).atZone(ZONE).toInstant().toString()),400);
        assertEquals(2,call("GET",base+"/meal-records",p,null,200).size());
    }
    @Test void invalidAtomicSaveDoesNotChangeDraftOrPublishedPlan() throws Exception {
        JsonNode published=save(draft(link),null,"Original","08:00:00","Pão");
        JsonNode copy=copy(published),m=copy.path("meals").get(0);
        call("POST",path(copy)+"/meals",n,Map.of("name","Rascunho incompleto","time","12:00:00"),200);
        JsonNode before=call("GET",path(copy),n,null,200);
        call("POST",path(copy)+"/save-meal",n,body(m,"Não deve mudar","09:00:00","Novo alimento"),400);
        assertEquals(before,call("GET",path(copy),n,null,200));
        assertEquals("Original",planned(p).get(0).path("name").asText());
        call("POST",path(copy)+"/save-meal",n,Map.of("name","Sem alimento","time","09:00:00","items",List.of()),400);
        assertEquals(before,call("GET",path(copy),n,null,200));
    }
    @Test void simultaneousRepeatedCompletionsKeepASingleRecord() throws Exception {
        save(draft(link),null,"Café","08:00:00","Pão");
        JsonNode meal=planned(p).get(0);
        var pool=java.util.concurrent.Executors.newFixedThreadPool(2);
        var start=new java.util.concurrent.CountDownLatch(1);
        java.util.concurrent.Callable<JsonNode> write=()->{ start.await();return complete(p,meal,true); };
        try {
            var first=pool.submit(write);var second=pool.submit(write);start.countDown();
            assertEquals(first.get(20,java.util.concurrent.TimeUnit.SECONDS).path("id"),
                    second.get(20,java.util.concurrent.TimeUnit.SECONDS).path("id"));
            assertEquals(1,call("GET",base+"/meal-records",p,null,200).size());
        } finally { pool.shutdownNow(); }
    }
    @Test void legacyRecordsAndNotesStayVisibleWithoutInventingAnOldSchedule() throws Exception {
        JsonNode legacy=draft(link);
        String planPath=path(legacy);
        legacy=call("POST",planPath+"/meals",n,Map.of("name","Nome antigo do plano","time","08:00:00"),200);
        String mealId=legacy.path("meals").get(0).path("id").asText();
        call("POST",planPath+"/meals/"+mealId+"/items",n,Map.of("description","Alimento antigo"),200);
        var draft=planRepository.findById(UUID.fromString(legacy.path("id").asText())).orElseThrow();
        planRepository.save(new br.edu.pucgoias.linkhealth.domain.MealPlan(draft.id(),draft.followUpId(),false,true,draft.meals()));
        LocalDate date=LocalDate.now(clock.withZone(ZONE)).minusDays(1);
        Instant at=date.atTime(12,0).atZone(ZONE).toInstant();
        UUID recordId=UUID.randomUUID(),noteId=UUID.randomUUID();
        recordRepository.save(new br.edu.pucgoias.linkhealth.domain.MealRecord(recordId,UUID.fromString(p.id()),
                UUID.fromString(mealId),"Nome realmente registrado",at,"Comi menos",at,at));
        recordRepository.save(new br.edu.pucgoias.linkhealth.domain.MealRecord(noteId,UUID.fromString(p.id()),
                null,"Anotação do dia",at,"Anotação antiga",at,at));
        JsonNode day=day(history(p),date);
        assertFalse(day.path("planKnown").asBoolean());
        assertEquals(1,day.path("meals").size());
        assertEquals("Nome realmente registrado",day.path("meals").get(0).path("name").asText());
        assertEquals("Alimento antigo",day.path("meals").get(0).path("foods").get(0).asText());
        assertEquals(1,day.path("completedMeals").asInt());
        assertTrue(day.path("notes").asText().contains("Anotação antiga"));
        call("POST",base+"/daily-notes",p,Map.of("date",date.toString(),"notes","Anotação migrada"),200);
        assertTrue(day(history(p),date).path("notes").asText().contains("Anotação migrada"));
        assertFalse(day(history(p),date).path("notes").asText().contains("Anotação antiga"));
        assertEquals(2,call("GET",base+"/meal-records",p,null,200).size());
    }
    Account account(String role) throws Exception {
        String unique=UUID.randomUUID().toString();
        JsonNode a=call("POST","/api/v1/auth/register",null,Map.of("fullName","Teste plano "+unique,"email",unique+"@example.org","password","SenhaTeste123","document",unique.substring(0,28),"role",role),201);
        JsonNode s=call("POST","/api/v1/auth/mobile-session",null,Map.of("email",unique+"@example.org","password","SenhaTeste123","role",role),200);
        return new Account(a.path("id").asText(),s.path("accessToken").asText());
    }
    String link(Account nutritionist,Account patient) throws Exception {
        String id=call("POST","/api/v1/follow-ups",nutritionist,Map.of("nutritionistId",nutritionist.id(),"patientId",patient.id()),201).path("id").asText();
        call("POST","/api/v1/follow-ups/"+id+"/response",patient,Map.of("patientId",patient.id(),"accept",true),200);
        return id;
    }
    JsonNode draft(String followup) throws Exception { return call("POST","/api/v1/follow-ups/"+followup+"/meal-plans",n,null,201); }
    JsonNode copy(JsonNode plan) throws Exception { return call("POST",path(plan)+"/copy",n,null,201); }
    JsonNode save(JsonNode plan,JsonNode meal,String name,String time,String food) throws Exception {
        return call("POST",path(plan)+"/save-meal",n,body(meal,name,time,food),200);
    }
    Map<String,Object> body(JsonNode meal,String name,String time,String food) {
        Map<String,Object> result=new HashMap<>(Map.of("name",name,"time",time,"items",List.of(Map.of("description",food))));
        if(meal!=null) result.put("mealId",meal.path("id").asText());
        return result;
    }
    String path(JsonNode plan) { return "/api/v1/meal-plans/"+plan.path("id").asText(); }
    JsonNode planned(Account patient) throws Exception { return call("GET","/api/v1/patients/"+patient.id()+"/planned-meals",patient,null,200); }
    JsonNode history(Account patient) throws Exception { return call("GET","/api/v1/patients/"+patient.id()+"/records-history",patient,null,200); }
    JsonNode complete(Account patient,JsonNode meal,boolean value) throws Exception {
        return call("POST","/api/v1/patients/"+patient.id()+"/meal-completions",patient,Map.of("plannedMealId",meal.path("id").asText(),"completed",value),200);
    }
    void note(Account patient,String value) throws Exception { call("POST","/api/v1/patients/"+patient.id()+"/daily-notes",patient,Map.of("notes",value),200); }
    JsonNode day(JsonNode history,LocalDate date) {
        for(JsonNode d:history) if(d.path("date").asText().equals(date.toString())) return d;
        throw new AssertionError("Dia ausente: "+date+" em "+history);
    }
    boolean containsDay(JsonNode history,LocalDate date) { for(JsonNode d:history) if(d.path("date").asText().equals(date.toString())) return true; return false; }
    JsonNode call(String method,String path,Account account,Object body,int expected) throws Exception {
        var req=request(HttpMethod.valueOf(method),path).contentType(MediaType.APPLICATION_JSON);
        if(account!=null) req.header("Authorization","Bearer "+account.token());
        if(body!=null) req.content(json.writeValueAsBytes(body));
        String value=mvc.perform(req).andExpect(status().is(expected)).andReturn().getResponse().getContentAsString();
        return value.isEmpty()?json.nullNode():json.readTree(value);
    }
}
