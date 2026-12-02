package br.edu.pucgoias.linkhealth.domain;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

public record EvolutionAssessment(
        UUID id,
        UUID patientId,
        UUID weightRecordId,
        UUID frontPhotoId,
        UUID sidePhotoId,
        UUID backPhotoId,
        Instant recordedAt,
        String requestDigest,
        UUID rightSidePhotoId,
        UUID leftSidePhotoId) {
    /** Registros legados conservam sua lateral sem uma orientacao inferida. */
    public EvolutionAssessment(UUID id, UUID patientId, UUID weightRecordId, UUID frontPhotoId,
            UUID sidePhotoId, UUID backPhotoId, Instant recordedAt, String requestDigest) {
        this(id, patientId, weightRecordId, frontPhotoId, sidePhotoId, backPhotoId, recordedAt, requestDigest, null, null);
    }

    public List<UUID> photoIds() {
        return sidePhotoId != null ? List.of(frontPhotoId, sidePhotoId, backPhotoId)
                : List.of(frontPhotoId, backPhotoId, rightSidePhotoId, leftSidePhotoId);
    }
}
