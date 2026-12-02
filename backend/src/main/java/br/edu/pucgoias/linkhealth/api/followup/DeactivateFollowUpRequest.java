package br.edu.pucgoias.linkhealth.api.followup;

import jakarta.validation.constraints.AssertTrue;
import java.util.UUID;

public record DeactivateFollowUpRequest(UUID nutritionistId, UUID patientId) {
    @AssertTrue(message = "Informe somente o paciente ou o nutricionista que está encerrando o vínculo.")
    public boolean isSingleParticipant() { return (nutritionistId != null) != (patientId != null); }
}
