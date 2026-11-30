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
import br.edu.pucgoias.app.reminders.MealReminders;
import br.edu.pucgoias.app.ui.comum.ConfiguracoesActivity;
import java.util.concurrent.*;
import java.util.function.BooleanSupplier;
import org.json.*;
import org.junit.*;
import org.junit.runner.RunWith;

/** Aceites reais e notificações nativas, somente em execução opt-in com banco exclusivo. */
@RunWith(AndroidJUnit4.class)
public class InvitationAcceptanceNotificationTest {
    private Context context;
    private MealReminders reminders;
    private String arg(String name) { return InstrumentationRegistry.getArguments().getString(name,""); }
    @Before public void prepare() {
        Assume.assumeTrue("true".equals(arg("acceptanceNotificationTests")));
        context=InstrumentationRegistry.getInstrumentation().getTargetContext();reminders=MealReminders.get(context);
        if(Build.VERSION.SDK_INT>=33 && !"blocked".equals(arg("acceptancePhase"))) InstrumentationRegistry.getInstrumentation().getUiAutomation()
                .grantRuntimePermission(context.getPackageName(),android.Manifest.permission.POST_NOTIFICATIONS);
        if(Build.VERSION.SDK_INT>=37) InstrumentationRegistry.getInstrumentation().getUiAutomation()
                .grantRuntimePermission(context.getPackageName(),"android.permission.ACCESS_LOCAL_NETWORK");
        if(arg("acceptancePhase").isEmpty()||"prepare".equals(arg("acceptancePhase"))) logout();
    }
    @After public void cleanup() { if(context!=null && !"true".equals(arg("keepAcceptanceSession")))logout(); }
    private void logout() { InstrumentationRegistry.getInstrumentation().runOnMainSync(Sessao::sair); }
    private void enter(AccountSession user) { IntegrationTestSupport.enter(user); }
    private String http(String method,String path,JSONObject body,AccountSession user) throws Exception { return IntegrationTestSupport.http(method,path,body,user); }
    private void refresh() throws Exception {
        CountDownLatch done=new CountDownLatch(1);reminders.refresh(true,done::countDown);
        assertTrue(done.await(15,TimeUnit.SECONDS));assertEquals("",reminders.lastError());
    }
    private void waitFor(BooleanSupplier ready) {
        long limit=SystemClock.uptimeMillis()+15000;
        do { if(ready.getAsBoolean())return;SystemClock.sleep(100); } while(SystemClock.uptimeMillis()<limit);
        fail("Os avisos de aceite não convergiram: "+reminders.lastError());
    }
    private String invite(AccountSession n,AccountSession p) throws Exception {
        return new JSONObject(http("POST","/api/v1/follow-ups",new JSONObject().put("nutritionistId",n.getId()).put("patientId",p.getId()),n)).getString("id");
    }
    private void respond(String id,AccountSession p,boolean accept) throws Exception {
        http("POST","/api/v1/follow-ups/"+id+"/response",new JSONObject().put("patientId",p.getId()).put("accept",accept),p);
    }
    private JSONArray inbox(AccountSession n) throws Exception { return new JSONObject(http("GET","/api/v1/me/invitation-acceptances",null,n)).getJSONArray("notices"); }
    private StatusBarNotification[] notices() {
        return java.util.Arrays.stream(context.getSystemService(NotificationManager.class).getActiveNotifications())
                .filter(n->n.getTag()!=null&&n.getTag().startsWith("acceptance:")&&"invitation_acceptances".equals(n.getNotification().getChannelId()))
                .toArray(StatusBarNotification[]::new);
    }
    private void choose(boolean value) { InstrumentationRegistry.getInstrumentation().runOnMainSync(()->reminders.choose(value)); }
    @Test public void aceitaUmaVezSemAvisarPendenciaOuRecusa() throws Exception {
        Assume.assumeTrue(arg("acceptancePhase").isEmpty());
        AccountSession n=IntegrationTestSupport.nutritionist(),p=IntegrationTestSupport.patient();enter(n);refresh();
        String id=invite(n,p);refresh();assertEquals(0,notices().length);
        respond(id,p,false);refresh();assertEquals(0,notices().length);
        id=invite(n,p);respond(id,p,true);refresh();waitFor(()->notices().length==1);
        StatusBarNotification notice=notices()[0];long posted=notice.getPostTime();
        assertEquals("Convite aceito",notice.getNotification().extras.getCharSequence("android.title").toString());
        assertTrue(notice.getNotification().extras.getCharSequence("android.text").toString().contains(p.getNome()));
        assertTrue(notice.getTag().startsWith("acceptance:"+ReminderStore.scope(n.getId())+":"));
        refresh();refresh();assertEquals(1,notices().length);assertEquals(posted,notices()[0].getPostTime());assertEquals(0,inbox(n).length());
        assertEquals(0,reminders.nextAt());assertEquals(0,reminders.mealCount());
        logout();assertEquals(0,notices().length);enter(n);refresh();assertEquals(0,notices().length);
    }
    @Test public void perfilControlaAvisosSemPedirAlarmeExato() throws Exception {
        Assume.assumeTrue(arg("acceptancePhase").isEmpty());
        AccountSession n=IntegrationTestSupport.nutritionist(),p=IntegrationTestSupport.patient(),p2=IntegrationTestSupport.patient();enter(n);refresh();
        try(ActivityScenario<ConfiguracoesActivity> screen=ActivityScenario.launch(ConfiguracoesActivity.class)) {
            screen.onActivity(a->((CompoundButton)a.findViewById(R.id.opcaoNotificacoes).findViewById(R.id.switchOpcao)).setChecked(false));refresh();
            respond(invite(n,p),p,true);refresh();assertEquals(0,notices().length);assertEquals(0,inbox(n).length());
            screen.recreate();screen.onActivity(a->assertFalse(((CompoundButton)a.findViewById(R.id.opcaoNotificacoes).findViewById(R.id.switchOpcao)).isChecked()));
            screen.onActivity(a->((CompoundButton)a.findViewById(R.id.opcaoNotificacoes).findViewById(R.id.switchOpcao)).setChecked(true));refresh();
            android.view.accessibility.AccessibilityNodeInfo root=InstrumentationRegistry.getInstrumentation().getUiAutomation().getRootInActiveWindow();
            assertNotNull(root);assertTrue(root.findAccessibilityNodeInfosByText("Lembretes no horário das refeições").isEmpty());
            respond(invite(n,p2),p2,true);refresh();waitFor(()->notices().length==1);
            assertEquals(0,reminders.nextAt());assertNotNull(context.getSystemService(JobScheduler.class).getPendingJob(MealReminders.JOB_ID));
            screen.onActivity(a->((CompoundButton)a.findViewById(R.id.opcaoNotificacoes).findViewById(R.id.switchOpcao)).setChecked(false));refresh();assertEquals(0,notices().length);
        }
    }
    @Test public void trocaDeContaCancelaAvisoEIsolaOutrosPerfis() throws Exception {
        Assume.assumeTrue(arg("acceptancePhase").isEmpty());
        AccountSession n=IntegrationTestSupport.nutritionist(),n2=IntegrationTestSupport.nutritionist(),p=IntegrationTestSupport.patient(),p2=IntegrationTestSupport.patient();
        respond(invite(n,p),p,true);respond(invite(n2,p2),p2,true);
        enter(n);refresh();waitFor(()->notices().length==1);assertTrue(notices()[0].getTag().contains(ReminderStore.scope(n.getId())));
        enter(n2);refresh();waitFor(()->notices().length==1);assertTrue(notices()[0].getTag().contains(ReminderStore.scope(n2.getId())));
        enter(p);refresh();assertEquals(0,notices().length);assertEquals(0,reminders.nextAt());
    }
    @Test public void aplicativoAbertoConsultaAceiteSemTrocarDeTela() throws Exception {
        Assume.assumeTrue("foreground".equals(arg("acceptancePhase")));
        AccountSession n=IntegrationTestSupport.nutritionist(),p=IntegrationTestSupport.patient();enter(n);refresh();
        try(ActivityScenario<br.edu.pucgoias.app.ui.nutricionista.HomeNutricionistaActivity> screen=ActivityScenario.launch(
                br.edu.pucgoias.app.ui.nutricionista.HomeNutricionistaActivity.class)) {
            SystemClock.sleep(500);respond(invite(n,p),p,true);
            long limit=SystemClock.uptimeMillis()+40000;
            while(notices().length==0 && SystemClock.uptimeMillis()<limit)SystemClock.sleep(100);
            assertEquals("O aceite deve ser consultado pela tela ativa, sem refresh manual",1,notices().length);
        }
    }
    @Test public void permissaoBloqueadaMantemAvisoPendente() throws Exception {
        Assume.assumeTrue("blocked".equals(arg("acceptancePhase")));
        AccountSession n=IntegrationTestSupport.nutritionist(),p=IntegrationTestSupport.patient();enter(n);refresh();
        respond(invite(n,p),p,true);refresh();assertFalse(reminders.notificationsPermitted());assertEquals(0,notices().length);
        assertEquals(1,inbox(n).length());probe(inbox(n).getJSONObject(0),n);
    }
    @Test public void preparaAceitePendenteParaSincronizarComAplicativoFechado() throws Exception {
        Assume.assumeTrue("prepare".equals(arg("acceptancePhase")));
        AccountSession n=IntegrationTestSupport.nutritionist(),p=IntegrationTestSupport.patient();enter(n);refresh();
        SystemClock.sleep(500); // Aguarda a consulta inicial que pode ter sido agrupada pelo coordenador.
        respond(invite(n,p),p,true);JSONArray pending=inbox(n);assertEquals(1,pending.length());probe(pending.getJSONObject(0),n);
        assertEquals(0,notices().length);assertNotNull(context.getSystemService(JobScheduler.class).getPendingJob(MealReminders.JOB_ID));
    }
    private void probe(JSONObject row,AccountSession n) throws Exception {
        context.getSharedPreferences("acceptance_test_probe",Context.MODE_PRIVATE).edit().putString("owner",ReminderStore.scope(n.getId()))
                .putString("id",row.getString("id")).putString("name",row.getString("patientName")).commit();
    }
    @Test public void verificaAvisoDoJobAposReabrirSemDuplicar() throws Exception {
        Assume.assumeTrue("verify".equals(arg("acceptancePhase")));
        assertTrue(Sessao.temSessaoRemota());waitFor(()->notices().length==1);
        SharedPreferences probe=context.getSharedPreferences("acceptance_test_probe",Context.MODE_PRIVATE);
        assertEquals("acceptance:"+probe.getString("owner","")+":"+probe.getString("id",""),notices()[0].getTag());
        assertTrue(new ReminderStore(context).acceptanceDelivered(probe.getString("owner",""),probe.getString("id","")));
        long posted=notices()[0].getPostTime();refresh();refresh();assertEquals(posted,notices()[0].getPostTime());assertEquals(1,notices().length);
        assertEquals(0,reminders.nextAt());choose(false);refresh();assertEquals(0,notices().length);
    }
}
