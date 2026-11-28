package br.edu.pucgoias.linkhealth.infrastructure.local;

import br.edu.pucgoias.linkhealth.domain.*;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Repository;

@Repository
@Profile("local")
public class InMemoryProfileImageRepository implements ProfileImageRepository {
    private final Map<UUID, ProfileImage> images = new ConcurrentHashMap<>();
    public Optional<ProfileImage> find(UUID id) { return Optional.ofNullable(images.get(id)); }
    public void save(ProfileImage image) { images.put(image.accountId(), image); }
}
