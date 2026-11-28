package br.edu.pucgoias.app;

import static androidx.test.espresso.Espresso.onView;
import static androidx.test.espresso.action.ViewActions.*;
import static androidx.test.espresso.matcher.ViewMatchers.withId;
import static org.junit.Assert.*;
import android.os.Build;
import androidx.test.core.app.ActivityScenario;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;
import br.edu.pucgoias.app.data.Sessao;
import br.edu.pucgoias.app.data.remote.AccountSession;
import br.edu.pucgoias.app.model.Perfil;
import br.edu.pucgoias.app.ui.comum.ConfiguracoesActivity;
import org.junit.Test;
import org.junit.runner.RunWith;

/** Executado em fases separadas por adb force-stop, sem salvar a senha no dispositivo. */
@RunWith(AndroidJUnit4.class)
public class SessionRestartTest {
    @Test public void faseDaSessao() throws Exception {
        var args = InstrumentationRegistry.getArguments();
        org.junit.Assume.assumeTrue(args.containsKey("sessionPhase"));
        if (Build.VERSION.SDK_INT >= 37) InstrumentationRegistry.getInstrumentation().getUiAutomation()
                .grantRuntimePermission("br.edu.pucgoias.app", "android.permission.ACCESS_LOCAL_NETWORK");
        String phase = args.getString("sessionPhase");
        Perfil role = Perfil.valueOf(args.getString("sessionRole", "PACIENTE"));
        boolean photo = "PHOTO".equals(args.getString("sessionImage"));
        int home = role == Perfil.PACIENTE ? R.id.menuPerfil : R.id.layoutPerfil;
        if ("prepare".equals(phase)) {
            InstrumentationRegistry.getInstrumentation().runOnMainSync(Sessao::sair);
            AccountSession account = AuthProfileIntegrationTest.account(role); IntegrationTestSupport.enter(account);
            var profile = new org.json.JSONObject(IntegrationTestSupport.http("PATCH", "/api/v1/me",
                    new org.json.JSONObject().put("fullName", "Sessao persistente " + role.name()).put("email", account.getEmail()), account));
            InstrumentationRegistry.getInstrumentation().runOnMainSync(() -> Sessao.atualizarPerfil(profile));
            try (ActivityScenario<ConfiguracoesActivity> scenario = ActivityScenario.launch(ConfiguracoesActivity.class)) {
                if (photo) {
                    scenario.onActivity(activity -> {
                        try {
                            java.io.File file = new java.io.File(activity.getCacheDir(), "restart-photo.png");
                            android.graphics.Bitmap bitmap = android.graphics.Bitmap.createBitmap(40, 50, android.graphics.Bitmap.Config.ARGB_8888);
                            bitmap.eraseColor(android.graphics.Color.GREEN);
                            try (java.io.FileOutputStream output = new java.io.FileOutputStream(file)) {
                                bitmap.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, output);
                            }
                            bitmap.recycle();
                            new androidx.lifecycle.ViewModelProvider(activity).get(br.edu.pucgoias.app.ui.comum.ProfileImageViewModel.class)
                                    .photo(android.net.Uri.fromFile(file), file);
                        } catch (Exception e) { throw new AssertionError(e); }
                    });
                    IntegrationTestSupport.await(() -> Sessao.getAvatarCode().isEmpty() && !Sessao.getImageVersion().isEmpty());
                } else {
                    onView(withId(R.id.btnEditarFoto)).perform(scrollTo(), click());
                    onView(androidx.test.espresso.matcher.ViewMatchers.withText("Escolher avatar")).perform(click());
                    onView(androidx.test.espresso.matcher.ViewMatchers.withText("Bonequinho verde")).perform(click());
                    IntegrationTestSupport.await(() -> "GREEN".equals(Sessao.getAvatarCode()));
                }
            }
            try (ActivityScenario<MainActivity> scenario = ActivityScenario.launch(MainActivity.class)) {
                IntegrationTestSupport.awaitView(home); assertEquals(role, Sessao.getPerfil());
            }
        } else if ("reopen".equals(phase)) {
            // Application ja restaurou a sessao cifrada em um processo novo.
            assertTrue("O token deve sobreviver ao encerramento real do processo.", Sessao.temSessaoRemota());
            assertEquals("Sessao persistente " + role.name(), Sessao.getNomeUsuario());
            assertEquals(photo ? "" : "GREEN", Sessao.getAvatarCode());
            try (ActivityScenario<MainActivity> scenario = ActivityScenario.launch(MainActivity.class)) {
                IntegrationTestSupport.awaitView(home); assertEquals(role, Sessao.getPerfil());
            }
            try (ActivityScenario<ConfiguracoesActivity> scenario = ActivityScenario.launch(ConfiguracoesActivity.class)) {
                java.util.concurrent.atomic.AtomicReference<android.view.View> avatar = new java.util.concurrent.atomic.AtomicReference<>();
                scenario.onActivity(a -> avatar.set(a.findViewById(R.id.tvAvatar)));
                IntegrationTestSupport.await(() -> avatar.get() != null && avatar.get().getContentDescription().toString()
                            .startsWith(photo ? "Foto de perfil" : "Avatar de perfil"));
            }
        } else if ("logout".equals(phase) || "logoutOffline".equals(phase)) {
            assertTrue(Sessao.temSessaoRemota());
            AccountSession account = AuthProfileIntegrationTest.session();
            try (ActivityScenario<ConfiguracoesActivity> scenario = ActivityScenario.launch(ConfiguracoesActivity.class)) {
                onView(withId(R.id.btnSair)).perform(click()); IntegrationTestSupport.awaitView(R.id.btnEntrar);
                assertFalse(Sessao.temSessaoRemota());
                if ("logoutOffline".equals(phase)) {
                    String pending = InstrumentationRegistry.getInstrumentation().getTargetContext()
                            .getSharedPreferences("link_health_revocations", 0).getAll().toString();
                    assertFalse(pending.contains(account.getAccessToken()));
                    assertFalse(pending.isEmpty());
                    return;
                }
                int response = 0;
                for (int i = 0; i < 40; i++) {
                    java.net.HttpURLConnection connection = (java.net.HttpURLConnection)
                            new java.net.URL(BuildConfig.BACKEND_BASE_URL + "/api/v1/me").openConnection();
                    connection.setRequestProperty("Authorization", "Bearer " + account.getAccessToken());
                    connection.setConnectTimeout(15000); connection.setReadTimeout(15000);
                    try { response = connection.getResponseCode(); } finally { connection.disconnect(); }
                    if (response == 401) break;
                    android.os.SystemClock.sleep(100);
                }
                assertEquals("O servidor deve revogar o token ao sair.", 401, response);
            }
        } else if ("verifyLogout".equals(phase)) {
            assertFalse("Sair deve remover a sessao persistida.", Sessao.temSessaoRemota());
            try (ActivityScenario<MainActivity> scenario = ActivityScenario.launch(MainActivity.class)) {
                IntegrationTestSupport.awaitView(R.id.btnEntrar); assertFalse(Sessao.temSessaoRemota());
            }
        } else fail("Fase desconhecida.");
    }
}
