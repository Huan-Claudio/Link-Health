package br.edu.pucgoias.linkhealth.config;

import br.edu.pucgoias.linkhealth.domain.UserAccount;
import br.edu.pucgoias.linkhealth.domain.UserAccountRepository;
import br.edu.pucgoias.linkhealth.domain.MobileSessionRepository;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.Optional;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Service;

/**
 * Mantém sessões revogáveis do aplicativo. O token puro só é devolvido no login;
 * no servidor é guardado somente um hash SHA-256, nunca o token original.
 */
@Service
@Profile({"local", "postgres"})
public class MobileSessionService {

    private static final Duration DURATION = Duration.ofDays(30);
    private static final SecureRandom RANDOM = new SecureRandom();
    private final MobileSessionRepository sessions;
    private final UserAccountRepository accounts;

    public MobileSessionService(MobileSessionRepository sessions, UserAccountRepository accounts) {
        this.sessions = sessions;
        this.accounts = accounts;
    }

    public IssuedSession create(UserAccount account) {
        byte[] bytes = new byte[32];
        RANDOM.nextBytes(bytes);
        String token = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
        Instant expiresAt = Instant.now().plus(DURATION);
        sessions.deleteExpired(Instant.now());
        sessions.save(new MobileSessionRepository.Stored(hash(token), account.id(), expiresAt));
        return new IssuedSession(token, expiresAt);
    }

    public Optional<MobilePrincipal> authenticate(String token) {
        if (token == null || token.isBlank()) {
            return Optional.empty();
        }
        String tokenHash = hash(token);
        var session = sessions.find(tokenHash).orElse(null);
        if (session == null) {
            return Optional.empty();
        }
        if (!session.expiresAt().isAfter(Instant.now())) {
            sessions.delete(tokenHash);
            return Optional.empty();
        }
        // O papel vem da conta persistida, nunca de um perfil escolhido pelo cliente.
        return accounts.findById(session.accountId()).map(a -> new MobilePrincipal(a.id(), a.role()));
    }

    private static String hash(String token) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(token.getBytes(StandardCharsets.UTF_8));
            return Base64.getUrlEncoder().withoutPadding().encodeToString(digest);
        } catch (NoSuchAlgorithmException exception) {
            throw new IllegalStateException("SHA-256 não está disponível na JVM.", exception);
        }
    }

    public void revokeAccount(java.util.UUID id) {
        sessions.deleteByAccount(id);
    }

    public void revoke(String token) { if (token != null && !token.isBlank()) sessions.delete(hash(token)); }

    public record IssuedSession(String token, Instant expiresAt) {
    }

}
