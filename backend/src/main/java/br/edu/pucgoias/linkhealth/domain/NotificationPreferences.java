package br.edu.pucgoias.linkhealth.domain;
import java.time.Instant;
import java.util.UUID;
public record NotificationPreferences(UUID userId, boolean enabled, Instant updatedAt) {}
