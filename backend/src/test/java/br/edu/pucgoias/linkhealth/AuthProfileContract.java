package br.edu.pucgoias.linkhealth;

import br.edu.pucgoias.linkhealth.config.MobileSessionService;
import br.edu.pucgoias.linkhealth.domain.*;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.util.*;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MockMvc;
import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(properties = {
    "link-health.security.api-key=auth-profile-test-key-12345678901234567890",
    "link-health.photos.encryption-key=AQEBAQEBAQEBAQEBAQEBAQEBAQEBAQEBAQEBAQEBAQE=",
    "link-health.security.rate-limit-per-minute=10000"
})
@AutoConfigureMockMvc
abstract class AuthProfileContract {
    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;
    @Autowired MobileSessionService sessions;
    @Autowired MobileSessionRepository sessionRepository;
    @Autowired UserAccountRepository accounts;
    @Autowired ProfileImageRepository images;
    record Account(UUID id, String email, String role, String document, String token) {}
    Account create(String role) throws Exception {
        String email = UUID.randomUUID() + "@example.org", document = UUID.randomUUID().toString().substring(0, 25);
        JsonNode account = call("POST", "/api/v1/auth/register", null, Map.of("fullName", "Cadastro real",
                "email", email, "password", "NovaConta123!", "role", role, "document", document,
                "birthDate", "2000-02-29", "phone", "62999990000"), 201);
        String token = call("POST", "/api/v1/auth/mobile-session", null,
                Map.of("email", email, "password", "NovaConta123!", "role", role), 200).path("accessToken").asText();
        return new Account(UUID.fromString(account.path("id").asText()), email, role, document.toUpperCase(Locale.ROOT), token);
    }
    JsonNode call(String method, String path, String token, Object body, int expected) throws Exception {
        var request = request(org.springframework.http.HttpMethod.valueOf(method), path);
        if (token != null) request.header("Authorization", "Bearer " + token);
        if (body != null) request.contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsBytes(body));
        String response = mvc.perform(request).andExpect(status().is(expected)).andReturn().getResponse().getContentAsString();
        return response.isEmpty() ? json.nullNode() : json.readTree(response);
    }
    @Test void registrationPersistsBothRolesAndRequiresMatchingSelectedRole() throws Exception {
        for (String role : List.of("PACIENTE", "NUTRICIONISTA")) {
            Account a = create(role);
            UserAccount stored = accounts.findById(a.id()).orElseThrow();
            assertEquals("2000-02-29", stored.birthDate().toString());
            assertEquals("62999990000", stored.phone());
            assertNotEquals("NovaConta123!", stored.passwordHash());
            assertTrue(stored.passwordHash().startsWith("$2"));
            call("POST", "/api/v1/auth/mobile-session", null, Map.of("email", a.email(), "password", "NovaConta123!",
                    "role", role.equals("PACIENTE") ? "NUTRICIONISTA" : "PACIENTE"), 400);
            call("POST", "/api/v1/auth/mobile-session", null, Map.of("email", a.email(), "password", "Incorreta123!", "role", role), 400);
            call("POST", "/api/v1/auth/mobile-session", null, Map.of("email", a.email(), "password", "NovaConta123!"), 400);
            assertEquals(role, call("GET", "/api/v1/me", a.token(), null, 200).path("role").asText());
        }
    }
    @Test void duplicatesInvalidDatesAndShortPasswordsAreRejected() throws Exception {
        Account a = create("PACIENTE");
        for (Map<String, Object> change : List.of(Map.<String,Object>of("email", a.email().toUpperCase(Locale.ROOT)),
                Map.<String,Object>of("document", a.document()), Map.<String,Object>of("birthDate", "2999-01-01"),
                Map.<String,Object>of("birthDate", "2001-02-29"), Map.<String,Object>of("password", "123"))) {
            Map<String,Object> body = new HashMap<>(Map.of("fullName", "Outro cadastro", "role", "PACIENTE",
                    "email", UUID.randomUUID() + "@example.org", "document", UUID.randomUUID().toString().substring(0,25), "password", "NovaConta123!"));
            body.putAll(change); call("POST", "/api/v1/auth/register", null, body, 400);
        }
    }
    @Test void profileRetainsExistingPhoneRepresentationsWithoutAddingDigits() throws Exception {
        for(String role:List.of("PACIENTE","NUTRICIONISTA")) {
            Account a=create(role);
            for(String phone:List.of("6233334444","(62) 99999-9999","+55 62 99999-9999","33334444")) {
                call("PATCH","/api/v1/me",a.token(),Map.of("fullName","Nome atualizado","email",a.email(),"phone",phone),200);
                assertEquals(phone,call("GET","/api/v1/me",a.token(),null,200).path("phone").asText());
            }
        }
    }
    @Test void cpfCrnAndRoleCannotBeChangedByEitherProfile() throws Exception {
        for (String role : List.of("PACIENTE", "NUTRICIONISTA")) {
            Account a = create(role);
            Map<String,Object> allowed = Map.of("fullName", "Nome atualizado", "email", a.email(), "birthDate", "1990-01-01", "phone", "11988887777");
            for (Map<String,Object> forbidden : List.of(Map.<String,Object>of("document", "novo-documento"),
                    Map.<String,Object>of("role", role.equals("PACIENTE") ? "NUTRICIONISTA" : "PACIENTE"))) {
                Map<String,Object> body = new HashMap<>(allowed); body.putAll(forbidden);
                call("PATCH", "/api/v1/me", a.token(), body, 400);
            }
            call("PATCH", "/api/v1/me", a.token(), allowed, 200);
            JsonNode saved = call("GET", "/api/v1/me", a.token(), null, 200);
            assertEquals(a.document(), saved.path("document").asText());
            assertEquals(role, saved.path("role").asText());
            assertEquals("Nome atualizado", saved.path("fullName").asText());
        }
    }
    @Test void tokenSurvivesServiceRecreationAndIsRevokedByLogout() throws Exception {
        Account a = create("NUTRICIONISTA");
        MobileSessionService restarted = new MobileSessionService(sessionRepository, accounts);
        assertEquals(a.id(), restarted.authenticate(a.token()).orElseThrow().accountId());
        call("POST", "/api/v1/auth/logout", a.token(), null, 204);
        assertTrue(restarted.authenticate(a.token()).isEmpty());
        call("GET", "/api/v1/me", a.token(), null, 401);
    }
    @Test void onlyTheTokenHashIsStoredAndExpiredSessionIsRejected() throws Exception {
        Account a = create("PACIENTE");
        String hash = Base64.getUrlEncoder().withoutPadding().encodeToString(
                java.security.MessageDigest.getInstance("SHA-256").digest(a.token().getBytes(java.nio.charset.StandardCharsets.UTF_8)));
        assertTrue(sessionRepository.find(a.token()).isEmpty());
        MobileSessionRepository.Stored original = sessionRepository.find(hash).orElseThrow();
        sessionRepository.delete(hash);
        sessionRepository.save(new MobileSessionRepository.Stored(hash, a.id(), java.time.Instant.now().minusSeconds(1)));
        call("GET", "/api/v1/me", a.token(), null, 401);
        assertTrue(sessionRepository.find(hash).isEmpty());
        assertTrue(original.expiresAt().isAfter(java.time.Instant.now().plus(java.time.Duration.ofDays(29))));
    }
    @Test void profilePhotoAndAvatarPersistWithoutExposingAnotherAccountsImage() throws Exception {
        for (String role : List.of("PACIENTE", "NUTRICIONISTA")) {
            Account a = create(role), other = create("PACIENTE");
            ByteArrayOutputStream file = new ByteArrayOutputStream();
            ImageIO.write(new BufferedImage(20, 30, BufferedImage.TYPE_INT_RGB), "png", file);
            mvc.perform(multipart("/api/v1/me/profile-image").file(new MockMultipartFile("file", "photo.png", "image/png", file.toByteArray()))
                    .header("Authorization", "Bearer " + a.token())).andExpect(status().isOk());
            ProfileImage stored = images.find(a.id()).orElseThrow();
            assertNull(stored.avatarCode()); assertNotNull(stored.encryptedContent());
            assertFalse(Arrays.equals(file.toByteArray(), stored.encryptedContent()));
            byte[] returned = mvc.perform(get("/api/v1/me/profile-image/content").header("Authorization", "Bearer " + a.token()))
                    .andExpect(status().isOk()).andReturn().getResponse().getContentAsByteArray();
            assertNotNull(ImageIO.read(new java.io.ByteArrayInputStream(returned)));
            call("GET", "/api/v1/me/profile-image/content", other.token(), null, 404);
            call("GET", "/api/v1/me/profile-image/content", null, null, 401);
            UUID version = stored.version();
            mvc.perform(multipart("/api/v1/me/profile-image").file(new MockMultipartFile("file", "bad.jpg", "image/jpeg", "invalid".getBytes()))
                    .header("Authorization", "Bearer " + a.token())).andExpect(status().isBadRequest());
            assertEquals(version, images.find(a.id()).orElseThrow().version());
            call("PATCH", "/api/v1/me/avatar", a.token(), Map.of("code", "GREEN"), 200);
            assertEquals("GREEN", call("GET", "/api/v1/me", a.token(), null, 200).path("avatarCode").asText());
            assertNull(images.find(a.id()).orElseThrow().encryptedContent());
            call("PATCH", "/api/v1/me/avatar", a.token(), Map.of("code", "../arquivo"), 400);
        }
    }
}
