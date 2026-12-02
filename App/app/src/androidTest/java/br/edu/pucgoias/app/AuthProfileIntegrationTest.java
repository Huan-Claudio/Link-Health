package br.edu.pucgoias.app;

import static androidx.test.espresso.Espresso.onView;
import static androidx.test.espresso.action.ViewActions.*;
import static androidx.test.espresso.assertion.ViewAssertions.matches;
import static androidx.test.espresso.matcher.ViewMatchers.*;
import static org.hamcrest.Matchers.*;
import static org.junit.Assert.*;

import android.content.Intent;
import android.graphics.Bitmap;
import android.net.Uri;
import android.os.Build;
import androidx.lifecycle.ViewModelProvider;
import androidx.test.core.app.ActivityScenario;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;
import br.edu.pucgoias.app.data.Sessao;
import br.edu.pucgoias.app.data.remote.*;
import br.edu.pucgoias.app.model.Perfil;
import br.edu.pucgoias.app.ui.auth.*;
import br.edu.pucgoias.app.ui.comum.*;
import java.io.*;
import java.util.UUID;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicReference;
import org.json.JSONObject;
import org.junit.*;
import org.junit.runner.RunWith;

/** Contas novas, API e banco de testes reais. Nao usa fixtures de apresentacao. */
@RunWith(AndroidJUnit4.class)
public class AuthProfileIntegrationTest {
    @Before public void prepare() {
        org.junit.Assume.assumeTrue("true".equals(InstrumentationRegistry.getArguments().getString("authProfileTests")));
        InstrumentationRegistry.getInstrumentation().runOnMainSync(Sessao::sair);
        if (Build.VERSION.SDK_INT >= 37) InstrumentationRegistry.getInstrumentation().getUiAutomation()
                .grantRuntimePermission("br.edu.pucgoias.app", "android.permission.ACCESS_LOCAL_NETWORK");
    }
    @After public void clear() { InstrumentationRegistry.getInstrumentation().runOnMainSync(Sessao::sair); }
    private static int home(Perfil role) { return role == Perfil.PACIENTE ? R.id.menuPerfil : R.id.layoutPerfil; }
    static AccountSession account(Perfil role) throws Exception {
        CountDownLatch done = new CountDownLatch(1);
        AtomicReference<AccountSession> value = new AtomicReference<>();
        AtomicReference<String> error = new AtomicReference<>();
        new AccountApi().register(new AccountApi.RegisterData("Pessoa Etapa2", "29/02/2000",
                UUID.randomUUID() + "@example.org", "62999990000", IntegrationTestSupport.document(),
                IntegrationTestSupport.PASSWORD, role), new AccountApi.Callback() {
                    public void onSuccess(AccountSession session) { value.set(session); done.countDown(); }
                    public void onError(String message) { error.set(message); done.countDown(); }
                });
        assertTrue(done.await(25, TimeUnit.SECONDS)); assertNull(error.get(), error.get()); return value.get();
    }
    @Test public void cadastroPelaTelaDosDoisPerfisPersisteESalvaSessaoCifrada() throws Exception {
        for (Perfil role : Perfil.values()) {
            InstrumentationRegistry.getInstrumentation().runOnMainSync(Sessao::sair);
            Intent intent = new Intent(InstrumentationRegistry.getInstrumentation().getTargetContext(), CadastroActivity.class)
                    .putExtra(CadastroActivity.EXTRA_PERFIL, role.name());
            try (ActivityScenario<CadastroActivity> scenario = ActivityScenario.launch(intent)) {
                onView(withId(R.id.etNome)).perform(scrollTo(), replaceText("Cadastro pela tela"));
                onView(withId(R.id.etEmail)).perform(scrollTo(), replaceText(UUID.randomUUID() + "@example.org"));
                onView(withId(R.id.etTelefone)).perform(scrollTo(), replaceText("62999990000"));
                onView(withId(R.id.etDocumento)).perform(scrollTo(), replaceText(IntegrationTestSupport.document()));
                onView(withId(R.id.etSenha)).perform(scrollTo(), replaceText(IntegrationTestSupport.PASSWORD), closeSoftKeyboard());
                onView(withId(R.id.btnFinalizar)).perform(scrollTo(), click());
                IntegrationTestSupport.awaitView(home(role)); assertEquals(role, Sessao.getPerfil());
                JSONObject profile = new JSONObject(IntegrationTestSupport.http("GET", "/api/v1/me", null, session()));
                assertEquals("Cadastro pela tela", profile.getString("fullName"));
                assertEquals("62999990000", profile.getString("phone"));
                String stored = InstrumentationRegistry.getInstrumentation().getTargetContext()
                        .getSharedPreferences("link_health_session", 0).getAll().toString();
                assertFalse(stored.contains(Sessao.getAccessToken()));
                assertFalse(stored.contains(IntegrationTestSupport.PASSWORD));
                assertFalse(stored.contains(profile.getString("email")));
            }
        }
    }
    static AccountSession session() {
        return new AccountSession(Sessao.getUsuarioId(), Sessao.getNomeUsuario(), "", Sessao.getPerfil(), Sessao.getAccessToken());
    }
    @Test public void perfilIncorretoEhRecusadoEPerfilCorretoEntra() throws Exception {
        for (Perfil role : Perfil.values()) {
            AccountSession account = account(role);
            try (ActivityScenario<LoginActivity> scenario = ActivityScenario.launch(LoginActivity.class)) {
                onView(withId(role == Perfil.PACIENTE ? R.id.btnOpcaoNutricionista : R.id.btnOpcaoPaciente)).perform(click());
                onView(withId(R.id.etLogin)).perform(replaceText(account.getEmail()));
                onView(withId(R.id.etSenha)).perform(replaceText(IntegrationTestSupport.PASSWORD), closeSoftKeyboard());
                onView(withId(R.id.btnEntrar)).perform(click());
                IntegrationTestSupport.awaitEnabled(R.id.btnEntrar);
                assertFalse(Sessao.temSessaoRemota());
                onView(withId(role == Perfil.PACIENTE ? R.id.btnOpcaoPaciente : R.id.btnOpcaoNutricionista)).perform(click());
                onView(withId(R.id.btnEntrar)).perform(click());
                IntegrationTestSupport.awaitView(home(role)); assertEquals(role, Sessao.getPerfil());
            }
            InstrumentationRegistry.getInstrumentation().runOnMainSync(Sessao::sair);
        }
    }
    @Test public void edicaoDosDoisPerfisMantemDocumentoBloqueadoENomeAtualizado() throws Exception {
        for (Perfil role : Perfil.values()) {
            AccountSession account = account(role); IntegrationTestSupport.enter(account);
            String document = new JSONObject(IntegrationTestSupport.http("GET", "/api/v1/me", null, account)).getString("document");
            try (ActivityScenario<ConfiguracoesActivity> scenario = ActivityScenario.launch(ConfiguracoesActivity.class)) {
                onView(withId(R.id.opcaoDados)).perform(scrollTo(), click());
                IntegrationTestSupport.awaitEnabled(R.id.etNome);
                onView(withId(R.id.etDocumentoPerfil)).perform(scrollTo()).check(matches(allOf(not(isEnabled()), withText(document))));
                onView(withId(R.id.etNome)).perform(scrollTo(), replaceText("Nome atualizado Etapa2"));
                onView(withId(R.id.etTelefone)).perform(scrollTo(), replaceText("11988887777"), closeSoftKeyboard());
                onView(withId(R.id.btnSalvar)).perform(scrollTo(), click());
                IntegrationTestSupport.awaitView(R.id.btnEditarFoto);
                onView(withId(R.id.tvOlaNome)).check(matches(withSubstring("Nome atualizado Etapa2")));
                JSONObject saved = new JSONObject(IntegrationTestSupport.http("GET", "/api/v1/me", null, account));
                assertEquals("Nome atualizado Etapa2", saved.getString("fullName")); assertEquals(document, saved.getString("document"));
            }
        }
    }
    @Test public void avatarEscolhidoEhPersistidoNoServidor() throws Exception {
        for (Perfil role : Perfil.values()) {
            AccountSession account = account(role); IntegrationTestSupport.enter(account);
            try (ActivityScenario<ConfiguracoesActivity> scenario = ActivityScenario.launch(ConfiguracoesActivity.class)) {
                onView(withId(R.id.btnEditarFoto)).perform(scrollTo(), click());
                onView(withText("Escolher avatar")).perform(click());
                onView(withText("Bonequinho verde")).perform(click());
                IntegrationTestSupport.await(() -> "GREEN".equals(Sessao.getAvatarCode()));
                assertEquals("GREEN", new JSONObject(IntegrationTestSupport.http("GET", "/api/v1/me", null, account)).getString("avatarCode"));
            }
        }
    }
    @Test public void imagemPreparadaPeloAppEhEnviadaEPersistida() throws Exception {
        AccountSession account = account(Perfil.PACIENTE); IntegrationTestSupport.enter(account);
        try (ActivityScenario<ConfiguracoesActivity> scenario = ActivityScenario.launch(ConfiguracoesActivity.class)) {
            scenario.onActivity(activity -> {
                try {
                    File file = new File(activity.getCacheDir(), "profile-fixture.png");
                    Bitmap bitmap = Bitmap.createBitmap(40, 60, Bitmap.Config.ARGB_8888);
                    bitmap.eraseColor(android.graphics.Color.BLUE);
                    try (FileOutputStream out = new FileOutputStream(file)) { bitmap.compress(Bitmap.CompressFormat.PNG, 100, out); }
                    bitmap.recycle();
                    new ViewModelProvider(activity).get(ProfileImageViewModel.class).photo(Uri.fromFile(file), file);
                } catch (IOException e) { throw new AssertionError(e); }
            });
            IntegrationTestSupport.await(() -> Sessao.getAvatarCode().isEmpty() && !Sessao.getImageVersion().isEmpty());
            JSONObject saved = new JSONObject(IntegrationTestSupport.http("GET", "/api/v1/me", null, account));
            assertEquals(Sessao.getImageVersion(), saved.getString("imageVersion"));
        }
    }
}
