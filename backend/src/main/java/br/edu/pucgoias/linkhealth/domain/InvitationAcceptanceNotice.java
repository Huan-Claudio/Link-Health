package br.edu.pucgoias.linkhealth.domain;

import java.time.Instant;
import java.util.UUID;

public record InvitationAcceptanceNotice(UUID id, UUID followUpId, UUID nutritionistId,
        UUID patientId, Instant acceptedAt, Instant acknowledgedAt) {}
