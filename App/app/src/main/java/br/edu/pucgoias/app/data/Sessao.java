package br.edu.pucgoias.app.data;

import android.content.Context;
import br.edu.pucgoias.app.BuildConfig;
import br.edu.pucgoias.app.model.Perfil;
import br.edu.pucgoias.app.data.remote.AccountSession;
import java.time.Instant;
import java.util.UUID;
import java.util.concurrent.CopyOnWriteArraySet;
import org.json.JSONObject;

/** Sessao da conta real. O token persistido e cifrado e restrito ao servidor deste APK. */
public final class Sessao {
    private static SessionStore store;
    private static boolean logado;
    private static Perfil perfil = Perfil.PACIENTE;
    private static String nomeUsuario = "", email = "", accessToken = "", expiresAt = "";
    private static String avatarCode = "INITIALS", imageVersion = "";
    private static UUID usuarioId;
    private static final CopyOnWriteArraySet<Runnable> observers = new CopyOnWriteArraySet<>();
    private Sessao() {}

    public static void inicializar(Context context) {
        store = new SessionStore(context.getApplicationContext());
        JSONObject value = store.load();
        if (value == null) return;
        try {
            if (!BuildConfig.BACKEND_BASE_URL.equals(value.getString("server"))
                    || !Instant.parse(value.getString("expiresAt")).isAfter(Instant.now())) {
                sair(); return;
            }
            usuarioId = UUID.fromString(value.getString("id"));
            perfil = Perfil.valueOf(value.getString("role"));
            nomeUsuario = value.getString("fullName"); email = value.getString("email");
            accessToken = value.getString("token"); expiresAt = value.getString("expiresAt");
            avatarCode = value.optString("avatarCode", "INITIALS"); imageVersion = value.optString("imageVersion", "");
            logado = !accessToken.isEmpty();
        } catch (Exception invalid) { sair(); }
    }
    /** Compatibilidade dos testes visuais antigos: sessao de exemplo nunca e persistida. */
    public static void entrar(Perfil novoPerfil) {
        sair(); logado = true; perfil = novoPerfil;
        nomeUsuario = novoPerfil == Perfil.NUTRICIONISTA ? MockData.NOME_NUTRICIONISTA : MockData.getPacienteLogado().getNome();
    }
    public static boolean entrar(AccountSession conta) {
        usuarioId = conta.getId(); perfil = conta.getPerfil(); nomeUsuario = conta.getNome(); email = conta.getEmail();
        accessToken = conta.getAccessToken(); expiresAt = conta.getExpiresAt(); logado = true;
        avatarCode = "INITIALS"; imageVersion = "";
        if (!persistir()) { sair(); return false; }
        avisar(); return true;
    }
    public static void atualizarPerfil(JSONObject value) {
        if (usuarioId == null || !usuarioId.toString().equals(value.optString("id"))) return;
        nomeUsuario = value.optString("fullName", nomeUsuario); email = value.optString("email", email);
        perfil = Perfil.valueOf(value.optString("role", perfil.name()));
        avatarCode = value.isNull("avatarCode") ? "" : value.optString("avatarCode", "INITIALS");
        imageVersion = value.isNull("imageVersion") ? "" : value.optString("imageVersion", "");
        persistir(); avisar();
    }
    private static boolean persistir() {
        if (store == null || usuarioId == null) return false;
        try {
            return store.save(new JSONObject().put("server", BuildConfig.BACKEND_BASE_URL)
                    .put("id", usuarioId.toString()).put("fullName", nomeUsuario).put("email", email)
                    .put("role", perfil.name()).put("token", accessToken).put("expiresAt", expiresAt)
                    .put("avatarCode", avatarCode).put("imageVersion", imageVersion));
        } catch (Exception failure) { return false; }
    }
    public static void sair() {
        // Os dados guardados para uso sem conexão saem junto com a conta.
        br.edu.pucgoias.app.data.local.CacheLocal.limpar();
        if (store != null) store.clear();
        logado = false; perfil = Perfil.PACIENTE; nomeUsuario = ""; email = "";
        usuarioId = null; accessToken = ""; expiresAt = ""; avatarCode = "INITIALS"; imageVersion = "";
        avisar();
    }
    public static void observar(Runnable observer) { observers.add(observer); }
    public static void removerObservador(Runnable observer) { observers.remove(observer); }
    private static void avisar() { for (Runnable observer : observers) observer.run(); }
    public static boolean isLogado() { return logado; }
    public static boolean temSessaoRemota() { return usuarioId != null && !accessToken.isEmpty(); }
    public static UUID getUsuarioId() { return usuarioId; }
    public static String getAccessToken() { return accessToken; }
    public static Perfil getPerfil() { return perfil; }
    public static String getNomeUsuario() { return nomeUsuario; }
    public static String getAvatarCode() { return avatarCode; }
    public static String getImageVersion() { return imageVersion; }
    public static String getExpiresAt() { return expiresAt; }
    public static void setNomeUsuario(String nome) { nomeUsuario = nome; persistir(); avisar(); }
}
