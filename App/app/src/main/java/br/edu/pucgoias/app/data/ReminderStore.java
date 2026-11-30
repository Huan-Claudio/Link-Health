package br.edu.pucgoias.app.data;

import android.content.Context;
import android.content.SharedPreferences;
import br.edu.pucgoias.app.BuildConfig;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.LocalDate;
import java.util.*;
import org.json.JSONObject;

/** Plano cifrado com a infraestrutura da sessao; preferencias e comprovantes separados por conta/servidor. */
@android.annotation.SuppressLint("ApplySharedPref") // O alarme/processo seguinte precisa observar a gravação concluída.
public final class ReminderStore {
    private final SessionStore cache;
    private final SharedPreferences preferences;
    public ReminderStore(Context context) {
        cache=new SessionStore(context,"link_health_meal_reminders");
        preferences=context.getSharedPreferences("link_health_reminder_preferences",Context.MODE_PRIVATE);
    }
    public static String scope(UUID id) {
        if(id==null)return "";
        try {
            byte[] digest=MessageDigest.getInstance("SHA-256").digest((BuildConfig.BACKEND_BASE_URL+"|"+id).getBytes(StandardCharsets.UTF_8));
            StringBuilder value=new StringBuilder();for(byte b:digest)value.append(String.format(java.util.Locale.ROOT,"%02x",b&255));return value.toString();
        } catch(Exception e) { throw new IllegalStateException(e); }
    }
    public JSONObject load() { JSONObject value=cache.load();return value==null?new JSONObject():value; }
    public boolean save(JSONObject value) { return cache.save(value); }
    public boolean enabled(String owner) { return preferences.getBoolean(owner+".enabled",true); }
    public boolean dirty(String owner) { return preferences.getBoolean(owner+".dirty",false); }
    public long version(String owner) { return preferences.getLong(owner+".version",0); }
    public void choose(String owner,boolean enabled) {
        preferences.edit().putBoolean(owner+".enabled",enabled).putBoolean(owner+".dirty",true)
                .putLong(owner+".version",version(owner)+1).commit();
    }
    public void accept(String owner,long version,boolean enabled) {
        if(version(owner)!=version)return;
        preferences.edit().putBoolean(owner+".enabled",enabled).putBoolean(owner+".dirty",false).commit();
    }
    public boolean delivered(String owner,String logical,LocalDate day) {
        return preferences.contains(owner+".done."+day+"."+logical);
    }
    public boolean claim(String owner,String logical,LocalDate day) {
        if(delivered(owner,logical,day))return false;
        SharedPreferences.Editor edit=preferences.edit();
        String prefix=owner+".done.";
        for(String key:preferences.getAll().keySet()) {
            if(!key.startsWith(prefix))continue;
            try {if(LocalDate.parse(key.substring(prefix.length(),prefix.length()+10)).isBefore(day.minusDays(7)))edit.remove(key);}
            catch(RuntimeException invalid){edit.remove(key);}
        }
        return edit.putLong(prefix+day+"."+logical,System.currentTimeMillis()).commit();
    }
    public boolean asked(String name) { return preferences.getBoolean("asked."+name,false); }
    public void asked(String name,boolean value) { preferences.edit().putBoolean("asked."+name,value).commit(); }
    public boolean acceptanceDelivered(String owner,String id) { return preferences.contains(owner+".acceptance."+id); }
    public boolean claimAcceptance(String owner,String id) {
        return !acceptanceDelivered(owner,id) && preferences.edit().putLong(owner+".acceptance."+id,System.currentTimeMillis()).commit();
    }
    public void releaseAcceptance(String owner,String id) { preferences.edit().remove(owner+".acceptance."+id).commit(); }
}
