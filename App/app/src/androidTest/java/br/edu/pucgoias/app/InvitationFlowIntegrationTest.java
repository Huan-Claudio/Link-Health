package br.edu.pucgoias.app;

import android.os.Build;
import androidx.lifecycle.Lifecycle;
import androidx.test.core.app.ActivityScenario;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;
import br.edu.pucgoias.app.data.Sessao;
import br.edu.pucgoias.app.data.remote.AccountSession;
import br.edu.pucgoias.app.model.Perfil;
import br.edu.pucgoias.app.ui.nutricionista.BuscarPacienteActivity;
import br.edu.pucgoias.app.ui.paciente.ConvitesActivity;
import org.json.*;
import org.junit.*;
import org.junit.runner.RunWith;
import static org.junit.Assert.*;
import static org.junit.Assume.assumeTrue;
import static androidx.test.espresso.Espresso.onView;
import static androidx.test.espresso.Espresso.pressBack;
import static androidx.test.espresso.action.ViewActions.*;
import static androidx.test.espresso.assertion.ViewAssertions.matches;
import static androidx.test.espresso.matcher.ViewMatchers.*;
import static org.hamcrest.Matchers.*;

/** Fluxo pela interface com contas novas e banco real, sem cadastro administrativo de vinculos. */
@RunWith(AndroidJUnit4.class)
public class InvitationFlowIntegrationTest {
    private String argument(String key) { return InstrumentationRegistry.getArguments().getString(key, ""); }
    @Before public void prepare() {
        assumeTrue("true".equals(argument("invitationFlowTests")));
        if (!"reopen".equals(argument("invitationPhase")))
            InstrumentationRegistry.getInstrumentation().runOnMainSync(Sessao::sair);
        if (Build.VERSION.SDK_INT >= 37) InstrumentationRegistry.getInstrumentation().getUiAutomation()
                .grantRuntimePermission("br.edu.pucgoias.app", "android.permission.ACCESS_LOCAL_NETWORK");
    }
    @After public void clear() {
        if (!"true".equals(argument("keepInvitationSession")))
            InstrumentationRegistry.getInstrumentation().runOnMainSync(Sessao::sair);
    }
    private void login(AccountSession account) {
        onView(withId(account.getPerfil() == Perfil.NUTRICIONISTA ? R.id.btnOpcaoNutricionista : R.id.btnOpcaoPaciente)).perform(click());
        onView(withId(R.id.etLogin)).perform(replaceText(account.getEmail()));
        onView(withId(R.id.etSenha)).perform(replaceText(IntegrationTestSupport.PASSWORD), closeSoftKeyboard());
        onView(withId(R.id.btnEntrar)).perform(click());
        IntegrationTestSupport.awaitView(account.getPerfil() == Perfil.NUTRICIONISTA ? R.id.btnNovoPaciente : R.id.menuPerfil);
    }
    private void logout(Perfil role) {
        if (role == Perfil.NUTRICIONISTA) onView(withId(R.id.layoutPerfil)).perform(click());
        else onView(withId(R.id.menuPerfil)).perform(scrollTo(), click());
        IntegrationTestSupport.awaitView(R.id.btnSair);
        onView(withId(R.id.btnSair)).perform(click()); IntegrationTestSupport.awaitView(R.id.btnEntrar);
    }
    private JSONArray links(AccountSession account) throws Exception {
        return new JSONArray(IntegrationTestSupport.http("GET", "/api/v1/me/follow-ups", null, account));
    }
    private String createInvitation(AccountSession n, AccountSession p) throws Exception {
        return new JSONObject(IntegrationTestSupport.http("POST", "/api/v1/follow-ups",
                new JSONObject().put("nutritionistId", n.getId()).put("patientId", p.getId()), n)).getString("id");
    }
    private void acceptRemotely(String id, AccountSession p) throws Exception {
        IntegrationTestSupport.http("POST", "/api/v1/follow-ups/" + id + "/response",
                new JSONObject().put("patientId", p.getId()).put("accept", true), p);
    }
    private void awaitLinkStatus(AccountSession account, String id, String expected) throws Exception {
        long end = android.os.SystemClock.uptimeMillis() + 15_000;
        while (android.os.SystemClock.uptimeMillis() < end) {
            JSONArray values = links(account);
            for (int i = 0; i < values.length(); i++) {
                JSONObject link = values.getJSONObject(i);
                if (id.equals(link.getString("id")) && expected.equals(link.getString("status"))) return;
            }
            android.os.SystemClock.sleep(100);
        }
        fail("O vinculo nao confirmou o estado " + expected);
    }
    private void confirmEnd() {
        onView(allOf(withId(R.id.btnAdicionar), isDisplayed())).perform(click());
        IntegrationTestSupport.awaitDialogText("Encerrar acompanhamento?");
        onView(withText("Encerrar")).perform(click());
    }
    @Test public void pacienteEncerraVinculoELiberaConviteDeOutroNutricionista() throws Exception {
        AccountSession patient = IntegrationTestSupport.patient(), n = IntegrationTestSupport.nutritionist(), n2 = IntegrationTestSupport.nutritionist();
        String id = createInvitation(n, patient); acceptRemotely(id, patient);
        IntegrationTestSupport.enter(n2);
        try (ActivityScenario<BuscarPacienteActivity> screen = ActivityScenario.launch(BuscarPacienteActivity.class)) {
            onView(withId(R.id.etBusca)).perform(replaceText(patient.getEmail()), closeSoftKeyboard());
            IntegrationTestSupport.awaitText("Paciente já vinculado");
            onView(withId(R.id.btnAdicionar)).check(matches(not(isEnabled())));
        }
        IntegrationTestSupport.enter(patient);
        try (ActivityScenario<ConvitesActivity> screen = ActivityScenario.launch(ConvitesActivity.class)) {
            IntegrationTestSupport.awaitText("ATIVO"); confirmEnd(); awaitLinkStatus(patient, id, "INATIVO");
            IntegrationTestSupport.awaitText("INATIVO"); screen.recreate();
            IntegrationTestSupport.awaitText("INATIVO");
            onView(withId(R.id.btnAdicionar)).check(matches(withEffectiveVisibility(Visibility.GONE)));
        }
        IntegrationTestSupport.enter(n);
        try (ActivityScenario<br.edu.pucgoias.app.ui.nutricionista.HomeNutricionistaActivity> screen =
                     ActivityScenario.launch(br.edu.pucgoias.app.ui.nutricionista.HomeNutricionistaActivity.class)) {
            IntegrationTestSupport.awaitText("Nenhum paciente com acompanhamento ativo");
        }
        IntegrationTestSupport.enter(n2);
        try (ActivityScenario<BuscarPacienteActivity> screen = ActivityScenario.launch(BuscarPacienteActivity.class)) {
            onView(withId(R.id.etBusca)).perform(replaceText(patient.getEmail()), closeSoftKeyboard());
            IntegrationTestSupport.awaitEnabled(R.id.btnAdicionar); onView(withId(R.id.btnAdicionar)).perform(click());
            IntegrationTestSupport.awaitText("Convite pendente");
        }
        String next = links(n2).getJSONObject(0).getString("id");
        IntegrationTestSupport.enter(patient);
        try (ActivityScenario<ConvitesActivity> screen = ActivityScenario.launch(ConvitesActivity.class)) {
            IntegrationTestSupport.awaitText("PENDENTE");
            onView(allOf(withId(R.id.btnAdicionar), isDisplayed())).perform(click());
            IntegrationTestSupport.awaitDialogText("Aceitar"); onView(withText("Aceitar")).perform(click());
            awaitLinkStatus(patient, next, "ATIVO");
            assertEquals(2, links(patient).length());
        }
    }
    @Test public void nutricionistaTambemPodeEncerrarSemApagarOHistorico() throws Exception {
        AccountSession patient = IntegrationTestSupport.patient(), n = IntegrationTestSupport.nutritionist();
        String id = createInvitation(n, patient); acceptRemotely(id, patient); IntegrationTestSupport.enter(n);
        try (ActivityScenario<ConvitesActivity> screen = ActivityScenario.launch(ConvitesActivity.class)) {
            IntegrationTestSupport.awaitText("ATIVO");
            onView(withId(R.id.btnAdicionar)).perform(click()); IntegrationTestSupport.awaitDialogText("Encerrar acompanhamento?");
            onView(withText("Cancelar")).perform(click());
            assertEquals("ATIVO", links(n).getJSONObject(0).getString("status"));
            confirmEnd(); awaitLinkStatus(n, id, "INATIVO");
            IntegrationTestSupport.awaitText("INATIVO"); screen.recreate(); IntegrationTestSupport.awaitText("INATIVO");
            assertEquals(1, links(n).length());
        }
    }
    @Test public void fluxoCompletoBuscaPorCpfEmailConviteAceiteEListaDoNutricionista() throws Exception {
        AccountSession patient = IntegrationTestSupport.patient(), nutritionist = IntegrationTestSupport.nutritionist();
        String cpf = new JSONObject(IntegrationTestSupport.http("GET", "/api/v1/me", null, patient)).getString("document");
        String masked = cpf.substring(0,3) + "." + cpf.substring(3,6) + "." + cpf.substring(6,9) + "-" + cpf.substring(9);
        try (ActivityScenario<MainActivity> scenario = ActivityScenario.launch(MainActivity.class)) {
            login(nutritionist);
            onView(withId(R.id.btnNovoPaciente)).perform(click());
            IntegrationTestSupport.awaitView(R.id.listaResultados);
            onView(withId(R.id.etBusca)).perform(replaceText(masked), closeSoftKeyboard());
            IntegrationTestSupport.awaitText(patient.getNome());
            onView(withId(R.id.etBusca)).perform(replaceText(patient.getEmail()), closeSoftKeyboard());
            IntegrationTestSupport.awaitText(patient.getNome()); IntegrationTestSupport.awaitEnabled(R.id.btnAdicionar);
            onView(withId(R.id.btnAdicionar)).perform(doubleClick());
            IntegrationTestSupport.awaitText("Convite pendente");
            onView(withId(R.id.btnAdicionar)).check(matches(not(isEnabled())));
            JSONArray sent = links(nutritionist); assertEquals(1, sent.length());
            assertEquals(patient.getId().toString(), sent.getJSONObject(0).getString("patientId"));
            pressBack(); logout(Perfil.NUTRICIONISTA);
            login(patient);
            onView(withId(R.id.menuConvites)).perform(scrollTo(), click());
            IntegrationTestSupport.awaitText(nutritionist.getNome());
            onView(withId(R.id.btnAdicionar)).perform(click()); IntegrationTestSupport.awaitDialogText("Aceitar");
            onView(withText("Aceitar")).perform(click()); IntegrationTestSupport.awaitText("ATIVO");
            assertEquals(nutritionist.getId().toString(), links(patient).getJSONObject(0).getString("nutritionistId"));
            pressBack(); logout(Perfil.PACIENTE);
            login(nutritionist); IntegrationTestSupport.awaitText(patient.getNome());
            onView(withId(R.id.listaPacientes)).check((view, error) -> {
                if (error != null) throw error;
                assertEquals(1, ((androidx.recyclerview.widget.RecyclerView) view).getAdapter().getItemCount());
            });
            assertEquals("ATIVO", links(nutritionist).getJSONObject(0).getString("status"));
        }
    }
    @Test public void buscaAtualizaVinculoAoVoltarParaATela() throws Exception {
        AccountSession patient = IntegrationTestSupport.patient(), nutritionist = IntegrationTestSupport.nutritionist();
        String id = createInvitation(nutritionist, patient); IntegrationTestSupport.enter(nutritionist);
        try (ActivityScenario<BuscarPacienteActivity> scenario = ActivityScenario.launch(BuscarPacienteActivity.class)) {
            onView(withId(R.id.etBusca)).perform(replaceText(patient.getEmail()), closeSoftKeyboard());
            IntegrationTestSupport.awaitText("Convite pendente");
            scenario.moveToState(Lifecycle.State.CREATED); acceptRemotely(id, patient);
            scenario.moveToState(Lifecycle.State.RESUMED); IntegrationTestSupport.awaitText("Vinculado");
            onView(withId(R.id.btnAdicionar)).check(matches(not(isEnabled())));
            assertEquals(1, links(nutritionist).length());
        }
    }
    @Test public void aceiteJaRealizadoEmOutroAparelhoAtualizaAListaAposErro() throws Exception {
        AccountSession patient = IntegrationTestSupport.patient(), nutritionist = IntegrationTestSupport.nutritionist();
        String id = createInvitation(nutritionist, patient); IntegrationTestSupport.enter(patient);
        try (ActivityScenario<ConvitesActivity> scenario = ActivityScenario.launch(ConvitesActivity.class)) {
            IntegrationTestSupport.awaitText("PENDENTE");
            acceptRemotely(id, patient); // A tela ainda apresenta o estado anterior.
            onView(withId(R.id.btnAdicionar)).perform(click()); IntegrationTestSupport.awaitDialogText("Aceitar");
            onView(withText("Aceitar")).perform(click()); IntegrationTestSupport.awaitText("ATIVO");
            onView(withId(R.id.btnAdicionar)).check(matches(allOf(isDisplayed(), withContentDescription("Encerrar acompanhamento de " + nutritionist.getNome()))));
            assertEquals(1, links(patient).length());
        }
    }
    @Test public void falhaNaConsultaDeVinculosMantemOpcaoDeAtualizarDuranteBusca() throws Exception {
        AccountSession patient = IntegrationTestSupport.patient(), nutritionist = IntegrationTestSupport.nutritionist();
        IntegrationTestSupport.enter(new AccountSession(nutritionist.getId(), nutritionist.getNome(), nutritionist.getEmail(),
                nutritionist.getPerfil(), "token-invalido-para-teste", nutritionist.getExpiresAt()));
        try (ActivityScenario<BuscarPacienteActivity> scenario = ActivityScenario.launch(BuscarPacienteActivity.class)) {
            IntegrationTestSupport.awaitText("Toque para tentar novamente");
            IntegrationTestSupport.enter(nutritionist);
            onView(withId(R.id.etBusca)).perform(replaceText(patient.getEmail()), closeSoftKeyboard());
            IntegrationTestSupport.awaitText(patient.getNome());
            onView(withId(R.id.btnAdicionar)).check(matches(not(isEnabled())));
            onView(withId(R.id.tvVazio)).check(matches(allOf(isDisplayed(), withSubstring("Toque para tentar novamente"))));
            onView(withId(R.id.tvVazio)).perform(click());
            IntegrationTestSupport.awaitEnabled(R.id.btnAdicionar);
        }
    }
    @Test public void vinculoPermaneceAposReiniciarAppEApi() throws Exception {
        assumeTrue("reopen".equals(argument("invitationPhase")));
        assertTrue(Sessao.temSessaoRemota()); assertEquals(Perfil.NUTRICIONISTA, Sessao.getPerfil());
        try (ActivityScenario<MainActivity> scenario = ActivityScenario.launch(MainActivity.class)) {
            IntegrationTestSupport.awaitText("Paciente de Teste");
            onView(withId(R.id.listaPacientes)).check((view, error) -> {
                if (error != null) throw error;
                assertEquals(1, ((androidx.recyclerview.widget.RecyclerView) view).getAdapter().getItemCount());
            });
            org.json.JSONArray saved = new JSONArray(IntegrationTestSupport.http("GET", "/api/v1/me/follow-ups", null,
                    new AccountSession(Sessao.getUsuarioId(), Sessao.getNomeUsuario(), "", Sessao.getPerfil(), Sessao.getAccessToken())));
            assertEquals(1, saved.length()); assertEquals("ATIVO", saved.getJSONObject(0).getString("status"));
        }
    }
}
