package br.edu.pucgoias.app;

import static androidx.test.espresso.Espresso.onView;
import static androidx.test.espresso.action.ViewActions.*;
import static androidx.test.espresso.assertion.ViewAssertions.matches;
import static androidx.test.espresso.matcher.ViewMatchers.*;
import static org.hamcrest.Matchers.*;
import static org.junit.Assert.*;

import android.content.Intent;
import android.graphics.Bitmap;
import android.os.Build;
import android.os.SystemClock;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.NumberPicker;
import androidx.lifecycle.ViewModelProvider;
import androidx.test.core.app.ActivityScenario;
import androidx.test.espresso.UiController;
import androidx.test.espresso.ViewAction;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;
import br.edu.pucgoias.app.data.Sessao;
import br.edu.pucgoias.app.data.remote.AccountSession;
import br.edu.pucgoias.app.model.Perfil;
import br.edu.pucgoias.app.ui.auth.CadastroActivity;
import br.edu.pucgoias.app.ui.comum.EditarInformacoesActivity;
import br.edu.pucgoias.app.ui.nutricionista.EditarPlanoActivity;
import br.edu.pucgoias.app.ui.nutricionista.edicao.PlansViewModel;
import br.edu.pucgoias.app.ui.paciente.PlanoAlimentarActivity;
import br.edu.pucgoias.app.util.PatientNavigation;
import java.io.File;
import java.io.FileOutputStream;
import org.hamcrest.Matcher;
import org.json.JSONArray;
import org.json.JSONObject;
import org.junit.*;
import org.junit.runner.RunWith;

/** Fluxos de interface com contas inéditas; execução explícita em API/banco exclusivos. */
@RunWith(AndroidJUnit4.class)
public class HorarioTelefoneIntegrationTest {
    @Before public void setup() {
        Assume.assumeTrue("true".equals(InstrumentationRegistry.getArguments().getString("horarioTelefoneTests")));
        InstrumentationRegistry.getInstrumentation().runOnMainSync(Sessao::sair);
        if (Build.VERSION.SDK_INT >= 33) InstrumentationRegistry.getInstrumentation().getUiAutomation()
                .grantRuntimePermission("br.edu.pucgoias.app", "android.permission.POST_NOTIFICATIONS");
        if (Build.VERSION.SDK_INT >= 37) InstrumentationRegistry.getInstrumentation().getUiAutomation()
                .grantRuntimePermission("br.edu.pucgoias.app", "android.permission.ACCESS_LOCAL_NETWORK");
    }
    @After public void cleanup() { InstrumentationRegistry.getInstrumentation().runOnMainSync(Sessao::sair); }

    private String http(String method, String path, JSONObject body, AccountSession user) throws Exception {
        return IntegrationTestSupport.http(method, path, body, user);
    }
    private JSONArray meals(AccountSession p) throws Exception {
        return new JSONArray(http("GET", "/api/v1/patients/" + p.getId() + "/planned-meals", null, p));
    }
    private JSONObject profile(AccountSession user) throws Exception {
        return new JSONObject(http("GET", "/api/v1/me", null, user));
    }
    private String link(AccountSession n, AccountSession p) throws Exception {
        String id = new JSONObject(http("POST", "/api/v1/follow-ups", new JSONObject()
                .put("nutritionistId", n.getId()).put("patientId", p.getId()), n)).getString("id");
        http("POST", "/api/v1/follow-ups/" + id + "/response", new JSONObject().put("patientId", p.getId()).put("accept", true), p);
        return id;
    }
    private Intent editor(AccountSession p) {
        return PatientNavigation.intent(InstrumentationRegistry.getInstrumentation().getTargetContext(),
                EditarPlanoActivity.class, p.getId(), p.getNome());
    }
    private void awaitEditor() {
        IntegrationTestSupport.await(() -> {
            for (android.app.Activity a : androidx.test.runner.lifecycle.ActivityLifecycleMonitorRegistry
                    .getInstance().getActivitiesInStage(androidx.test.runner.lifecycle.Stage.RESUMED)) {
                if (a instanceof EditarPlanoActivity) {
                    PlansViewModel model = new ViewModelProvider((EditarPlanoActivity)a).get(PlansViewModel.class);
                    androidx.recyclerview.widget.RecyclerView list = a.findViewById(R.id.lista);
                    return model.loaded && !model.loading && !model.busy && !list.isAnimating() && !list.hasPendingAdapterUpdates();
                }
            }
            return false;
        });
    }
    private ViewAction number(int value) {
        return new ViewAction() {
            public Matcher<View> getConstraints() { return isAssignableFrom(NumberPicker.class); }
            public String getDescription() { return "Selecionar valor da coluna"; }
            public void perform(UiController ui, View view) { ((NumberPicker)view).setValue(value); ui.loopMainThreadUntilIdle(); }
        };
    }
    private void choose(int hour, int minute) {
        onView(withId(R.id.pickerHora)).perform(number(hour));
        onView(withId(R.id.pickerMinuto)).perform(number(minute));
    }
    private void checkNumber(int id, int value, int max) {
        onView(withId(id)).check((view, error) -> {
            if (error != null) throw error;
            NumberPicker picker = (NumberPicker)view;
            assertEquals(0, picker.getMinValue()); assertEquals(max, picker.getMaxValue());
            assertEquals(value, picker.getValue());
            assertEquals(ViewGroup.FOCUS_BLOCK_DESCENDANTS, picker.getDescendantFocusability());
            assertEquals(String.format(java.util.Locale.ROOT, "%02d", value), ((EditText)picker.getChildAt(0)).getText().toString());
        });
    }
    private void confirm() { onView(withId(android.R.id.button1)).perform(click()); awaitEditor(); }
    private void awaitTime(AccountSession p, String expected) throws Exception {
        long end = SystemClock.uptimeMillis() + 15_000;
        while (SystemClock.uptimeMillis() < end) {
            JSONArray value = meals(p);
            if (value.length() == 1 && expected.equals(value.getJSONObject(0).getString("time"))) return;
            SystemClock.sleep(100);
        }
        fail("Horário não persistido: " + expected);
    }
    private void awaitClosed(ActivityScenario<?> screen) {
        long end = SystemClock.uptimeMillis() + 15_000;
        while (screen.getState() != androidx.lifecycle.Lifecycle.State.DESTROYED && SystemClock.uptimeMillis() < end)
            SystemClock.sleep(100);
        assertEquals(androidx.lifecycle.Lifecycle.State.DESTROYED, screen.getState());
    }
    private void screenshot(String name) throws Exception {
        File dir = new File(InstrumentationRegistry.getInstrumentation().getTargetContext().getExternalFilesDir(null), "validacao");
        assertTrue(dir.isDirectory() || dir.mkdirs());
        Bitmap image = InstrumentationRegistry.getInstrumentation().getUiAutomation().takeScreenshot();
        assertNotNull(image);
        try (FileOutputStream out = new FileOutputStream(new File(dir, name + ".png"))) { image.compress(Bitmap.CompressFormat.PNG, 100, out); }
        finally { image.recycle(); }
    }
    @Test public void novaRefeicaoExigeConfirmacaoEAceitaMeiaNoite() throws Exception {
        AccountSession p = IntegrationTestSupport.patient(), other = IntegrationTestSupport.patient(), n = IntegrationTestSupport.nutritionist();
        String followUp = link(n, p); link(n, other); IntegrationTestSupport.enter(n);
        try (ActivityScenario<EditarPlanoActivity> screen = ActivityScenario.launch(editor(p))) {
            awaitEditor(); onView(withText(R.string.adicionar_refeicao)).perform(click()); awaitEditor();
            onView(withId(R.id.tvHorario)).check(matches(withText("Horário")));
            onView(withId(R.id.btnAdicionarAlimento)).perform(click());
            onView(withId(R.id.etAlimento)).perform(replaceText("Fruta da madrugada"), closeSoftKeyboard());
            InstrumentationRegistry.getInstrumentation().getUiAutomation().executeAndWaitForEvent(
                    () -> onView(withId(R.id.btnSalvarRefeicao)).perform(click()),
                    event -> event.getText().toString().contains("Selecione o horário da refeição"), 6000);
            assertEquals(0, meals(p).length());
            assertEquals(0, new JSONArray(http("GET", "/api/v1/follow-ups/" + followUp + "/meal-plans", null, n)).length());
            onView(withId(R.id.tvHorario)).perform(click());
            checkNumber(R.id.pickerHora, 0, 23); checkNumber(R.id.pickerMinuto, 0, 59);
            screenshot("seletor-horario");
            onView(withId(R.id.pickerHora)).perform(swipeUp()); SystemClock.sleep(1000);
            checkNumber(R.id.pickerMinuto, 0, 59);
            onView(withId(R.id.pickerHora)).check((v, e) -> assertNotEquals(0, ((NumberPicker)v).getValue()));
            onView(withId(R.id.pickerMinuto)).perform(swipeUp()); SystemClock.sleep(1000);
            onView(withId(R.id.pickerMinuto)).check((v, e) -> assertNotEquals(0, ((NumberPicker)v).getValue()));
            onView(withId(android.R.id.button2)).perform(click());
            onView(withId(R.id.tvHorario)).check(matches(withText("Horário")));
            onView(withId(R.id.tvHorario)).perform(click()); choose(0, 0); confirm();
            screen.recreate(); awaitEditor();
            onView(withId(R.id.tvHorario)).check(matches(withText("00:00")));
            onView(withId(R.id.btnSalvarRefeicao)).perform(click()); awaitTime(p, "00:00:00"); awaitEditor();
            assertEquals(0, meals(other).length());
        }
        IntegrationTestSupport.enter(p);
        try (ActivityScenario<PlanoAlimentarActivity> screen = ActivityScenario.launch(PlanoAlimentarActivity.class)) {
            IntegrationTestSupport.awaitText("00:00 -"); IntegrationTestSupport.awaitText("Fruta da madrugada");
        }
    }
    @Test public void edicaoReabreHorarioSalvoECancelarPreservaValor() throws Exception {
        AccountSession p = IntegrationTestSupport.patient(), n = IntegrationTestSupport.nutritionist();
        String id = new JSONObject(http("POST", "/api/v1/follow-ups/" + link(n, p) + "/meal-plans", null, n)).getString("id");
        http("POST", "/api/v1/meal-plans/" + id + "/save-meal", new JSONObject().put("name", "Ceia").put("time", "08:05:00")
                .put("items", new JSONArray().put(new JSONObject().put("description", "Iogurte"))), n);
        IntegrationTestSupport.enter(n);
        try (ActivityScenario<EditarPlanoActivity> screen = ActivityScenario.launch(editor(p))) {
            awaitEditor(); onView(withId(R.id.tvHorario)).check(matches(withText("08:05"))).perform(click());
            checkNumber(R.id.pickerHora, 8, 23); checkNumber(R.id.pickerMinuto, 5, 59);
            choose(23, 59); confirm();
            onView(withId(R.id.btnSalvarRefeicao)).perform(click()); awaitTime(p, "23:59:00"); awaitEditor();
            screen.recreate(); awaitEditor(); onView(withId(R.id.tvHorario)).perform(click());
            checkNumber(R.id.pickerHora, 23, 23); checkNumber(R.id.pickerMinuto, 59, 59);
            choose(12, 30); onView(withId(android.R.id.button2)).perform(click());
            onView(withId(R.id.tvHorario)).check(matches(withText("23:59")));
        }
        IntegrationTestSupport.enter(p);
        try (ActivityScenario<PlanoAlimentarActivity> screen = ActivityScenario.launch(PlanoAlimentarActivity.class)) {
            IntegrationTestSupport.awaitText("23:59 - Ceia");
        }
    }
    @Test public void telefonePermiteDigitarSubstituirEApagarNoMeio() {
        try (ActivityScenario<CadastroActivity> screen = ActivityScenario.launch(CadastroActivity.class)) {
            onView(withId(R.id.etTelefone)).perform(scrollTo(), typeText("62912345678"), closeSoftKeyboard());
            onView(withId(R.id.etTelefone)).check(matches(withText("(62) 91234-5678")));
            screen.onActivity(a -> ((EditText)a.findViewById(R.id.etTelefone)).setSelection(6, 7));
            onView(withId(R.id.etTelefone)).perform(typeTextIntoFocusedView("8"), closeSoftKeyboard());
            screen.onActivity(a -> {
                EditText field = a.findViewById(R.id.etTelefone);
                assertEquals("(62) 98234-5678", field.getText().toString());
                assertEquals(7, field.getSelectionStart()); field.setSelection(11);
            });
            onView(withId(R.id.etTelefone)).perform(pressKey(KeyEvent.KEYCODE_DEL), closeSoftKeyboard());
            onView(withId(R.id.etTelefone)).check(matches(withText("(62) 9823-5678")));
            screen.onActivity(a -> ((EditText)a.findViewById(R.id.etTelefone)).setSelection(3));
            onView(withId(R.id.etTelefone)).perform(pressKey(KeyEvent.KEYCODE_FORWARD_DEL), closeSoftKeyboard());
            onView(withId(R.id.etTelefone)).check(matches(withText("(62) 8235-678")));
            onView(withId(R.id.etTelefone)).perform(clearText(), typeText("6233334444"), closeSoftKeyboard())
                    .check(matches(withText("(62) 3333-4444")));
            onView(withId(R.id.etTelefone)).perform(replaceText("+55 62 99999-9999"), closeSoftKeyboard())
                    .check(matches(withText("+55 62 99999-9999")));
            onView(withId(R.id.etTelefone)).perform(replaceText("5562999999999"), closeSoftKeyboard())
                    .check(matches(withText("5562999999999")));
            onView(withId(R.id.etTelefone)).perform(clearText()).check(matches(withText("")));
        }
    }
    @Test public void cadastroDosDoisPerfisFormataTelefoneESalvaSomenteDigitos() throws Exception {
        for (Perfil role : Perfil.values()) {
            InstrumentationRegistry.getInstrumentation().runOnMainSync(Sessao::sair);
            String digits = role == Perfil.PACIENTE ? "6233334444" : "62999999999";
            String formatted = role == Perfil.PACIENTE ? "(62) 3333-4444" : "(62) 99999-9999";
            Intent intent = new Intent(InstrumentationRegistry.getInstrumentation().getTargetContext(), CadastroActivity.class)
                    .putExtra(CadastroActivity.EXTRA_PERFIL, role.name());
            try (ActivityScenario<CadastroActivity> screen = ActivityScenario.launch(intent)) {
                onView(withId(R.id.etNome)).perform(scrollTo(), replaceText("Cadastro telefone"));
                onView(withId(R.id.etEmail)).perform(scrollTo(), replaceText(IntegrationTestSupport.email()));
                onView(withId(R.id.etTelefone)).perform(scrollTo(), typeText(digits), closeSoftKeyboard()).check(matches(withText(formatted)));
                onView(withId(R.id.etDocumento)).perform(scrollTo(), replaceText(IntegrationTestSupport.document()));
                onView(withId(R.id.etSenha)).perform(scrollTo(), replaceText(IntegrationTestSupport.PASSWORD), closeSoftKeyboard());
                onView(withId(R.id.btnFinalizar)).perform(scrollTo(), click());
                IntegrationTestSupport.awaitView(role == Perfil.PACIENTE ? R.id.menuPerfil : R.id.layoutPerfil);
                assertEquals(digits, profile(AuthProfileIntegrationTest.session()).getString("phone"));
            }
        }
    }
    @Test public void perfilMantemTelefoneLegadoEBloqueiaApenasDocumento() throws Exception {
        for (Perfil role : Perfil.values()) {
            AccountSession account = role == Perfil.PACIENTE ? IntegrationTestSupport.patient() : IntegrationTestSupport.nutritionist();
            String legacy = role == Perfil.PACIENTE ? "(62)3333-4444" : "+55 62 99999-9999";
            http("PATCH", "/api/v1/me", new JSONObject().put("fullName", account.getNome())
                    .put("email", account.getEmail()).put("phone", legacy), account);
            String document = profile(account).getString("document"); IntegrationTestSupport.enter(account);
            try (ActivityScenario<EditarInformacoesActivity> screen = ActivityScenario.launch(EditarInformacoesActivity.class)) {
                IntegrationTestSupport.awaitEnabled(R.id.etNome);
                onView(withId(R.id.etTelefone)).perform(scrollTo(), closeSoftKeyboard()).check(matches(withText(role == Perfil.PACIENTE ? "(62) 3333-4444" : legacy)));
                onView(withId(R.id.etDocumentoPerfil)).perform(scrollTo()).check(matches(allOf(not(isEnabled()), withText(document))));
                onView(withId(R.id.tvDocumentoSomenteLeitura)).check(matches(withText("Não pode ser alterado")));
                screen.onActivity(a -> {
                    EditText field = a.findViewById(R.id.etDocumentoPerfil);
                    assertFalse(field.isFocusable()); assertFalse(field.isClickable()); assertFalse(field.isLongClickable());
                    assertEquals(a.getColor(R.color.lh_text_secondary), field.getCurrentTextColor());
                    assertTrue(a.findViewById(R.id.etNome).isEnabled()); assertTrue(a.findViewById(R.id.etEmail).isEnabled());
                    assertTrue(a.findViewById(R.id.etTelefone).isEnabled()); assertTrue(a.findViewById(R.id.etDataNascimento).isEnabled());
                    assertTrue(a.findViewById(R.id.etDataNascimento).isClickable());
                });
                screenshot("documento-" + role.name().toLowerCase(java.util.Locale.ROOT));
                onView(withId(R.id.etNome)).perform(scrollTo(), replaceText("Nome com telefone preservado"), closeSoftKeyboard());
                onView(withId(R.id.btnSalvar)).perform(scrollTo(), click());
                awaitClosed(screen);
                assertEquals(legacy, profile(account).getString("phone")); assertEquals(document, profile(account).getString("document"));
            }
            try (ActivityScenario<EditarInformacoesActivity> screen = ActivityScenario.launch(EditarInformacoesActivity.class)) {
                IntegrationTestSupport.awaitEnabled(R.id.etNome);
                onView(withId(R.id.etTelefone)).perform(scrollTo(), replaceText("11988887777"), closeSoftKeyboard())
                        .check(matches(withText("(11) 98888-7777")));
                onView(withId(R.id.btnSalvar)).perform(scrollTo(), click());
                awaitClosed(screen);
                assertEquals("11988887777", profile(account).getString("phone")); assertEquals(document, profile(account).getString("document"));
            }
            try (ActivityScenario<EditarInformacoesActivity> screen = ActivityScenario.launch(EditarInformacoesActivity.class)) {
                IntegrationTestSupport.awaitEnabled(R.id.etNome);
                onView(withId(R.id.etTelefone)).perform(scrollTo()).check(matches(withText("(11) 98888-7777")));
            }
        }
    }
}
