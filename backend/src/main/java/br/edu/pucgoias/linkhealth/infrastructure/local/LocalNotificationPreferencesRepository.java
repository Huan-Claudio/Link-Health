package br.edu.pucgoias.linkhealth.infrastructure.local;
import br.edu.pucgoias.linkhealth.domain.*;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Repository;
@Repository
@Profile("local")
public class LocalNotificationPreferencesRepository implements NotificationPreferencesRepository {
    private final Map<UUID,NotificationPreferences> values = new ConcurrentHashMap<>();
    public Optional<NotificationPreferences> find(UUID id) { return Optional.ofNullable(values.get(id)); }
    public NotificationPreferences save(NotificationPreferences value) { values.put(value.userId(),value);return value; }
}
