package br.edu.pucgoias.linkhealth.infrastructure.postgres;

import br.edu.pucgoias.linkhealth.domain.*;
import java.util.*;
import org.springframework.context.annotation.Profile;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
@Profile("postgres")
public class PostgresProfileImageRepository implements ProfileImageRepository {
    private final JdbcTemplate jdbc;
    public PostgresProfileImageRepository(JdbcTemplate jdbc) { this.jdbc = jdbc; }
    public Optional<ProfileImage> find(UUID id) {
        return jdbc.query("SELECT * FROM profile_images WHERE account_id = ?", (rs, n) ->
                new ProfileImage(id, rs.getString("avatar_code"), rs.getBytes("encrypted_content"),
                        rs.getString("content_type"), rs.getObject("version", UUID.class)), id).stream().findFirst();
    }
    public void save(ProfileImage image) {
        jdbc.update("""
                INSERT INTO profile_images(account_id, avatar_code, encrypted_content, content_type, version)
                VALUES (?, ?, ?, ?, ?) ON CONFLICT (account_id) DO UPDATE SET
                avatar_code = EXCLUDED.avatar_code, encrypted_content = EXCLUDED.encrypted_content,
                content_type = EXCLUDED.content_type, version = EXCLUDED.version
                """, image.accountId(), image.avatarCode(), image.encryptedContent(), image.contentType(), image.version());
    }
}
