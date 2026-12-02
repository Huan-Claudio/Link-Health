package br.edu.pucgoias.linkhealth.domain;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

public interface MobileSessionRepository {
    record Stored(String tokenHash, UUID accountId, Instant expiresAt) {}
    void save(Stored session);
    Optional<Stored> find(String tokenHash);
    void delete(String tokenHash);
    void deleteByAccount(UUID accountId);
    void deleteExpired(Instant now);
}
