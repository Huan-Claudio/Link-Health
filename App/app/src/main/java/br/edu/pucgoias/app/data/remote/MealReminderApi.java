package br.edu.pucgoias.app.data.remote;

import br.edu.pucgoias.app.BuildConfig;
import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import org.json.*;

/** Consultas curtas para o receptor de alarme nao depender do timeout das operacoes com fotos. */
public final class MealReminderApi {
    public static final class Failure extends IOException {
        public final int status;
        Failure(int status) { super("Nao foi possivel sincronizar lembretes.");this.status=status; }
    }
    public JSONObject request(String path,String method,String token,JSONObject body) throws IOException,JSONException {
        HttpURLConnection c=(HttpURLConnection)new URL(BuildConfig.BACKEND_BASE_URL+path).openConnection();
        try {
            c.setInstanceFollowRedirects(false);c.setUseCaches(false);c.setConnectTimeout(1500);c.setReadTimeout(2000);
            c.setRequestMethod(method);c.setRequestProperty("Authorization","Bearer "+token);c.setRequestProperty("Accept","application/json");
            if(body!=null) {
                byte[] data=body.toString().getBytes(StandardCharsets.UTF_8);
                c.setRequestProperty("Content-Type","application/json");c.setDoOutput(true);c.setFixedLengthStreamingMode(data.length);
                try(OutputStream out=c.getOutputStream()){out.write(data);}
            }
            int status=c.getResponseCode();if(status!=200)throw new Failure(status);
            ByteArrayOutputStream bytes=new ByteArrayOutputStream();
            try(InputStream in=c.getInputStream()){
                byte[] buffer=new byte[4096];int n;
                while((n=in.read(buffer))!=-1){if(bytes.size()+n>256*1024)throw new IOException("Resposta muito grande.");bytes.write(buffer,0,n);}
            }
            return new JSONObject(bytes.toString("UTF-8"));
        } finally {c.disconnect();}
    }
}
