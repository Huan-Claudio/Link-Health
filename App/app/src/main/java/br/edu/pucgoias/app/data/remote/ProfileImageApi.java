package br.edu.pucgoias.app.data.remote;

import org.json.JSONObject;

public final class ProfileImageApi {
    public void upload(String token, byte[] bytes, RecordsApi.Callback<JSONObject> callback) {
        BackendApi.uploadMultipart("/api/v1/me/profile-image", token, bytes, "perfil", "image/jpeg", json(callback));
    }
    public void avatar(String token, String code, RecordsApi.Callback<JSONObject> callback) {
        try { BackendApi.patch("/api/v1/me/avatar", new JSONObject().put("code", code), token, json(callback)); }
        catch (Exception e) { callback.onError("Não foi possível preparar o avatar."); }
    }
    public void download(String token, RecordsApi.Callback<byte[]> callback) {
        BackendApi.download("/api/v1/me/profile-image/content", token, new BackendApi.BinaryCallback() {
            public void onSuccess(byte[] bytes) { callback.onSuccess(bytes); }
            public void onError(String message) { callback.onError(message); }
        });
    }
    private BackendApi.Callback json(RecordsApi.Callback<JSONObject> callback) {
        return new BackendApi.Callback() {
            public void onSuccess(String body) {
                try { callback.onSuccess(new JSONObject(body)); }
                catch (Exception e) { callback.onError("Não foi possível ler a imagem de perfil salva."); }
            }
            public void onError(String message) { callback.onError(message); }
        };
    }
}
