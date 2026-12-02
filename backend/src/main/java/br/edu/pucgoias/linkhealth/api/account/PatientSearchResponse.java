package br.edu.pucgoias.linkhealth.api.account;

import br.edu.pucgoias.linkhealth.domain.*;
import java.time.LocalDate;
import java.util.UUID;

public record PatientSearchResponse(UUID id, String fullName, LocalDate birthDate, String email,
        String phone, String document, AccountRole role, boolean availableForInvitation) {
    public static PatientSearchResponse from(UserAccount a, boolean available) {
        return new PatientSearchResponse(a.id(), a.fullName(), a.birthDate(), a.email(), a.phone(),
                a.document(), a.role(), available);
    }
}
