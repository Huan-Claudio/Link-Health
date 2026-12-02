package br.edu.pucgoias.app.ui.comum;

import android.app.Application;
import android.net.Uri;
import android.os.Handler;
import android.os.Looper;
import androidx.lifecycle.AndroidViewModel;
import androidx.lifecycle.MutableLiveData;
import br.edu.pucgoias.app.data.Sessao;
import br.edu.pucgoias.app.data.remote.*;
import java.io.File;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import org.json.JSONObject;

public class ProfileImageViewModel extends AndroidViewModel {
    public final MutableLiveData<Integer> changes = new MutableLiveData<>(0);
    public boolean busy;
    public String message;
    private final Handler main = new Handler(Looper.getMainLooper());
    private final ExecutorService worker = Executors.newSingleThreadExecutor();
    private boolean cleared;
    public ProfileImageViewModel(Application app) { super(app); }
    public void photo(Uri uri, File temporary) {
        if (busy) return;
        busy = true; changed();
        String token = Sessao.getAccessToken();
        worker.execute(() -> {
            try {
                byte[] bytes = PhotoPreparation.read(getApplication().getContentResolver(), uri, "image/jpeg");
                new ProfileImageApi().upload(token, bytes, callback(token));
            } catch (Exception e) { failed(e.getMessage() == null ? "Não foi possível preparar a foto." : e.getMessage()); }
            finally { if (temporary != null) temporary.delete(); }
        });
    }
    public void avatar(String code) {
        if (busy) return;
        busy = true; changed();
        String token = Sessao.getAccessToken();
        new ProfileImageApi().avatar(token, code, callback(token));
    }
    private RecordsApi.Callback<JSONObject> callback(String token) {
        return new RecordsApi.Callback<JSONObject>() {
            public void onSuccess(JSONObject profile) { main.post(() -> {
                if (cleared) return;
                busy = false;
                if (token.equals(Sessao.getAccessToken())) Sessao.atualizarPerfil(profile);
                message = "Imagem de perfil salva."; changed();
            }); }
            public void onError(String error) { failed(error); }
        };
    }
    private void failed(String error) { main.post(() -> { if (!cleared) { busy = false; message = error; changed(); } }); }
    private void changed() { if (!cleared) changes.setValue(changes.getValue() + 1); }
    @Override protected void onCleared() { cleared = true; worker.shutdown(); }
}
