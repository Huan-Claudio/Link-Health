package br.edu.pucgoias.app;

import static org.junit.Assert.*;
import android.app.NotificationManager;
import android.app.job.JobScheduler;
import android.content.*;
import android.os.*;
import android.service.notification.StatusBarNotification;
import android.widget.CompoundButton;
import androidx.test.core.app.ActivityScenario;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;
import br.edu.pucgoias.app.data.*;
import br.edu.pucgoias.app.data.remote.AccountSession;
import br.edu.pucgoias.app.reminders.*;
import br.edu.pucgoias.app.ui.comum.ConfiguracoesActivity;
import java.time.*;
import java.util.concurrent.*;
import java.util.function.BooleanSupplier;
import org.json.*;
import org.junit.*;
import org.junit.runner.RunWith;

/** API e Android reais, com contas inéditas em banco exclusivo. Execução opt-in. */
@RunWith(AndroidJUnit4.class)
public class MealReminderIntegrationTest {
    private Context context;
    private MealReminders reminders;
    private String arg(String key) { return InstrumentationRegistry.getArguments().getString(key, ""); }
    @Before public void prepare() {
        Assume.assumeTrue("true".equals(arg("mealReminderTests")));
        context=InstrumentationRegistry.getInstrumentation().getTargetContext();
        reminders=MealReminders.get(context);
        if(Build.VERSION.SDK_INT>=33 && !"blocked".equals(arg("reminderPhase"))) InstrumentationRegistry.getInstrumentation().getUiAutomation()
                .grantRuntimePermission(context.getPackageName(),android.Manifest.permission.POST_NOTIFICATIONS);
        if(Build.VERSION.SDK_INT>=37) InstrumentationRegistry.getInstrumentation().getUiAutomation()
                .grantRuntimePermission(context.getPackageName(),"android.permission.ACCESS_LOCAL_NETWORK");
        if(arg("reminderPhase").isEmpty() || "prepare".equals(arg("reminderPhase"))) logout();
    }
    @After public void cleanup() {
        if(context!=null && !"true".equals(arg("keepReminderSession"))) logout();
    }
    private void logout() { InstrumentationRegistry.getInstrumentation().runOnMainSync(Sessao::sair); }
    private void enter(AccountSession session) { IntegrationTestSupport.enter(session); }
    private String http(String method,String path,JSONObject body,AccountSession session) throws Exception {
        return IntegrationTestSupport.http(method,path,body,session);
    }
    private void waitFor(BooleanSupplier ready) {
        long limit=SystemClock.uptimeMillis()+15000;
        do { if(ready.getAsBoolean())return; SystemClock.sleep(100); } while(SystemClock.uptimeMillis()<limit);
        fail("O estado dos lembretes não convergiu em 15 segundos: "+reminders.lastError());
    }
    private void refresh() throws Exception {
        CountDownLatch complete=new CountDownLatch(1);reminders.refresh(true,complete::countDown);
        assertTrue(complete.await(15,TimeUnit.SECONDS));
        assertEquals("",reminders.lastError());
    }
    private String link(AccountSession n,AccountSession p) throws Exception {
        String id=new JSONObject(http("POST","/api/v1/follow-ups",new JSONObject()
                .put("nutritionistId",n.getId()).put("patientId",p.getId()),n)).getString("id");
        http("POST","/api/v1/follow-ups/"+id+"/response",new JSONObject().put("patientId",p.getId()).put("accept",true),p);
        return id;
    }
    private JSONObject save(JSONObject plan,JSONObject meal,String name,LocalTime time,AccountSession n) throws Exception {
        JSONObject body=new JSONObject().put("name",name).put("time",time.toString())
                .put("items",new JSONArray().put(new JSONObject().put("description","Alimento do teste")));
        if(meal!=null)body.put("mealId",meal.getString("id"));
        return new JSONObject(http("POST","/api/v1/meal-plans/"+plan.getString("id")+"/save-meal",body,n));
    }
    private JSONObject plan(AccountSession p,AccountSession n,LocalTime time) throws Exception {
        JSONObject draft=new JSONObject(http("POST","/api/v1/follow-ups/"+link(n,p)+"/meal-plans",null,n));
        return save(draft,null,"Refeição de teste",time,n);
    }
    private JSONObject copy(JSONObject plan,AccountSession n) throws Exception {
        return new JSONObject(http("POST","/api/v1/meal-plans/"+plan.getString("id")+"/copy",null,n));
    }
    private void choose(boolean enabled) {
        InstrumentationRegistry.getInstrumentation().runOnMainSync(()->reminders.choose(enabled));
    }
    private void serverPreference(AccountSession session,boolean enabled) throws Exception {
        long until=SystemClock.uptimeMillis()+15000;
        do {
            if(new JSONObject(http("GET","/api/v1/me/notification-preferences",null,session)).getBoolean("enabled")==enabled)return;
            SystemClock.sleep(100);
        } while(SystemClock.uptimeMillis()<until);
        fail("Preferência não persistida no servidor.");
    }
    private void toggle(ActivityScenario<ConfiguracoesActivity> screen,boolean enabled) {
        screen.onActivity(a -> ((CompoundButton)a.findViewById(R.id.opcaoNotificacoes)
                .findViewById(R.id.switchOpcao)).setChecked(enabled));
    }
    private StatusBarNotification[] notifications() {
        // O Android pode acrescentar um resumo automático do grupo; ele não é outra refeição.
        return java.util.Arrays.stream(context.getSystemService(NotificationManager.class).getActiveNotifications())
                .filter(n->n.getTag()!=null && n.getTag().startsWith("meal:")
                        && "meal_reminders".equals(n.getNotification().getChannelId())).toArray(StatusBarNotification[]::new);
    }
    private long expected(LocalTime time) {
        return MealSchedule.next(new MealSchedule.Meal("unused","unused",time),Instant.now());
    }
    @Test public void preferenciaDoPacientePersistePelaTelaECancelaAlarme() throws Exception {
        Assume.assumeTrue(arg("reminderPhase").isEmpty());
        AccountSession p=IntegrationTestSupport.patient(),n=IntegrationTestSupport.nutritionist();
        LocalTime time=LocalTime.now(MealSchedule.ZONE).plusMinutes(35).withNano(0);plan(p,n,time);enter(p);
        refresh();waitFor(()->reminders.mealCount()==1 && reminders.nextAt()==expected(time));
        try(ActivityScenario<ConfiguracoesActivity> screen=ActivityScenario.launch(ConfiguracoesActivity.class)) {
            toggle(screen,false);serverPreference(p,false);
            assertFalse(reminders.enabled());assertEquals(0,reminders.nextAt());assertEquals(0,notifications().length);
            screen.recreate();screen.onActivity(a -> assertFalse(((CompoundButton)a.findViewById(R.id.opcaoNotificacoes).findViewById(R.id.switchOpcao)).isChecked()));
            toggle(screen,true);serverPreference(p,true);waitFor(()->reminders.nextAt()==expected(time));
            toggle(screen,false);toggle(screen,true);toggle(screen,false);serverPreference(p,false);
            refresh();assertFalse(reminders.enabled());assertEquals(0,reminders.nextAt());
        }
        logout();enter(p);refresh();assertFalse(reminders.enabled());assertEquals(0,reminders.nextAt());
        choose(true);serverPreference(p,true);refresh();waitFor(()->reminders.nextAt()==expected(time));
    }
    @Test public void nutricionistaSalvaPreferenciaSemCriarLembretes() throws Exception {
        Assume.assumeTrue(arg("reminderPhase").isEmpty());
        AccountSession n=IntegrationTestSupport.nutritionist();enter(n);refresh();
        try(ActivityScenario<ConfiguracoesActivity> screen=ActivityScenario.launch(ConfiguracoesActivity.class)) {
            toggle(screen,false);serverPreference(n,false);screen.recreate();
            screen.onActivity(a -> assertFalse(((CompoundButton)a.findViewById(R.id.opcaoNotificacoes).findViewById(R.id.switchOpcao)).isChecked()));
            toggle(screen,true);serverPreference(n,true);refresh();
            assertEquals(0,reminders.nextAt());assertEquals(0,notifications().length);
            assertNotNull(context.getSystemService(JobScheduler.class).getPendingJob(MealReminders.JOB_ID));
        }
    }
    @Test public void planoAtualizadoCancelaHorarioAntigoEIsolaOutroPaciente() throws Exception {
        Assume.assumeTrue(arg("reminderPhase").isEmpty());
        AccountSession p=IntegrationTestSupport.patient(),p2=IntegrationTestSupport.patient(),n=IntegrationTestSupport.nutritionist();
        LocalTime time=LocalTime.now(MealSchedule.ZONE).plusMinutes(40).withNano(0);
        JSONObject plan=plan(p,n,time);enter(p);refresh();waitFor(()->reminders.nextAt()==expected(time));
        JSONObject draft=copy(plan,n);LocalTime changed=time.plusMinutes(20);
        plan=save(draft,draft.getJSONArray("meals").getJSONObject(0),"Horário alterado",changed,n);
        refresh();assertEquals(expected(changed),reminders.nextAt());
        draft=copy(plan,n);plan=save(draft,null,"Refeição incluída",time,n);
        refresh();assertEquals(2,reminders.mealCount());assertEquals(expected(time),reminders.nextAt());
        JobScheduler jobs=context.getSystemService(JobScheduler.class);
        assertEquals(1,jobs.getAllPendingJobs().stream().filter(j->j.getId()==MealReminders.JOB_ID).count());
        for(JSONObject meal:new JSONObject[]{plan.getJSONArray("meals").getJSONObject(0),plan.getJSONArray("meals").getJSONObject(1)}) {
            draft=copy(plan,n);JSONArray rows=draft.getJSONArray("meals");JSONObject found=null;
            for(int i=0;i<rows.length();i++)if(rows.getJSONObject(i).getString("logicalId").equals(meal.getString("logicalId")))found=rows.getJSONObject(i);
            assertNotNull(found);plan=new JSONObject(http("DELETE","/api/v1/meal-plans/"+draft.getString("id")+"/meals/"
                    +found.getString("id")+"?publish=true",null,n));
        }
        refresh();assertEquals(0,reminders.mealCount());assertEquals(0,reminders.nextAt());
        save(copy(plan,n),null,"Refeição de teste",time,n);refresh();waitFor(()->reminders.mealCount()==1);
        String previous=ReminderStore.scope(p.getId());enter(p2);refresh();assertEquals(0,reminders.mealCount());assertEquals(0,reminders.nextAt());
        context.sendBroadcast(new Intent(context,MealReminderReceiver.class).putExtra("owner",previous).putExtra("due",System.currentTimeMillis()));
        SystemClock.sleep(700);assertEquals(0,notifications().length);
        assertFalse(context.getSharedPreferences("link_health_meal_reminders",Context.MODE_PRIVATE).getAll().toString().contains("Refeição de teste"));
        logout();assertEquals(0,reminders.nextAt());assertNull(jobs.getPendingJob(MealReminders.JOB_ID));
    }
    @Test public void permissaoDeAlarmeNegadaUsaAgendamentoDisponivel() throws Exception {
        Assume.assumeTrue("inexact".equals(arg("reminderPhase")));
        assertFalse(reminders.exactPermitted());AccountSession p=IntegrationTestSupport.patient(),n=IntegrationTestSupport.nutritionist();
        plan(p,n,LocalTime.now(MealSchedule.ZONE).plusMinutes(25).withNano(0));enter(p);refresh();
        waitFor(()->reminders.nextAt()>System.currentTimeMillis());assertTrue(reminders.notificationsPermitted());
    }
    @Test public void notificacoesBloqueadasNoAndroidNaoAgendamAvisos() throws Exception {
        Assume.assumeTrue("blocked".equals(arg("reminderPhase")));
        assertFalse(reminders.notificationsPermitted());AccountSession p=IntegrationTestSupport.patient(),n=IntegrationTestSupport.nutritionist();
        plan(p,n,LocalTime.now(MealSchedule.ZONE).plusMinutes(25).withNano(0));enter(p);refresh();
        assertTrue(reminders.enabled());assertEquals(1,reminders.mealCount());assertEquals(0,reminders.nextAt());
        choose(false);choose(true);refresh();assertEquals(0,reminders.nextAt());assertEquals(0,notifications().length);
    }
    @Test public void preferenciaDesativadaSobreviveAoEncerramentoDoProcesso() throws Exception {
        Assume.assumeTrue("disabledPrepare".equals(arg("reminderPhase"))||"disabledReopen".equals(arg("reminderPhase")));
        if("disabledPrepare".equals(arg("reminderPhase"))) {
            AccountSession p=IntegrationTestSupport.patient(),n=IntegrationTestSupport.nutritionist();
            plan(p,n,LocalTime.now(MealSchedule.ZONE).plusMinutes(30).withNano(0));enter(p);refresh();
            choose(false);serverPreference(p,false);refresh();assertEquals(0,reminders.nextAt());
        } else {
            assertTrue(Sessao.temSessaoRemota());assertFalse(reminders.enabled());assertEquals(0,reminders.nextAt());
            refresh();assertFalse(reminders.enabled());assertEquals(0,reminders.nextAt());assertEquals(0,notifications().length);
            assertFalse(new br.edu.pucgoias.app.data.remote.MealReminderApi().request("/api/v1/me/notification-preferences",
                    "GET",Sessao.getAccessToken(),null).getBoolean("enabled"));
        }
    }
    @Test public void desativacaoSemRedeFicaPendenteESincronizaNaReconexao() throws Exception {
        String phase=arg("reminderPhase");
        Assume.assumeTrue(phase.startsWith("offline"));
        if("offlinePrepare".equals(phase)) {
            AccountSession p=IntegrationTestSupport.patient(),n=IntegrationTestSupport.nutritionist();
            plan(p,n,LocalTime.now(MealSchedule.ZONE).plusMinutes(30).withNano(0));enter(p);refresh();
            waitFor(()->reminders.mealCount()==1 && reminders.nextAt()>System.currentTimeMillis());
        } else if("offlineVerify".equals(phase)) {
            assertTrue(Sessao.temSessaoRemota());assertTrue(reminders.enabled());assertEquals(1,reminders.mealCount());
            waitFor(()->!reminders.lastError().isEmpty());assertTrue(reminders.nextAt()>System.currentTimeMillis());
            choose(false);assertFalse(reminders.enabled());assertEquals(0,reminders.nextAt());
            assertTrue(new ReminderStore(context).dirty(ReminderStore.scope(Sessao.getUsuarioId())));
        } else if("offlineReconnect".equals(phase)) {
            assertTrue(Sessao.temSessaoRemota());assertFalse(reminders.enabled());assertEquals(0,reminders.nextAt());
            refresh();waitFor(()->!new ReminderStore(context).dirty(ReminderStore.scope(Sessao.getUsuarioId())));
            assertFalse(new br.edu.pucgoias.app.data.remote.MealReminderApi().request("/api/v1/me/notification-preferences",
                    "GET",Sessao.getAccessToken(),null).getBoolean("enabled"));
            choose(true);refresh();waitFor(()->reminders.nextAt()>System.currentTimeMillis());
        } else fail("Fase offline não reconhecida.");
    }
    @Test public void preparaDisparoDoAndroidParaExecucaoComProcessoEncerrado() throws Exception {
        Assume.assumeTrue("prepare".equals(arg("reminderPhase")));
        assertTrue(reminders.exactPermitted());AccountSession p=IntegrationTestSupport.patient(),n=IntegrationTestSupport.nutritionist();
        LocalTime time=LocalTime.now(MealSchedule.ZONE).plusSeconds(45).withNano(0);
        JSONObject plan=plan(p,n,time);plan=save(copy(plan,n),null,"Refeição simultânea",time,n);
        enter(p);refresh();waitFor(()->reminders.mealCount()==2 && reminders.nextAt()>System.currentTimeMillis());
        long due=reminders.nextAt();
        context.getSharedPreferences("reminder_test_probe",Context.MODE_PRIVATE).edit().putLong("due",due)
                .putString("owner",ReminderStore.scope(p.getId())).putString("name","Refeição de teste").commit();
        assertTrue(context.getSystemService(android.app.AlarmManager.class).getNextAlarmClock()==null);
        assertEquals(0,notifications().length);
        // O script externo encerra somente o processo em segundo plano, sem force-stop.
    }
    @Test public void verificaDisparoDoAndroidEDuplicidadeAposReabrirProcesso() throws Exception {
        Assume.assumeTrue("verify".equals(arg("reminderPhase")));
        SharedPreferences probe=context.getSharedPreferences("reminder_test_probe",Context.MODE_PRIVATE);
        long due=probe.getLong("due",0);String owner=probe.getString("owner","");
        assertTrue(due>0);assertTrue(Sessao.temSessaoRemota());assertTrue(reminders.enabled());
        ReminderStore store=new ReminderStore(context);JSONArray meals=store.load().getJSONObject("snapshot").getJSONArray("meals");
        assertEquals(2,meals.length());LocalDate day=Instant.ofEpochMilli(due).atZone(MealSchedule.ZONE).toLocalDate();
        for(int i=0;i<meals.length();i++)assertTrue(store.delivered(owner,meals.getJSONObject(i).getString("logicalId"),day));
        waitFor(()->notifications().length==2);
        StatusBarNotification[] before=notifications();assertEquals(2,before.length);
        java.util.Set<Long> posted=new java.util.HashSet<>();
        for(StatusBarNotification notification:before) {
            assertEquals("meal_reminders",notification.getNotification().getChannelId());
            assertTrue(notification.getTag().startsWith("meal:"+owner+":"));
            assertTrue("Disparo deve ser posterior ao horário da refeição",notification.getPostTime()>=due);
            assertTrue("Alarme exato atrasou excessivamente",notification.getPostTime()-due<15000);posted.add(notification.getPostTime());
        }
        context.sendBroadcast(new Intent(context,MealReminderReceiver.class).putExtra("owner",owner).putExtra("due",due));
        SystemClock.sleep(1500);StatusBarNotification[] after=notifications();assertEquals(before.length,after.length);
        for(StatusBarNotification notification:after)assertTrue(posted.contains(notification.getPostTime()));
        choose(false);waitFor(()->notifications().length==0);assertEquals(0,reminders.nextAt());
        refresh();choose(true);refresh();waitFor(()->reminders.nextAt()>due+TimeUnit.HOURS.toMillis(20));
    }
}
