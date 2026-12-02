package br.edu.pucgoias.linkhealth.domain;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;
public record DailyNote(UUID patientId, LocalDate date, String notes, Instant updatedAt) {}
