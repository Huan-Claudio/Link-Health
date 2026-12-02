package br.edu.pucgoias.linkhealth;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.doAnswer;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import br.edu.pucgoias.linkhealth.api.error.InvalidRequestException;
import br.edu.pucgoias.linkhealth.domain.EvolutionAssessmentRepository;
import com.fasterxml.jackson.databind.*;
import java.awt.Color;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.time.Instant;
import java.util.*;
import java.util.concurrent.*;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.web.servlet.*;
import org.springframework.test.web.servlet.request.MockMultipartHttpServletRequestBuilder;

@SpringBootTest(properties={
    "link-health.security.api-key=evolution-four-views-test-key-123456789012345",
    "link-health.photos.encryption-key=AQEBAQEBAQEBAQEBAQEBAQEBAQEBAQEBAQEBAQEBAQE=",
    "link-health.security.rate-limit-per-minute=10000"
})
@AutoConfigureMockMvc
abstract class EvolutionFourViewsContract {
    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;
    @Autowired(required=false) JdbcTemplate jdbc;
    @MockitoSpyBean EvolutionAssessmentRepository assessments;
    @MockitoSpyBean br.edu.pucgoias.linkhealth.domain.PatientRecordLock patientLock;
    record Account(String id,String token) {}
    Account p,p2,n,unlinked;
    String base,base2,link;
    Map<String,byte[]> images;
    static final String AT="2024-01-02T02:59:00Z";
    static final List<String> POSITIONS=List.of("FRONT","BACK","RIGHT_SIDE","LEFT_SIDE");
    @BeforeEach void setup() throws Exception {
        p=account("PACIENTE");p2=account("PACIENTE");n=account("NUTRICIONISTA");unlinked=account("NUTRICIONISTA");
        link=call("POST","/api/v1/follow-ups",n,Map.of("nutritionistId",n.id(),"patientId",p.id()),201).path("id").asText();
        call("POST","/api/v1/follow-ups/"+link+"/response",p,Map.of("patientId",p.id(),"accept",true),200);
        base="/api/v1/patients/"+p.id();base2="/api/v1/patients/"+p2.id();
        images=new LinkedHashMap<>();
        images.put("front",image(Color.RED));images.put("back",image(Color.BLUE));
        images.put("rightSide",image(Color.GREEN));images.put("leftSide",image(Color.YELLOW));
    }
    @Test void savesFourExplicitPositionsWithSharedPatientDateAndProtectedOriginalBytes() throws Exception {
        JsonNode saved=upload(p,UUID.randomUUID().toString(),AT,images,201);
        assertEquals(POSITIONS,toPositions(saved));
        assertEquals("2024-01-01",saved.path("date").asText());
        assertEquals(AT,saved.path("recordedAt").asText());
        assertEquals(p.id(),saved.path("patientId").asText());
        assertEquals(4,new HashSet<>(ids(saved)).size());
        for(JsonNode photo:saved.path("photos")) {
            String path=base+"/evolution-photos/"+photo.path("photoId").asText()+"/content";
            for(Account reader:List.of(p,n)) {
                var result=mvc.perform(get(path).header("Authorization","Bearer "+reader.token()))
                        .andExpect(status().isOk()).andReturn().getResponse();
                assertArrayEquals(images.get(part(photo.path("position").asText())),result.getContentAsByteArray());
                assertTrue(result.getHeader("Cache-Control").contains("no-store"));
            }
        }
        JsonNode photos=call("GET",base+"/evolution-photos",p,null,200);
        assertEquals(4,photos.size());
        for(JsonNode photo:photos) {
            assertEquals(p.id(),photo.path("patientId").asText());
            assertEquals(AT,photo.path("capturedAt").asText());
            assertEquals("STORED",photo.path("uploadStatus").asText());
        }
        assertEquals(AT,call("GET",base+"/weight-records",p,null,200).get(0).path("measuredAt").asText());
        if(jdbc!=null) for(String id:ids(saved)) {
            byte[] stored=jdbc.queryForObject("select encrypted_content from evolution_photo_files where photo_id=?",byte[].class,UUID.fromString(id));
            assertFalse(Arrays.equals(images.get("front"),stored));
            assertTrue(stored.length>29);
        }
    }
    @Test void recoveryOrdersByInstantAndClinicalDateWithoutCombiningDifferentPatientsOrCards() throws Exception {
        JsonNode old=upload(p,UUID.randomUUID().toString(),AT,images,201);
        String later="2024-01-02T03:01:00Z";
        JsonNode newer=upload(p,UUID.randomUUID().toString(),later,images,201);
        JsonNode other=upload(p2,UUID.randomUUID().toString(),later,images,201);
        JsonNode list=call("GET",base+"/evolution-assessments",p,null,200);
        assertEquals(2,list.size());
        assertEquals(newer.path("id"),list.get(0).path("id"));
        assertEquals("2024-01-02",list.get(0).path("date").asText());
        assertEquals("2024-01-01",list.get(1).path("date").asText());
        assertEquals(new HashSet<>(ids(old)),new HashSet<>(ids(list.get(1))));
        assertTrue(Collections.disjoint(ids(old),ids(newer)));
        JsonNode ownOther=call("GET",base2+"/evolution-assessments",p2,null,200);
        assertEquals(1,ownOther.size());assertEquals(other.path("id"),ownOther.get(0).path("id"));
        assertTrue(Collections.disjoint(ids(other),ids(newer)));
        assertEquals(list,call("GET",base+"/evolution-assessments",n,null,200));
    }
    @Test void photoAccessAndWritesRequireOwnerAndActiveLinkOnServer() throws Exception {
        JsonNode saved=upload(p,UUID.randomUUID().toString(),AT,images,201);
        String photo=ids(saved).get(3),image=base+"/evolution-photos/"+photo+"/content";
        call("GET",base+"/evolution-assessments",null,null,401);
        call("GET",image,null,null,401);
        call("GET",image,p2,null,403);call("GET",image,unlinked,null,403);
        call("GET",base2+"/evolution-photos/"+photo+"/content",p2,null,404);
        call("GET",base+"/evolution-assessments",p2,null,403);
        var foreign=builder(base+"/evolution-assessments",UUID.randomUUID().toString(),AT,images,n);
        mvc.perform(foreign).andExpect(status().isForbidden());
        mvc.perform(builder(base+"/evolution-assessments",UUID.randomUUID().toString(),AT,images,p2))
                .andExpect(status().isForbidden());
        call("DELETE",base+"/evolution-assessments/"+saved.path("id").asText(),p2,null,403);
        call("DELETE",base+"/evolution-assessments/"+saved.path("id").asText(),n,null,403);
        call("POST","/api/v1/follow-ups/"+link+"/deactivate",p,Map.of("patientId",p.id()),200);
        call("GET",image,n,null,403);
        mvc.perform(get(image).header("Authorization","Bearer "+p.token())).andExpect(status().isOk());
    }
    @Test void missingMixedCorruptAndOversizedFilesNeverLeavePartialRows() throws Exception {
        for(String missing:images.keySet()) {
            var incomplete=new LinkedHashMap<>(images);incomplete.remove(missing);
            upload(p,UUID.randomUUID().toString(),AT,incomplete,400);assertEmpty();
        }
        for(String position:images.keySet()) {
            var invalid=new LinkedHashMap<>(images);invalid.put(position,new byte[]{1,2,3,4});
            upload(p,UUID.randomUUID().toString(),AT,invalid,400);assertEmpty();
        }
        var mixed=new LinkedHashMap<>(images);mixed.put("side",images.get("rightSide"));
        upload(p,UUID.randomUUID().toString(),AT,mixed,400);assertEmpty();
        var oversized=new LinkedHashMap<>(images);oversized.put("leftSide",new byte[5*1024*1024+1]);
        upload(p,UUID.randomUUID().toString(),AT,oversized,400);assertEmpty();
        var truncated=new LinkedHashMap<>(images);
        truncated.put("leftSide",Arrays.copyOf(images.get("leftSide"),8));
        upload(p,UUID.randomUUID().toString(),AT,truncated,400);assertEmpty();
    }
    @Test void retryIsIdempotentAndCannotChangeTheWeightDateOrPositionBindings() throws Exception {
        String id=UUID.randomUUID().toString();
        JsonNode saved=upload(p,id,AT,images,201);
        assertEquals(saved,upload(p,id,AT,images,201));
        var swapped=new LinkedHashMap<>(images);
        swapped.put("rightSide",images.get("leftSide"));swapped.put("leftSide",images.get("rightSide"));
        upload(p,id,AT,swapped,400);
        upload(p,id,"2024-01-02T03:01:00Z",images,400);
        var changed=builder(base+"/evolution-assessments",id,AT,images,p,"75.5");
        mvc.perform(changed).andExpect(status().isBadRequest());
        assertEquals(1,call("GET",base+"/evolution-assessments",p,null,200).size());
        assertEquals(4,call("GET",base+"/evolution-photos",p,null,200).size());
        assertEquals(1,call("GET",base+"/weight-records",p,null,200).size());
    }
    @Test void legacyAssessmentKeepsUnknownSideAndFourPhotoDeletionIsComplete() throws Exception {
        Map<String,byte[]> legacy=Map.of("front",images.get("front"),"side",images.get("rightSide"),"back",images.get("back"));
        String oldId=UUID.randomUUID().toString();
        JsonNode old=upload(p,oldId,AT,legacy,201);
        assertEquals(List.of("FRONT","SIDE","BACK"),toPositions(old));
        assertEquals(old,upload(p,oldId,AT,legacy,201));
        JsonNode saved=upload(p,UUID.randomUUID().toString(),"2024-01-02T03:01:00Z",images,201);
        for(String photo:ids(saved)) {
            call("DELETE",base+"/evolution-photos/"+photo,p,null,400);
            mvc.perform(multipart(base+"/evolution-photos/"+photo+"/content")
                    .file(new MockMultipartFile("file","replacement.png","image/png",images.get("front")))
                    .header("Authorization","Bearer "+p.token())).andExpect(status().isBadRequest());
        }
        call("PATCH",base+"/weight-records/"+saved.path("weightRecordId").asText(),p,Map.of("weightKg",80),400);
        call("DELETE",base+"/evolution-assessments/"+saved.path("id").asText(),p,null,204);
        assertEquals(old,call("GET",base+"/evolution-assessments",p,null,200).get(0));
        assertEquals(3,call("GET",base+"/evolution-photos",p,null,200).size());
        assertEquals(1,call("GET",base+"/weight-records",p,null,200).size());
        for(String photo:ids(saved)) call("GET",base+"/evolution-photos/"+photo+"/content",p,null,404);
        if(jdbc!=null) for(String photo:ids(saved))
            assertEquals(0,jdbc.queryForObject("select count(*) from evolution_photo_files where photo_id=?",Integer.class,UUID.fromString(photo)));
    }
    @Test void failureAfterStoringFourPhotosRollsBackMetadataWeightAndEncryptedContent() throws Exception {
        Integer before=jdbc==null?null:jdbc.queryForObject("select count(*) from evolution_photo_files",Integer.class);
        doThrow(new InvalidRequestException("Falha simulada ao concluir a avaliação")).when(assessments).save(any());
        upload(p,UUID.randomUUID().toString(),AT,images,400);
        assertEmpty();
        if(jdbc!=null) assertEquals(before,jdbc.queryForObject("select count(*) from evolution_photo_files",Integer.class));
    }
    @Test void simultaneousRetryDoesNotDuplicateTheFourPhotosOrWeight() throws Exception {
        String id=UUID.randomUUID().toString();
        var pool=Executors.newFixedThreadPool(2);var start=new CountDownLatch(1);
        Callable<JsonNode> send=()->{start.await();return upload(p,id,AT,images,201);};
        try {
            var first=pool.submit(send);var second=pool.submit(send);start.countDown();
            assertEquals(first.get(25,TimeUnit.SECONDS),second.get(25,TimeUnit.SECONDS));
            assertEquals(1,call("GET",base+"/evolution-assessments",p,null,200).size());
            assertEquals(4,call("GET",base+"/evolution-photos",p,null,200).size());
        } finally { pool.shutdownNow(); }
    }
    @Test void assessmentAndStandaloneUploadDoNotDeadlockWhileWaitingForSamePatient() throws Exception {
        String pending=call("POST",base+"/evolution-photos",p,
                Map.of("originalFileName","separada.png","contentType","image/png"),201).path("id").asText();
        var ownerHasLock=new CountDownLatch(1);var standaloneReachedLock=new CountDownLatch(1);
        var firstCall=new java.util.concurrent.atomic.AtomicBoolean();
        br.edu.pucgoias.linkhealth.domain.PatientRecordLock lockSpy =
                org.springframework.test.util.AopTestUtils.getUltimateTargetObject(patientLock);
        doAnswer(invocation -> {
            String thread=Thread.currentThread().getName();
            if(thread.equals("assessment-stage5") && firstCall.compareAndSet(false,true)) {
                invocation.callRealMethod();ownerHasLock.countDown();
                assertTrue(standaloneReachedLock.await(10,TimeUnit.SECONDS));return null;
            }
            if(thread.equals("standalone-stage5")) {
                standaloneReachedLock.countDown();
                if(jdbc!=null) jdbc.execute("set local lock_timeout = '5s'");
            }
            return invocation.callRealMethod();
        }).when(lockSpy).lock(UUID.fromString(p.id()));
        var pool=Executors.newFixedThreadPool(2);
        try {
            var assessment=pool.submit(()->{
                Thread.currentThread().setName("assessment-stage5");
                return upload(p,UUID.randomUUID().toString(),AT,images,201);
            });
            assertTrue(ownerHasLock.await(10,TimeUnit.SECONDS));
            var standalone=pool.submit(()->{
                Thread.currentThread().setName("standalone-stage5");
                mvc.perform(multipart(base+"/evolution-photos/"+pending+"/content")
                        .file(new MockMultipartFile("file","separada.png","image/png",images.get("front")))
                        .header("Authorization","Bearer "+p.token())).andExpect(status().isOk());
                return true;
            });
            assertEquals(4,assessment.get(20,TimeUnit.SECONDS).path("photos").size());
            assertTrue(standalone.get(20,TimeUnit.SECONDS));
            assertEquals(5,call("GET",base+"/evolution-photos",p,null,200).size());
        } finally { pool.shutdownNow(); }
    }
    private void assertEmpty() throws Exception {
        for(String resource:List.of("evolution-assessments","evolution-photos","weight-records"))
            assertEquals(0,call("GET",base+"/"+resource,p,null,200).size());
    }
    private JsonNode upload(Account user,String id,String at,Map<String,byte[]> files,int expected) throws Exception {
        String value=mvc.perform(builder("/api/v1/patients/"+user.id()+"/evolution-assessments",id,at,files,user))
                .andExpect(status().is(expected)).andReturn().getResponse().getContentAsString();
        return json.readTree(value);
    }
    private MockMultipartHttpServletRequestBuilder builder(String path,String id,String at,Map<String,byte[]> files,Account user) throws Exception {
        return builder(path,id,at,files,user,"72.5");
    }
    private MockMultipartHttpServletRequestBuilder builder(String path,String id,String at,Map<String,byte[]> files,Account user,String weight) throws Exception {
        var request=multipart(path).file(new MockMultipartFile("details","","application/json",
                json.writeValueAsBytes(Map.of("requestId",id,"recordedAt",at,"weightKg",weight))));
        // As partes podem chegar em qualquer ordem; a associação usa seus nomes.
        var entries=new ArrayList<>(files.entrySet());Collections.reverse(entries);
        for(var entry:entries) request.file(new MockMultipartFile(entry.getKey(),"photo.png","image/png",entry.getValue()));
        request.header("Authorization","Bearer "+user.token());
        return request;
    }
    private Account account(String role) throws Exception {
        String unique=UUID.randomUUID().toString();
        call("POST","/api/v1/auth/register",null,Map.of("fullName","Evolução teste","email",unique+"@example.org",
                "password","SenhaTeste123","document",unique.substring(0,28),"role",role),201);
        JsonNode auth=call("POST","/api/v1/auth/mobile-session",null,Map.of("email",unique+"@example.org","password","SenhaTeste123","role",role),200);
        JsonNode me=call("GET","/api/v1/me",new Account("",auth.path("accessToken").asText()),null,200);
        return new Account(me.path("id").asText(),auth.path("accessToken").asText());
    }
    private JsonNode call(String method,String path,Account user,Object body,int expected) throws Exception {
        var r=request(HttpMethod.valueOf(method),path).contentType(MediaType.APPLICATION_JSON);
        if(user!=null) r.header("Authorization","Bearer "+user.token());
        if(body!=null) r.content(json.writeValueAsBytes(body));
        var result=mvc.perform(r).andExpect(status().is(expected)).andReturn().getResponse();
        String value=result.getContentAsString();return value.isEmpty()?json.nullNode():json.readTree(value);
    }
    private byte[] image(Color color) throws Exception {
        BufferedImage bitmap=new BufferedImage(40,60,BufferedImage.TYPE_INT_RGB);
        var g=bitmap.createGraphics();g.setColor(color);g.fillRect(0,0,40,60);g.dispose();
        ByteArrayOutputStream bytes=new ByteArrayOutputStream();ImageIO.write(bitmap,"png",bytes);return bytes.toByteArray();
    }
    private List<String> ids(JsonNode response) {
        List<String> ids=new ArrayList<>();for(JsonNode p:response.path("photos"))ids.add(p.path("photoId").asText());return ids;
    }
    private List<String> toPositions(JsonNode response) {
        List<String> names=new ArrayList<>();for(JsonNode p:response.path("photos"))names.add(p.path("position").asText());return names;
    }
    private String part(String position) {
        return switch(position) {case "FRONT"->"front";case "BACK"->"back";case "RIGHT_SIDE"->"rightSide";case "LEFT_SIDE"->"leftSide";default->throw new IllegalArgumentException();};
    }
}
