package br.edu.pucgoias.linkhealth.domain;

import java.util.Optional;
import java.util.UUID;

public interface ProfileImageRepository {
    Optional<ProfileImage> find(UUID accountId);
    void save(ProfileImage image);
}
