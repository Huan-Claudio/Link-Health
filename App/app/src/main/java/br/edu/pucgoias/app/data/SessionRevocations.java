package br.edu.pucgoias.app.data;

import android.content.Context;
import br.edu.pucgoias.app.BuildConfig;
import br.edu.pucgoias.app.data.remote.AccountApi;
import java.time.Instant;
import org.json.JSONArray;
import org.json.JSONObject;

/** Repete a revogacao se o usuario sair sem rede. A fila tambem e cifrada e nunca restaura login. */
public final class SessionRevocations {
    private static SessionStore store;
    private static JSONArray pending = new JSONArray();
    private static boolean sending;
    private SessionRevocations() {}
    public static synchronized void initialize(Context context) {
        store = new SessionStore(context, "link_health_revocations");
        JSONObject saved = store.load();
        pending = saved == null ? new JSONArray() : saved.optJSONArray("pending");
        if (pending == null) pending = new JSONArray();
    }
    public static synchronized void enqueue(String token, String expiresAt) {
        try {
            pending.put(new JSONObject().put("token", token).put("expiresAt", expiresAt)
                    .put("server", BuildConfig.BACKEND_BASE_URL));
            persist();
        } catch (Exception ignored) { /* A exclusao da sessao local continua ocorrendo. */ }
    }
    public static synchronized void flush() {
        if (sending || store == null) return;
        for (int i = pending.length() - 1; i >= 0; i--) {
            try {
                if (!Instant.parse(pending.getJSONObject(i).getString("expiresAt")).isAfter(Instant.now())) pending.remove(i);
            } catch (Exception invalid) { pending.remove(i); }
        }
        persist();
        for (int i = 0; i < pending.length(); i++) {
            JSONObject item = pending.optJSONObject(i);
            if (item == null || !BuildConfig.BACKEND_BASE_URL.equals(item.optString("server"))) continue;
            sending = true;
            String token = item.optString("token");
            new AccountApi().revoke(token, new AccountApi.RevocationCallback() {
                public void completed() {
                    synchronized (SessionRevocations.class) {
                        for (int j = pending.length() - 1; j >= 0; j--)
                            if (token.equals(pending.optJSONObject(j).optString("token"))) pending.remove(j);
                        persist(); sending = false;
                    }
                    flush();
                }
                public void unavailable() { synchronized (SessionRevocations.class) { sending = false; } }
            });
            return;
        }
    }
    private static void persist() {
        if (store == null) return;
        try { store.save(new JSONObject().put("pending", pending)); } catch (Exception ignored) { }
    }
}
