package br.edu.pucgoias.linkhealth.api.account;

import br.edu.pucgoias.linkhealth.config.MobileSessionService;
import br.edu.pucgoias.linkhealth.service.ClinicalAccessService;
import br.edu.pucgoias.linkhealth.service.UserAccountService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import java.time.LocalDate;
import br.edu.pucgoias.linkhealth.domain.AccountRole;
import br.edu.pucgoias.linkhealth.api.error.InvalidRequestException;
import br.edu.pucgoias.linkhealth.service.ProfileImageService;
import org.springframework.http.CacheControl;
import org.springframework.http.MediaType;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
public class ProfileController {
    private final ClinicalAccessService access;
    private final UserAccountService accounts;
    private final MobileSessionService sessions;
    private final ProfileImageService images;
    public ProfileController(ClinicalAccessService access, UserAccountService accounts, MobileSessionService sessions,
            ProfileImageService images) {
        this.access = access; this.accounts = accounts; this.sessions = sessions; this.images = images;
    }
    @GetMapping("/api/v1/me")
    public ProfileResponse get() {
        var id = access.current().accountId();
        return ProfileResponse.from(accounts.find(id), images.metadata(id));
    }

    @PatchMapping("/api/v1/me")
    @Transactional
    public ProfileResponse save(@Valid @RequestBody Request request) {
        var id = access.current().accountId();
        var previous = accounts.find(id);
        if ((request.document() != null && !request.document().equals(previous.document()))
                || (request.role() != null && request.role() != previous.role()))
            throw new InvalidRequestException("CPF, CRN e tipo de conta não podem ser alterados após o cadastro.");
        var updated = accounts.update(id, request.fullName(), request.birthDate(), request.email(),
                request.phone(), request.currentPassword(), request.newPassword());
        if (!previous.email().equals(updated.email()) || !previous.passwordHash().equals(updated.passwordHash())) sessions.revokeAccount(id);
        return ProfileResponse.from(updated, images.metadata(id));
    }
    @PostMapping(value = "/api/v1/me/profile-image", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ProfileResponse upload(@RequestPart("file") MultipartFile file) {
        images.upload(access.current().accountId(), file);
        return get();
    }
    @PatchMapping("/api/v1/me/avatar")
    public ProfileResponse avatar(@Valid @RequestBody AvatarRequest request) {
        images.avatar(access.current().accountId(), request.code());
        return get();
    }
    @GetMapping(value = "/api/v1/me/profile-image/content", produces = MediaType.IMAGE_JPEG_VALUE)
    public ResponseEntity<byte[]> photo() {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore())
                .body(images.content(access.current().accountId()));
    }
    public record AvatarRequest(@NotBlank String code) {}
    @PostMapping("/api/v1/auth/logout")
    public ResponseEntity<Void> logout(@RequestHeader("Authorization") String authorization) {
        access.current();
        sessions.revoke(authorization.substring(7));
        return ResponseEntity.noContent().build();
    }
    public record Request(@NotBlank @Size(max = 150) String fullName, @Past LocalDate birthDate,
            @NotBlank @Email @Size(max = 150) String email, @Size(max = 20) String phone,
            @Size(max = 72) String currentPassword, @Size(min = 8, max = 72) String newPassword,
            String document, AccountRole role) {}
}
