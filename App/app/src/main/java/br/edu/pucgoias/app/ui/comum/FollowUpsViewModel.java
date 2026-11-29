package br.edu.pucgoias.app.ui.comum;

import android.os.Handler;
import android.os.Looper;
import androidx.lifecycle.MutableLiveData;
import androidx.lifecycle.ViewModel;
import br.edu.pucgoias.app.data.Sessao;
import br.edu.pucgoias.app.data.remote.ClinicalApi;
import org.json.*;
import java.net.URLEncoder;

/** Mantém as respostas e operações durante a rotação; busca antiga nunca sobrescreve a atual. */
public class FollowUpsViewModel extends ViewModel {
    public final MutableLiveData<Integer> changes = new MutableLiveData<>(0);
    public JSONArray links = new JSONArray(), results = new JSONArray();
    public boolean loading, searching, pending, loaded;
    public String error, query = "";
    private final Handler main = new Handler(Looper.getMainLooper());
    private final ClinicalApi api = new ClinicalApi();
    private int generation;
    private boolean cleared;
    private String linksError;

    private void changed() { if (!cleared) changes.setValue(changes.getValue() + 1); }
    public void load() { load(null); }
    private void load(String notice) {
        if (loading || pending) return;
        loading = true; error = notice; changed();
        api.request("GET", "/api/v1/me/follow-ups", null, new ClinicalApi.Callback() {
            public void success(String body) { main.post(() -> {
                if (cleared) return;
                loading = false;
                try { links = new JSONArray(body); loaded = true; linksError = null; error = notice; }
                catch (JSONException e) { loaded = false; linksError = "Resposta inválida do servidor."; error = linksError; }
                changed();
                if (loaded && !query.isEmpty()) search(query);
            }); }
            public void error(String message) { main.post(() -> {
                if (cleared) return;
                loading = false; loaded = false; linksError = message; error = message; changed();
            }); }
        });
    }
    public void search(String text) {
        query = text.trim();
        int version = ++generation;
        results = new JSONArray(); searching = !query.isEmpty(); error = linksError; changed();
        if (query.isEmpty()) return;
        final String term = query;
        main.postDelayed(() -> {
            if (cleared || version != generation) return;
            try {
                api.request("GET", "/api/v1/patients/search?query=" + URLEncoder.encode(term, "UTF-8"), null,
                        new ClinicalApi.Callback() {
                    public void success(String body) { main.post(() -> {
                        if (cleared || version != generation) return;
                        try { results = new JSONArray(body); } catch (JSONException e) { error = "Resposta inválida do servidor."; }
                        searching = false; changed();
                    }); }
                    public void error(String message) { main.post(() -> {
                        if (cleared || version != generation) return;
                        searching = false; error = message; changed();
                    }); }
                });
            } catch (java.io.UnsupportedEncodingException e) { searching = false; error = "Não foi possível buscar."; changed(); }
        }, 350);
    }
    public String status(String patientId) {
        for (int i = 0; i < links.length(); i++) {
            JSONObject link = links.optJSONObject(i);
            String status = link.optString("status");
            if (patientId.equals(link.optString("patientId")) && (status.equals("ATIVO") || status.equals("PENDENTE"))) return status;
        }
        return "";
    }
    public void invite(String patient) {
        if (!status(patient).isEmpty()) return;
        mutate("/api/v1/follow-ups", ClinicalApi.body("nutritionistId", Sessao.getUsuarioId(), "patientId", patient));
    }
    public void respond(String id, boolean accept) {
        mutate("/api/v1/follow-ups/" + id + "/response", ClinicalApi.body("patientId", Sessao.getUsuarioId(), "accept", accept));
    }
    public void deactivate(String id) {
        String owner = Sessao.getPerfil() == br.edu.pucgoias.app.model.Perfil.PACIENTE ? "patientId" : "nutritionistId";
        mutate("/api/v1/follow-ups/" + id + "/deactivate", ClinicalApi.body(owner, Sessao.getUsuarioId()));
    }
    private void mutate(String path, JSONObject body) {
        if (pending || loading || !loaded) return;
        pending = true; error = null; changed();
        api.request("POST", path, body, new ClinicalApi.Callback() {
            public void success(String body) { main.post(() -> {
                if (cleared) return;
                pending = false;
                String notice = null;
                try { mergeMutation(new JSONObject(body)); }
                catch (JSONException e) { notice = "Atualize para confirmar o resultado da operação."; }
                load(notice);
            }); }
            public void error(String message) { main.post(() -> {
                if (cleared) return;
                pending = false;
                // A gravacao pode ter ocorrido mesmo se a resposta se perdeu na rede.
                // Reconsulta o estado antes de permitir outra operacao sobre o convite.
                load(message);
            }); }
        });
    }
    private void mergeMutation(JSONObject saved) throws JSONException {
        String id = saved.getString("id");
        for (int i = 0; i < links.length(); i++) {
            JSONObject link = links.getJSONObject(i);
            if (id.equals(link.optString("id"))) {
                java.util.Iterator<String> keys = saved.keys();
                while (keys.hasNext()) { String key = keys.next(); link.put(key, saved.get(key)); }
                return; // Preserva os nomes enquanto a consulta completa esta em andamento.
            }
        }
        links.put(saved);
    }
    @Override protected void onCleared() { cleared = true; generation++; main.removeCallbacksAndMessages(null); }
}
