package br.edu.pucgoias.app.data.remote;

import android.util.Log;

import org.json.JSONException;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Integração externa (R7): temperatura máxima de hoje em Goiânia pela API pública Open-Meteo
 * (https://open-meteo.com, gratuita e sem chave). Usada só na dica de hidratação do card de água.
 * Não passa pelo BackendApi: uma falha aqui não mostra o aviso "Sem conexão com a API", que é
 * só do servidor do Link Health.
 */
public final class ClimaApi {

    public interface Callback {
        void onSuccess(double temperaturaMaxima);

        void onError();
    }

    private static final String LOG_TAG = "LinkHealthClima";

    /** Goiânia (cidade fixa): latitude/longitude e fuso de Brasília; só o dia de hoje. */
    static final String URL_GOIANIA =
            "https://api.open-meteo.com/v1/forecast"
                    + "?latitude=-16.6869&longitude=-49.2648"
                    + "&daily=temperature_2m_max"
                    + "&timezone=America%2FSao_Paulo&forecast_days=1";

    private static final int TIMEOUT_MILLIS = 10_000;
    private static final int MAX_BYTES = 64 * 1024;
    private static final ExecutorService EXECUTOR = Executors.newSingleThreadExecutor();

    private ClimaApi() {}

    /** Busca a máxima de hoje em segundo plano; o callback roda fora da thread principal. */
    public static void temperaturaMaximaHoje(Callback callback) {
        EXECUTOR.execute(
                () -> {
                    HttpURLConnection conexao = null;
                    try {
                        conexao = (HttpURLConnection) new URL(URL_GOIANIA).openConnection();
                        conexao.setConnectTimeout(TIMEOUT_MILLIS);
                        conexao.setReadTimeout(TIMEOUT_MILLIS);
                        conexao.setRequestProperty("Accept", "application/json");
                        if (conexao.getResponseCode() != HttpURLConnection.HTTP_OK) {
                            callback.onError();
                            return;
                        }
                        String corpo;
                        try (InputStream entrada = conexao.getInputStream()) {
                            corpo = ler(entrada);
                        }
                        callback.onSuccess(lerTemperaturaMaxima(corpo));
                    } catch (IOException | JSONException | ClassCastException erro) {
                        Log.w(LOG_TAG, "Open-Meteo indisponível: " + erro.getMessage());
                        callback.onError();
                    } finally {
                        if (conexao != null) conexao.disconnect();
                    }
                });
    }

    /** Resposta da Open-Meteo: {"daily": {"time": ["2026-12-02"], "temperature_2m_max": [33.1]}}. */
    static double lerTemperaturaMaxima(String json) throws JSONException {
        return new JSONObject(json)
                .getJSONObject("daily")
                .getJSONArray("temperature_2m_max")
                .getDouble(0);
    }

    private static String ler(InputStream entrada) throws IOException {
        ByteArrayOutputStream saida = new ByteArrayOutputStream();
        byte[] buffer = new byte[4096];
        int lidos;
        while ((lidos = entrada.read(buffer)) != -1) {
            if (saida.size() + lidos > MAX_BYTES) throw new IOException("Resposta grande demais");
            saida.write(buffer, 0, lidos);
        }
        return new String(saida.toByteArray(), StandardCharsets.UTF_8);
    }
}
