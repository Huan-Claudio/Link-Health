package br.edu.pucgoias.linkhealth.infrastructure.local;

import br.edu.pucgoias.linkhealth.domain.MobileSessionRepository;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Repository;

@Repository
@Profile("local")
public class InMemoryMobileSessionRepository implements MobileSessionRepository {
    private final ConcurrentHashMap<String, Stored> entries = new ConcurrentHashMap<>();
    public void save(Stored session) { entries.put(session.tokenHash(), session); }
    public Optional<Stored> find(String hash) { return Optional.ofNullable(entries.get(hash)); }
    public void delete(String hash) { entries.remove(hash); }
    public void deleteByAccount(UUID id) { entries.values().removeIf(s -> s.accountId().equals(id)); }
    public void deleteExpired(Instant now) { entries.values().removeIf(s -> !s.expiresAt().isAfter(now)); }
}
