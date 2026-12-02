package br.edu.pucgoias.app;

import static androidx.test.espresso.Espresso.onView;
import static androidx.test.espresso.action.ViewActions.*;
import static androidx.test.espresso.matcher.ViewMatchers.withId;
import static org.junit.Assert.*;
import static org.junit.Assume.assumeTrue;

import android.os.Build;
import androidx.test.core.app.ActivityScenario;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;
import br.edu.pucgoias.app.data.Sessao;
import br.edu.pucgoias.app.data.remote.RecordsApi;
import br.edu.pucgoias.app.ui.comum.RecordFormatting;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;
import org.json.JSONObject;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;

/** Smoke explicito contra o ambiente de testar.cmd; somente login e leitura, sem alterar registros. */
@RunWith(AndroidJUnit4.class)
public class ConexaoServidorTest {
    @Before public void preparar() {
        assumeTrue("true".equals(InstrumentationRegistry.getArguments().getString("networkSmoke")));
        InstrumentationRegistry.getInstrumentation().runOnMainSync(Sessao::sair);
        assertEquals(InstrumentationRegistry.getArguments().getString("expectedBackendUrl"),
                BuildConfig.BACKEND_BASE_URL);
        if (Build.VERSION.SDK_INT >= 37) {
            InstrumentationRegistry.getInstrumentation().getUiAutomation().grantRuntimePermission(
                    "br.edu.pucgoias.app", "android.permission.ACCESS_LOCAL_NETWORK");
        }
    }

    @Test public void servidorAcessivelMantemAutenticacao() throws Exception {
        HttpURLConnection connection = (HttpURLConnection)
                new URL(BuildConfig.BACKEND_BASE_URL + "/api/v1/health").openConnection();
        connection.setConnectTimeout(15000);
        connection.setReadTimeout(15000);
        try { assertEquals(401, connection.getResponseCode()); }
        finally { connection.disconnect(); }
    }

    @Test public void loginNaTelaEConsultaRealDoResumo() throws Exception {
        try (ActivityScenario<MainActivity> scenario = ActivityScenario.launch(MainActivity.class)) {
            onView(withId(R.id.etLogin)).perform(replaceText("paciente@linkhealth.test"));
            onView(withId(R.id.etSenha)).perform(replaceText("TesteApp123!"), closeSoftKeyboard());
            onView(withId(R.id.btnEntrar)).perform(click());
            IntegrationTestSupport.awaitView(R.id.menuPlano);
            assertTrue(Sessao.temSessaoRemota());
            CountDownLatch finished = new CountDownLatch(1);
            AtomicReference<JSONObject> summary = new AtomicReference<>();
            AtomicReference<String> error = new AtomicReference<>();
            new RecordsApi().summary(Sessao.getUsuarioId(), Sessao.getAccessToken(),
                    RecordFormatting.todayDate(), new RecordsApi.Callback<JSONObject>() {
                        public void onSuccess(JSONObject value) { summary.set(value); finished.countDown(); }
                        public void onError(String message) { error.set(message); finished.countDown(); }
                    });
            assertTrue("A API nao respondeu.", finished.await(25, TimeUnit.SECONDS));
            assertNull(error.get(), error.get());
            assertNotNull(summary.get());
            assertTrue(summary.get().has("waterMilliliters"));
        }
    }
}
