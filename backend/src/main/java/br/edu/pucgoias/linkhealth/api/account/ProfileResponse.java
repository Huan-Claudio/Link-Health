package br.edu.pucgoias.linkhealth.api.account;

import br.edu.pucgoias.linkhealth.domain.*;
import java.time.LocalDate;
import java.util.UUID;

public record ProfileResponse(UUID id, String fullName, LocalDate birthDate, String email,
        String phone, String document, AccountRole role, String avatarCode, UUID imageVersion) {
    public static ProfileResponse from(UserAccount a, ProfileImage image) {
        return new ProfileResponse(a.id(), a.fullName(), a.birthDate(), a.email(), a.phone(), a.document(),
                a.role(), image.avatarCode(), image.version());
    }
}
