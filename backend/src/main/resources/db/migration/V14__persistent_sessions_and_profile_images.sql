-- Acrescenta sessoes revogaveis e a imagem do perfil sem alterar contas/registros existentes.
CREATE TABLE mobile_sessions (
    token_hash VARCHAR(44) PRIMARY KEY,
    account_id UUID NOT NULL REFERENCES user_accounts(id) ON DELETE CASCADE,
    expires_at TIMESTAMPTZ NOT NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP
);
CREATE INDEX idx_mobile_sessions_account ON mobile_sessions(account_id);
CREATE INDEX idx_mobile_sessions_expiry ON mobile_sessions(expires_at);

CREATE TABLE profile_images (
    account_id UUID PRIMARY KEY REFERENCES user_accounts(id) ON DELETE CASCADE,
    avatar_code VARCHAR(20),
    encrypted_content BYTEA,
    content_type VARCHAR(20),
    version UUID NOT NULL,
    CHECK ((avatar_code IN ('INITIALS', 'BLUE', 'GREEN', 'PURPLE') AND encrypted_content IS NULL AND content_type IS NULL)
        OR (avatar_code IS NULL AND encrypted_content IS NOT NULL AND content_type = 'image/jpeg')),
    CHECK (avatar_code IS NOT NULL OR encrypted_content IS NOT NULL)
);
