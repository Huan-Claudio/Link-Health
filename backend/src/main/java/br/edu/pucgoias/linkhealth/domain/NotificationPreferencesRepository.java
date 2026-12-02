package br.edu.pucgoias.linkhealth.domain;
import java.util.Optional;
import java.util.UUID;
public interface NotificationPreferencesRepository {
    Optional<NotificationPreferences> find(UUID userId);
    NotificationPreferences save(NotificationPreferences value);
    default void lockAccount(UUID userId) { }
}
