package br.edu.pucgoias.app.data.remote;

import java.util.UUID;

import br.edu.pucgoias.app.model.Perfil;

/** Identidade e token com validade devolvidos pela API. A persistencia usa o Android Keystore. */
public final class AccountSession {

    private final UUID id;
    private final String nome;
    private final String email;
    private final Perfil perfil;
    private final String accessToken;
    private final String expiresAt;

    public AccountSession(UUID id, String nome, String email, Perfil perfil, String accessToken) {
        this(id, nome, email, perfil, accessToken, java.time.Instant.now().plus(java.time.Duration.ofDays(30)).toString());
    }

    public AccountSession(UUID id, String nome, String email, Perfil perfil, String accessToken, String expiresAt) {
        this.id = id;
        this.nome = nome;
        this.email = email;
        this.perfil = perfil;
        this.accessToken = accessToken;
        this.expiresAt = expiresAt;
    }

    public UUID getId() { return id; }
    public String getNome() { return nome; }
    public String getEmail() { return email; }
    public Perfil getPerfil() { return perfil; }
    public String getAccessToken() { return accessToken; }
    public String getExpiresAt() { return expiresAt; }
}
