package br.edu.pucgoias.app;

import static androidx.test.espresso.Espresso.onView;
import static androidx.test.espresso.action.ViewActions.*;
import static androidx.test.espresso.assertion.ViewAssertions.*;
import static androidx.test.espresso.matcher.RootMatchers.isDialog;
import static androidx.test.espresso.matcher.ViewMatchers.*;
import static org.hamcrest.Matchers.*;
import static org.junit.Assert.*;
import android.app.*;
import android.content.*;
import android.graphics.*;
import android.graphics.drawable.BitmapDrawable;
import android.net.Uri;
import android.os.Build;
import android.os.SystemClock;
import android.provider.MediaStore;
import android.view.View;
import android.widget.*;
import androidx.core.content.FileProvider;
import androidx.lifecycle.ViewModelProvider;
import androidx.test.core.app.ActivityScenario;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;
import br.edu.pucgoias.app.data.Sessao;
import br.edu.pucgoias.app.data.remote.AccountSession;
import br.edu.pucgoias.app.ui.comum.*;
import br.edu.pucgoias.app.util.PatientNavigation;
import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import org.json.*;
import org.junit.*;
import org.junit.runner.RunWith;

/** Imagens sinteticas distinguem as quatro posicoes; nenhuma foto pessoal e usada nos testes. */
@RunWith(AndroidJUnit4.class)
public class EvolutionFourViewsIntegrationTest {
    private static final int[] COLORS={Color.RED,Color.BLUE,Color.GREEN,Color.YELLOW};
    private static final int[] CELLS={R.id.fotoFrente,R.id.fotoCostas,R.id.fotoLadoDireito,R.id.fotoLadoEsquerdo};
    private static final String[] NAMES={"Vista frontal","Vista posterior","Vista lateral direita","Vista lateral esquerda"};
    private static final String[] PARTS={"front","back","rightSide","leftSide"};
    private String arg(String key) { return InstrumentationRegistry.getArguments().getString(key,""); }
    @Before public void setup() {
        Assume.assumeTrue("true".equals(arg("fourPhotoTests")));
        if(!"reopen".equals(arg("fourPhotoPhase")))
            InstrumentationRegistry.getInstrumentation().runOnMainSync(Sessao::sair);
        if(Build.VERSION.SDK_INT>=37) InstrumentationRegistry.getInstrumentation().getUiAutomation()
                .grantRuntimePermission("br.edu.pucgoias.app","android.permission.ACCESS_LOCAL_NETWORK");
    }
    @After public void cleanup() {
        if(!"true".equals(arg("keepFourPhotoSession")))
            InstrumentationRegistry.getInstrumentation().runOnMainSync(Sessao::sair);
    }
    private AccountSession patient() throws Exception {
        AccountSession p=IntegrationTestSupport.patient();IntegrationTestSupport.enter(p);return p;
    }
    private String route(AccountSession p) { return "/api/v1/patients/"+p.getId()+"/evolution-assessments"; }
    private JSONArray records(AccountSession p) throws Exception {
        return new JSONArray(IntegrationTestSupport.http("GET",route(p),null,p));
    }
    private JSONArray awaitCount(AccountSession p,int count) throws Exception {
        long end=SystemClock.uptimeMillis()+15000;
        while(SystemClock.uptimeMillis()<end) {
            JSONArray value=records(p);if(value.length()==count)return value;SystemClock.sleep(100);
        }
        throw new AssertionError("Quantidade de avaliacoes nao foi confirmada: "+count);
    }
    private byte[] jpeg(int color) throws Exception {
        Bitmap bitmap=Bitmap.createBitmap(96,128,Bitmap.Config.ARGB_8888);bitmap.eraseColor(color);
        try(ByteArrayOutputStream out=new ByteArrayOutputStream()) {
            bitmap.compress(Bitmap.CompressFormat.JPEG,90,out);return out.toByteArray();
        } finally { bitmap.recycle(); }
    }
    private Uri fixture(Context context,int color) throws Exception {
        File dir=new File(context.getCacheDir(),"evolution-camera");
        assertTrue(dir.exists()||dir.mkdirs());
        File file=new File(dir,"fixture-"+UUID.randomUUID()+".jpg");
        try(FileOutputStream out=new FileOutputStream(file)){out.write(jpeg(color));}
        return FileProvider.getUriForFile(context,"br.edu.pucgoias.app.evolution-files",file);
    }
    private Instrumentation.ActivityMonitor mediaResult(Context context,Uri image,boolean cancel) {
        return new Instrumentation.ActivityMonitor() {
            @Override public Instrumentation.ActivityResult onStartActivity(Intent intent) {
                if(Intent.ACTION_OPEN_DOCUMENT.equals(intent.getAction()))
                    return new Instrumentation.ActivityResult(cancel?Activity.RESULT_CANCELED:Activity.RESULT_OK,
                            new Intent().setData(image));
                if(MediaStore.ACTION_IMAGE_CAPTURE.equals(intent.getAction())) {
                    if(!cancel) try {
                        Uri target=intent.getParcelableExtra(MediaStore.EXTRA_OUTPUT);
                        try(InputStream in=context.getContentResolver().openInputStream(image);
                                OutputStream out=context.getContentResolver().openOutputStream(target)) {
                            byte[] buffer=new byte[4096];int n;while((n=in.read(buffer))!=-1)out.write(buffer,0,n);
                        }
                    } catch(Exception e){throw new AssertionError(e);}
                    return new Instrumentation.ActivityResult(cancel?Activity.RESULT_CANCELED:Activity.RESULT_OK,new Intent());
                }
                return null;
            }
        };
    }
    private void selectPhoto(int slot,boolean camera,boolean cancel) throws Exception {
        Context context=InstrumentationRegistry.getInstrumentation().getTargetContext();
        Uri uri=fixture(context,COLORS[slot]);
        var monitor=mediaResult(context,uri,cancel);
        var instrumentation=InstrumentationRegistry.getInstrumentation();
        instrumentation.addMonitor(monitor);
        try {
            onView(withId(CELLS[slot])).perform(scrollTo(),click());
            onView(withText(camera?"Tirar foto":"Escolher da galeria")).inRoot(isDialog()).perform(click());
            IntegrationTestSupport.awaitText(cancel?"0 de 4 fotos adicionadas":(slot+1)+" de 4 fotos adicionadas");
            assertEquals(1,monitor.getHits());
        } finally { instrumentation.removeMonitor(monitor);context.getContentResolver().delete(uri,null,null); }
    }
    private void assertColor(ImageView view,int expected) {
        assertTrue(view.getDrawable() instanceof BitmapDrawable);
        Bitmap bitmap=((BitmapDrawable)view.getDrawable()).getBitmap();
        int actual=bitmap.getPixel(bitmap.getWidth()/2,bitmap.getHeight()/2);
        assertTrue(Math.abs(Color.red(expected)-Color.red(actual))<15);
        assertTrue(Math.abs(Color.green(expected)-Color.green(actual))<15);
        assertTrue(Math.abs(Color.blue(expected)-Color.blue(actual))<15);
    }
    private void awaitImages(ActivityScenario<EvolucaoCorporalActivity> screen,String id,int[] colors) {
        IntegrationTestSupport.await(() -> {
            for(Activity activity:androidx.test.runner.lifecycle.ActivityLifecycleMonitorRegistry.getInstance()
                    .getActivitiesInStage(androidx.test.runner.lifecycle.Stage.RESUMED)) {
                View card=activity.findViewById(android.R.id.content).findViewWithTag("assessment-"+id);
                if(card==null)continue;
                for(int cell:CELLS)if(((ImageView)card.findViewById(cell).findViewById(R.id.ivFoto)).getDrawable()==null)return false;
                return true;
            }
            return false;
        });
        screen.onActivity(a -> {
            View card=a.findViewById(android.R.id.content).findViewWithTag("assessment-"+id);
            for(int i=0;i<4;i++) assertColor(card.findViewById(CELLS[i]).findViewById(R.id.ivFoto),colors[i]);
        });
    }
    private JSONObject upload(AccountSession p,String at,int[] colors,boolean legacy) throws Exception {
        String[] names=legacy?new String[]{"front","side","back"}:PARTS;
        String boundary="EvolutionTest"+UUID.randomUUID().toString().replace("-","");
        ByteArrayOutputStream bytes=new ByteArrayOutputStream();
        JSONObject details=new JSONObject().put("requestId",UUID.randomUUID().toString()).put("weightKg","72.5").put("recordedAt",at);
        bytes.write(("--"+boundary+"\r\nContent-Disposition: form-data; name=\"details\"\r\nContent-Type: application/json\r\n\r\n"+details+"\r\n").getBytes(StandardCharsets.UTF_8));
        for(int i=0;i<names.length;i++) {
            bytes.write(("--"+boundary+"\r\nContent-Disposition: form-data; name=\""+names[i]+"\"; filename=\"test.jpg\"\r\nContent-Type: image/jpeg\r\n\r\n").getBytes(StandardCharsets.UTF_8));
            bytes.write(jpeg(colors[i]));bytes.write("\r\n".getBytes(StandardCharsets.UTF_8));
        }
        bytes.write(("--"+boundary+"--\r\n").getBytes(StandardCharsets.UTF_8));
        HttpURLConnection c=(HttpURLConnection)new URL(BuildConfig.BACKEND_BASE_URL+route(p)).openConnection();
        try {
            c.setRequestMethod("POST");c.setConnectTimeout(10000);c.setReadTimeout(25000);
            c.setRequestProperty("Authorization","Bearer "+p.getAccessToken());c.setRequestProperty("Content-Type","multipart/form-data; boundary="+boundary);
            c.setDoOutput(true);c.setFixedLengthStreamingMode(bytes.size());
            try(OutputStream out=c.getOutputStream()){bytes.writeTo(out);}
            assertEquals(201,c.getResponseCode());
            ByteArrayOutputStream out=new ByteArrayOutputStream();
            try(InputStream in=c.getInputStream()){byte[] buffer=new byte[4096];int n;while((n=in.read(buffer))!=-1)out.write(buffer,0,n);}
            return new JSONObject(out.toString("UTF-8"));
        } finally { c.disconnect(); }
    }
    private Intent history(AccountSession p) {
        return PatientNavigation.intent(InstrumentationRegistry.getInstrumentation().getTargetContext(),
                EvolucaoCorporalActivity.class,p.getId(),p.getNome());
    }
    private void capture(String name) throws Exception {
        if (!"true".equals(arg("captureFourPhotos"))) return;
        Bitmap bitmap=InstrumentationRegistry.getInstrumentation().getUiAutomation().takeScreenshot();
        assertNotNull(bitmap);
        File target=new File(InstrumentationRegistry.getInstrumentation().getTargetContext().getExternalFilesDir(null),name);
        try(FileOutputStream out=new FileOutputStream(target)) { bitmap.compress(Bitmap.CompressFormat.PNG,100,out); }
        finally { bitmap.recycle(); }
    }
    @Test public void quatroVistasSelecionadasSaoSalvasNosEspacosCorretosEAlbumUsaNomesFormais() throws Exception {
        AccountSession p=patient();
        try(ActivityScenario<NovaEvolucaoActivity> screen=ActivityScenario.launch(NovaEvolucaoActivity.class)) {
            IntegrationTestSupport.awaitText("0 de 4 fotos adicionadas");
            selectPhoto(0,false,false);selectPhoto(1,false,false);screen.recreate();
            IntegrationTestSupport.awaitText("2 de 4 fotos adicionadas");
            selectPhoto(2,false,false);
            onView(withId(R.id.assessmentSave)).check(matches(withEffectiveVisibility(Visibility.GONE)));
            selectPhoto(3,true,false);
            onView(withId(R.id.assessmentWeight)).perform(scrollTo(),replaceText("72.5"),closeSoftKeyboard());
            onView(withId(R.id.assessmentSave)).perform(scrollTo(),click());
            awaitCount(p,1);
        }
        JSONObject saved=records(p).getJSONObject(0);assertEquals(4,saved.getJSONArray("photos").length());
        try(ActivityScenario<EvolucaoCorporalActivity> screen=ActivityScenario.launch(history(p))) {
            awaitImages(screen,saved.getString("id"),COLORS);
            onView(withId(R.id.btnVerFotos)).perform(scrollTo());
            capture("etapa5-card.png");
            onView(withId(R.id.btnVerFotos)).perform(click());
            for(int i=0;i<4;i++) {
                onView(withText(NAMES[i])).inRoot(isDialog()).check(matches(isDisplayed()));
                onView(withText((i+1)+" / 4")).inRoot(isDialog()).check(matches(isDisplayed()));
                if(i<3)onView(withContentDescription("Próxima foto")).inRoot(isDialog()).perform(click());
            }
            capture("etapa5-album.png");
            onView(withId(android.R.id.button1)).perform(click());
            onView(withId(R.id.fotoLadoEsquerdo)).perform(scrollTo(),click());
            onView(withText("4 / 4")).inRoot(isDialog()).check(matches(isDisplayed()));
            onView(withText(NAMES[3])).inRoot(isDialog()).check(matches(isDisplayed()));
        }
    }
    @Test public void datasEPacientesContinuamSeparadosAoReabrirAsAvaliacoes() throws Exception {
        AccountSession p=patient(),other=IntegrationTestSupport.patient();
        JSONObject old=upload(p,"2024-01-02T02:59:00Z",COLORS,false);
        int[] newerColors={Color.CYAN,Color.MAGENTA,Color.YELLOW,Color.GREEN};
        JSONObject newer=upload(p,"2024-01-02T03:01:00Z",newerColors,false);
        upload(other,"2024-01-02T03:01:00Z",COLORS,false);
        for(int repeat=0;repeat<2;repeat++) try(ActivityScenario<EvolucaoCorporalActivity> screen=ActivityScenario.launch(history(p))) {
            awaitImages(screen,newer.getString("id"),newerColors);awaitImages(screen,old.getString("id"),COLORS);
            screen.onActivity(a -> {
                View first=a.findViewById(android.R.id.content).findViewWithTag("assessment-"+newer.optString("id"));
                View previous=a.findViewById(android.R.id.content).findViewWithTag("assessment-"+old.optString("id"));
                android.view.ViewGroup rows=(android.view.ViewGroup)first.getParent();
                assertTrue(rows.indexOfChild(first)<rows.indexOfChild(previous));
                assertTrue(((TextView)first.findViewById(R.id.tvDataAvaliacao)).getText().toString().contains("02/01/2024"));
                assertTrue(((TextView)previous.findViewById(R.id.tvDataAvaliacao)).getText().toString().contains("01/01/2024"));
            });
        }
        IntegrationTestSupport.enter(other);
        assertEquals(1,records(other).length());
        try(ActivityScenario<EvolucaoCorporalActivity> screen=ActivityScenario.launch(history(other))) {
            awaitImages(screen,records(other).getJSONObject(0).getString("id"),COLORS);
        }
    }
    @Test public void avaliacaoAntigaConservaLateralSemPresumirDireitaOuEsquerda() throws Exception {
        AccountSession p=patient();
        JSONObject legacy=upload(p,"2024-01-02T02:59:00Z",COLORS,true);
        try(ActivityScenario<EvolucaoCorporalActivity> screen=ActivityScenario.launch(history(p))) {
            IntegrationTestSupport.awaitText("Vista lateral (registro anterior)");
            screen.onActivity(a -> {
                View missing=a.findViewById(R.id.fotoLadoEsquerdo);
                assertFalse(missing.isEnabled());
                assertEquals("Não registrada nesta avaliação",((TextView)missing.findViewById(R.id.tvSemFoto)).getText().toString());
            });
            onView(withId(R.id.btnVerFotos)).perform(scrollTo(),click());
            onView(withText("1 / 3")).inRoot(isDialog()).check(matches(isDisplayed()));
            onView(withContentDescription("Próxima foto")).inRoot(isDialog()).perform(click());
            onView(withText("Vista lateral (registro anterior)")).inRoot(isDialog()).check(matches(isDisplayed()));
            assertEquals(3,legacy.getJSONArray("photos").length());
        }
    }
    @Test public void cancelarSelecaoEManterTresFotosNaoCriaRegistroParcial() throws Exception {
        AccountSession p=patient();
        try(ActivityScenario<NovaEvolucaoActivity> screen=ActivityScenario.launch(NovaEvolucaoActivity.class)) {
            IntegrationTestSupport.awaitText("0 de 4 fotos adicionadas");
            selectPhoto(0,false,true);selectPhoto(0,true,true);
            selectPhoto(0,false,false);selectPhoto(1,false,false);selectPhoto(2,false,false);
            screen.recreate();IntegrationTestSupport.awaitText("3 de 4 fotos adicionadas");
            onView(withId(R.id.assessmentSave)).check(matches(withEffectiveVisibility(Visibility.GONE)));
            assertEquals(0,records(p).length());
            for(String resource:new String[]{"evolution-photos","weight-records"})
                assertEquals(0,new JSONArray(IntegrationTestSupport.http("GET","/api/v1/patients/"+p.getId()+"/"+resource,null,p)).length());
        }
    }
    @Test public void nutricionistaVinculadoConsultaAsQuatroFotosSemBotoesDeEdicao() throws Exception {
        AccountSession p=patient(),n=IntegrationTestSupport.nutritionist();
        String id=new JSONObject(IntegrationTestSupport.http("POST","/api/v1/follow-ups",
                new JSONObject().put("nutritionistId",n.getId()).put("patientId",p.getId()),n)).getString("id");
        IntegrationTestSupport.http("POST","/api/v1/follow-ups/"+id+"/response",new JSONObject().put("patientId",p.getId()).put("accept",true),p);
        JSONObject saved=upload(p,"2024-01-02T03:01:00Z",COLORS,false);IntegrationTestSupport.enter(n);
        try(ActivityScenario<EvolucaoCorporalActivity> screen=ActivityScenario.launch(history(p))) {
            awaitImages(screen,saved.getString("id"),COLORS);
            onView(withId(R.id.assessmentNew)).check(doesNotExist());
            onView(withId(R.id.btnRemoverAvaliacao)).check(matches(withEffectiveVisibility(Visibility.GONE)));
        }
    }
    @Test public void faseDaPersistenciaDasQuatroVistas() throws Exception {
        Assume.assumeTrue(!arg("fourPhotoPhase").isEmpty());
        if("prepare".equals(arg("fourPhotoPhase"))) {
            AccountSession p=patient();
            JSONObject saved=upload(p,"2024-01-02T03:01:00Z",COLORS,false);
            try(ActivityScenario<EvolucaoCorporalActivity> screen=ActivityScenario.launch(history(p))) {
                awaitImages(screen,saved.getString("id"),COLORS);
            }
        } else if("reopen".equals(arg("fourPhotoPhase"))) {
            assertTrue(Sessao.temSessaoRemota());
            AccountSession p=new AccountSession(Sessao.getUsuarioId(),Sessao.getNomeUsuario(),"",
                    Sessao.getPerfil(),Sessao.getAccessToken());
            try(ActivityScenario<MainActivity> screen=ActivityScenario.launch(MainActivity.class)) {
                IntegrationTestSupport.awaitView(R.id.menuPerfil);
            }
            JSONObject saved=records(p).getJSONObject(0);assertEquals(4,saved.getJSONArray("photos").length());
            try(ActivityScenario<EvolucaoCorporalActivity> screen=ActivityScenario.launch(history(p))) {
                awaitImages(screen,saved.getString("id"),COLORS);
                onView(withId(R.id.btnVerFotos)).perform(scrollTo(),click());
                for(int i=0;i<3;i++)onView(withContentDescription("Próxima foto")).inRoot(isDialog()).perform(click());
                onView(withText(NAMES[3])).inRoot(isDialog()).check(matches(isDisplayed()));
            }
        } else fail("Fase desconhecida.");
    }
}
