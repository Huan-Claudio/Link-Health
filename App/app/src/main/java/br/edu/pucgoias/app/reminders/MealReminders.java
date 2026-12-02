package br.edu.pucgoias.app.reminders;

import android.app.job.*;
import android.content.*;
import android.os.*;
import br.edu.pucgoias.app.data.*;
import br.edu.pucgoias.app.data.remote.MealReminderApi;
import br.edu.pucgoias.app.model.Perfil;
import java.time.*;
import java.util.*;
import java.util.concurrent.*;
import org.json.*;

/** Alarmes de refeições e avisos de aceite, separados por perfil e sem serviço permanente. */
public final class MealReminders {
    public static final int JOB_ID=7402;
    private static MealReminders instance;
    private final Context context;
    private final ReminderStore store;
    private final MealReminderScheduler scheduler;
    private final Object lock=new Object();
    private final Handler main=new Handler(Looper.getMainLooper());
    private final ExecutorService sync=Executors.newSingleThreadExecutor();
    private final ExecutorService alarms=Executors.newCachedThreadPool();
    private final Set<Runnable> observers=new CopyOnWriteArraySet<>();
    private final List<Runnable> waiters=new ArrayList<>();
    private JSONObject state;
    private String boundToken="";
    private boolean syncing,rerun;
    private long lastRequest;
    private String error="";
    private MealReminders(Context context) {
        this.context=context.getApplicationContext();store=new ReminderStore(this.context);
        scheduler=new MealReminderScheduler(this.context);state=store.load();
        Sessao.observar(this::sessionChanged);
        sessionChanged();
    }
    public static synchronized MealReminders get(Context context) {
        if(instance==null)instance=new MealReminders(context);
        return instance;
    }
    private String owner() {
        try {
            if(!Sessao.temSessaoRemota() || !Instant.parse(Sessao.getExpiresAt()).isAfter(Instant.now()))return "";
            return ReminderStore.scope(Sessao.getUsuarioId());
        } catch(RuntimeException invalid) { return ""; }
    }
    private boolean patient() { return !owner().isEmpty() && Sessao.getPerfil()==Perfil.PACIENTE; }
    private boolean matches(String owner,String token) { return !owner.isEmpty() && owner.equals(owner()) && token.equals(Sessao.getAccessToken()); }
    private void put(String key,Object value) { try{state.put(key,value);}catch(JSONException e){throw new IllegalStateException(e);} }
    private void sessionChanged() {
        boolean changed;
        synchronized(lock) {
            String owner=owner();
            changed=!owner.equals(state.optString("owner")) || !boundToken.equals(Sessao.getAccessToken());
            if(!owner.equals(state.optString("owner"))) {
                scheduler.cancelAlarm();scheduler.clearNotifications();state=new JSONObject();put("owner",owner);store.save(state);
            }
            boundToken=Sessao.getAccessToken();
            reconcileLocked();
        }
        notifyObservers();
        if(changed && !owner().isEmpty())refresh(true,null);
    }
    public boolean enabled() { synchronized(lock){return store.enabled(owner());} }
    public String lastError() { synchronized(lock){return error;} }
    public boolean notificationsPermitted() { return patient()?scheduler.permitted():scheduler.acceptancePermitted(); }
    public boolean exactPermitted() { return scheduler.exact(); }
    public boolean asked(String name) { synchronized(lock){return store.asked(name);} }
    public void asked(String name,boolean value) { synchronized(lock){store.asked(name,value);} }
    public void observe(Runnable observer) { observers.add(observer); }
    public void removeObserver(Runnable observer) { observers.remove(observer); }
    private void notifyObservers() { main.post(()->{for(Runnable observer:observers)observer.run();}); }
    public void choose(boolean enabled) {
        synchronized(lock) {
            String owner=owner();if(owner.isEmpty())return;
            store.choose(owner,enabled);error="";
            if(!enabled){scheduler.cancelAlarm();scheduler.clearNotifications();put("nextAt",0L);}
            store.save(state);reconcileLocked();
        }
        notifyObservers();refresh(true,null);
    }
    public void reconcile() { synchronized(lock){reconcileLocked();} }
    private List<MealSchedule.Meal> mealsLocked() {
        List<MealSchedule.Meal> meals=new ArrayList<>();
        JSONArray rows=state.optJSONObject("snapshot")==null?null:state.optJSONObject("snapshot").optJSONArray("meals");
        Set<String> seen=new HashSet<>();
        for(int i=0;rows!=null&&i<rows.length();i++)try {
            JSONObject row=rows.getJSONObject(i);
            String logical=UUID.fromString(row.getString("logicalId")).toString();
            if(seen.add(logical))meals.add(new MealSchedule.Meal(logical,row.getString("name"),LocalTime.parse(row.getString("time"))));
        } catch(JSONException|RuntimeException invalid) { return Collections.emptyList(); }
        return meals;
    }
    private void jobsLocked(boolean needed) {
        JobScheduler jobs=context.getSystemService(JobScheduler.class);
        if(!needed){jobs.cancel(JOB_ID);return;}
        if(jobs.getPendingJob(JOB_ID)!=null)return;
        JobInfo info=new JobInfo.Builder(JOB_ID,new ComponentName(context,MealReminderJobService.class))
                .setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY).setPersisted(true)
                .setPeriodic(TimeUnit.MINUTES.toMillis(15),TimeUnit.MINUTES.toMillis(5)).build();
        jobs.schedule(info);
    }
    private void reconcileLocked() {
        String owner=owner();
        jobsLocked(!owner.isEmpty() && (store.enabled(owner) || store.dirty(owner)));
        if(owner.isEmpty() || !store.enabled(owner) || !owner.equals(state.optString("owner"))) {
            scheduler.cancelAlarm();scheduler.clearNotifications();put("nextAt",0L);store.save(state);return;
        }
        if(!patient()) {
            scheduler.cancelAlarm();scheduler.clearMeals();scheduler.acceptanceChannel();put("nextAt",0L);store.save(state);return;
        }
        scheduler.channel();
        if(!scheduler.permitted()){scheduler.cancelAlarm();put("nextAt",0L);store.save(state);return;}
        Instant now=Instant.now();LocalDate today=now.atZone(MealSchedule.ZONE).toLocalDate();
        long next=Long.MAX_VALUE;
        for(MealSchedule.Meal meal:mealsLocked()) {
            long candidate=MealSchedule.next(meal,now);
            if(Instant.ofEpochMilli(candidate).atZone(MealSchedule.ZONE).toLocalDate().equals(today)
                    &&store.delivered(owner,meal.logicalId,today))candidate=MealSchedule.at(meal,today.plusDays(1));
            next=Math.min(next,candidate);
        }
        // Uma consulta junto do disparo nao deve cancelar um alarme que o Android esta entregando.
        long previous=state.optLong("nextAt");
        if(previous>0 && previous<=now.toEpochMilli() && now.toEpochMilli()-previous<TimeUnit.MINUTES.toMillis(2)) {
            LocalDate day=Instant.ofEpochMilli(previous).atZone(MealSchedule.ZONE).toLocalDate();
            for(MealSchedule.Meal meal:MealSchedule.due(mealsLocked(),previous,now))
                if(!store.delivered(owner,meal.logicalId,day))next=Math.min(next,previous);
        }
        if(next==Long.MAX_VALUE || next>=Instant.parse(Sessao.getExpiresAt()).toEpochMilli()) {
            scheduler.cancelAlarm();put("nextAt",0L);
        } else { scheduler.schedule(owner,next);put("nextAt",next); }
        if(!store.save(state))scheduler.cancelAlarm();
    }
    public void refresh(boolean force,Runnable completed) {
        synchronized(lock) {
            if(completed!=null)waiters.add(completed);
            if(syncing){rerun|=force;return;}
            if(owner().isEmpty() || (!force&&SystemClock.elapsedRealtime()-lastRequest<20000)) { finishWaitersLocked();return; }
            syncing=true;lastRequest=SystemClock.elapsedRealtime();
        }
        sync.execute(()->{
            synchronize(true);
            boolean again;
            synchronized(lock){syncing=false;again=rerun;rerun=false;finishWaitersLocked();}
            notifyObservers();
            if(again)refresh(true,null);
        });
    }
    private void finishWaitersLocked() { for(Runnable waiter:waiters)main.post(waiter);waiters.clear(); }
    private void synchronize(boolean flushPreference) {
        String owner,token;boolean patient,dirty,enabled;long version;
        synchronized(lock) {
            owner=owner();token=Sessao.getAccessToken();patient=patient();version=store.version(owner);
            dirty=store.dirty(owner);enabled=store.enabled(owner);
        }
        if(owner.isEmpty())return;
        try {
            MealReminderApi api=new MealReminderApi();
            if(dirty && flushPreference) {
                JSONObject result=api.request("/api/v1/me/notification-preferences","PATCH",token,new JSONObject().put("enabled",enabled));
                synchronized(lock){if(matches(owner,token)&&store.version(owner)==version)store.accept(owner,version,result.getBoolean("enabled"));}
            }
            JSONObject result=api.request(patient?"/api/v1/me/meal-reminders":"/api/v1/me/invitation-acceptances","GET",token,null);
            if(patient) {
                if(!Sessao.getUsuarioId().toString().equals(result.getString("patientId"))
                        || !MealSchedule.ZONE.getId().equals(result.getString("zoneId")))throw new JSONException("Conta ou fuso invalido");
                JSONArray meals=result.getJSONArray("meals");
                for(int i=0;i<meals.length();i++){
                    JSONObject row=meals.getJSONObject(i);UUID.fromString(row.getString("id"));UUID.fromString(row.getString("logicalId"));
                    LocalTime.parse(row.getString("time"));if(row.getString("name").isEmpty())throw new JSONException("Refeicao invalida");
                }
            } else {
                if(!Sessao.getUsuarioId().toString().equals(result.getString("nutritionistId")))throw new JSONException("Conta invalida");
                JSONArray notices=result.getJSONArray("notices");
                for(int i=0;i<notices.length();i++) {
                    JSONObject row=notices.getJSONObject(i);UUID.fromString(row.getString("id"));UUID.fromString(row.getString("followUpId"));
                    UUID.fromString(row.getString("patientId"));Instant.parse(row.getString("acceptedAt"));
                    if(row.getString("patientName").isEmpty())throw new JSONException("Paciente invalido");
                }
            }
            JSONArray acknowledged=new JSONArray();
            synchronized(lock) {
                if(!matches(owner,token) || store.version(owner)!=version)return;
                if(!store.dirty(owner))store.accept(owner,version,result.getBoolean("enabled"));
                if(patient)put("snapshot",result);
                error="";put("syncedAt",System.currentTimeMillis());store.save(state);reconcileLocked();
                if(!patient) {
                    JSONArray notices=result.getJSONArray("notices");
                    for(int i=0;i<notices.length();i++) {
                        JSONObject notice=notices.getJSONObject(i);String id=notice.getString("id");
                        if(!store.enabled(owner)) { acknowledged.put(id);continue; }
                        if(!scheduler.acceptancePermitted())continue;
                        if(store.acceptanceDelivered(owner,id)) { acknowledged.put(id);continue; }
                        if(store.claimAcceptance(owner,id))try {
                            scheduler.postAcceptance(owner,id,notice.getString("patientName"),Instant.parse(notice.getString("acceptedAt")).toEpochMilli());
                            acknowledged.put(id);
                        } catch(SecurityException denied) { store.releaseAcceptance(owner,id); }
                    }
                }
            }
            if(acknowledged.length()>0)api.request("/api/v1/me/invitation-acceptances/acknowledgements","POST",token,
                    new JSONObject().put("ids",acknowledged));
        } catch(MealReminderApi.Failure failure) {
            synchronized(lock) {
                if(!matches(owner,token))return;
                error="Não foi possível atualizar as notificações no servidor.";
                if(failure.status==401 || failure.status==403) {
                    state=new JSONObject();put("owner",owner);store.save(state);scheduler.cancelAlarm();scheduler.clearNotifications();
                    main.post(()->{if(matches(owner,token))Sessao.sair();});
                }
            }
        } catch(Exception unavailable) {
            synchronized(lock){if(matches(owner,token)){error=patient?"Sem conexão: os lembretes usam o último plano sincronizado.":
                    "Sem conexão: os avisos de aceite serão consultados quando o servidor estiver disponível.";reconcileLocked();}}
        }
    }
    void alarm(String expectedOwner,long due,Runnable finished) {
        alarms.execute(()->{
            try {
                synchronized(lock){if(!expectedOwnerEquals(expectedOwner))return;if(state.optLong("nextAt")==due){put("nextAt",0L);store.save(state);}}
                // Somente uma consulta curta: prefere cancelar um aviso antigo quando a mudanca ja esta disponivel.
                synchronize(false);
                synchronized(lock) {
                    if(!expectedOwnerEquals(expectedOwner))return;
                    Instant now=Instant.now();LocalDate day=Instant.ofEpochMilli(due).atZone(MealSchedule.ZONE).toLocalDate();
                    for(MealSchedule.Meal meal:MealSchedule.due(mealsLocked(),due,now)) {
                        if(store.claim(expectedOwner,meal.logicalId,day))try{scheduler.post(expectedOwner,meal,day,due);}catch(SecurityException denied){/* Permissao pode ser revogada durante o disparo. */}
                    }
                    reconcileLocked();
                }
                notifyObservers();
            } finally { finished.run(); }
        });
    }
    private boolean expectedOwnerEquals(String expected) {
        return expected!=null && expected.equals(owner()) && expected.equals(state.optString("owner"))
                &&patient()&&store.enabled(expected)&&scheduler.permitted();
    }
    // Estado de diagnostico sem token nem dados de outros pacientes.
    public long nextAt() { synchronized(lock){return state.optLong("nextAt");} }
    public long syncedAt() { synchronized(lock){return state.optLong("syncedAt");} }
    public int mealCount() { synchronized(lock){return mealsLocked().size();} }
}
