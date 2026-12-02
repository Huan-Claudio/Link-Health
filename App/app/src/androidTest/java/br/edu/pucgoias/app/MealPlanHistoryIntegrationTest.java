package br.edu.pucgoias.app;

import static androidx.test.espresso.Espresso.onView;
import static androidx.test.espresso.action.ViewActions.*;
import static androidx.test.espresso.assertion.ViewAssertions.*;
import static androidx.test.espresso.matcher.ViewMatchers.*;
import static org.hamcrest.Matchers.*;
import static org.junit.Assert.*;
import android.content.Intent;
import android.os.Build;
import android.os.SystemClock;
import android.view.View;
import android.widget.NumberPicker;
import androidx.test.core.app.ActivityScenario;
import androidx.test.espresso.UiController;
import androidx.test.espresso.ViewAction;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;
import br.edu.pucgoias.app.data.Sessao;
import br.edu.pucgoias.app.data.remote.AccountSession;
import br.edu.pucgoias.app.ui.nutricionista.EditarPlanoActivity;
import br.edu.pucgoias.app.ui.nutricionista.RegistroDiarioActivity;
import br.edu.pucgoias.app.ui.paciente.PlanoAlimentarActivity;
import br.edu.pucgoias.app.util.PatientNavigation;
import java.util.UUID;
import org.hamcrest.Matcher;
import org.json.*;
import org.junit.*;
import org.junit.runner.RunWith;

/** Fluxo real de refeições e diário; usa contas inéditas em um banco separado. */
@RunWith(AndroidJUnit4.class)
public class MealPlanHistoryIntegrationTest {
    private String arg(String name) { return InstrumentationRegistry.getArguments().getString(name,""); }
    @Before public void setup() {
        Assume.assumeTrue("true".equals(arg("mealHistoryTests")));
        if(!"reopen".equals(arg("mealHistoryPhase")))
            InstrumentationRegistry.getInstrumentation().runOnMainSync(Sessao::sair);
        if(Build.VERSION.SDK_INT>=37) InstrumentationRegistry.getInstrumentation().getUiAutomation()
                .grantRuntimePermission("br.edu.pucgoias.app","android.permission.ACCESS_LOCAL_NETWORK");
    }
    @After public void cleanup() {
        if(!"true".equals(arg("keepMealHistorySession")))
            InstrumentationRegistry.getInstrumentation().runOnMainSync(Sessao::sair);
    }
    private String link(AccountSession n,AccountSession p) throws Exception {
        String id=new JSONObject(http("POST","/api/v1/follow-ups",new JSONObject()
                .put("nutritionistId",n.getId()).put("patientId",p.getId()),n)).getString("id");
        http("POST","/api/v1/follow-ups/"+id+"/response",new JSONObject().put("patientId",p.getId()).put("accept",true),p);
        return id;
    }
    private String http(String method,String path,JSONObject body,AccountSession user) throws Exception {
        return IntegrationTestSupport.http(method,path,body,user);
    }
    private JSONObject save(JSONObject plan,JSONObject meal,String name,String food,String time,AccountSession n) throws Exception {
        JSONObject body=new JSONObject().put("name",name).put("time",time)
                .put("items",new JSONArray().put(new JSONObject().put("description",food)));
        if(meal!=null) body.put("mealId",meal.getString("id"));
        return new JSONObject(http("POST","/api/v1/meal-plans/"+plan.getString("id")+"/save-meal",body,n));
    }
    private JSONObject plan(String link,String name,String food,AccountSession n) throws Exception {
        JSONObject draft=new JSONObject(http("POST","/api/v1/follow-ups/"+link+"/meal-plans",null,n));
        return save(draft,null,name,food,"08:00:00",n);
    }
    private JSONObject copy(JSONObject plan,AccountSession n) throws Exception {
        return new JSONObject(http("POST","/api/v1/meal-plans/"+plan.getString("id")+"/copy",null,n));
    }
    private JSONArray records(AccountSession p,String resource) throws Exception {
        return new JSONArray(http("GET","/api/v1/patients/"+p.getId()+"/"+resource,null,p));
    }
    private JSONArray awaitCount(AccountSession p,String resource,int count) throws Exception {
        long end=SystemClock.uptimeMillis()+15000;
        while(SystemClock.uptimeMillis()<end) {
            JSONArray value=records(p,resource);
            if(value.length()==count) return value;
            SystemClock.sleep(100);
        }
        throw new AssertionError("Quantidade esperada em "+resource+": "+count);
    }
    private void awaitCompleted(AccountSession p,boolean expected) throws Exception {
        long end=SystemClock.uptimeMillis()+15000;
        while(SystemClock.uptimeMillis()<end) {
            JSONArray value=records(p,"meal-records");
            if(value.length()==1&&value.getJSONObject(0).getBoolean("completed")==expected) return;
            SystemClock.sleep(100);
        }
        fail("A marcação não foi persistida.");
    }
    private Intent editor(AccountSession p) {
        return PatientNavigation.intent(InstrumentationRegistry.getInstrumentation().getTargetContext(),
                EditarPlanoActivity.class,p.getId(),p.getNome());
    }
    private Intent history(AccountSession p) {
        return PatientNavigation.intent(InstrumentationRegistry.getInstrumentation().getTargetContext(),
                RegistroDiarioActivity.class,p.getId(),p.getNome());
    }
    private void toggle(String id,boolean isDone) {
        onView(allOf(withContentDescription(isDone?"Desmarcar realização":"Marcar como realizada"),
                isDescendantOfA(withTagValue(is("planned-"+id))))).perform(click());
    }
    private void note(String text) {
        onView(withId(R.id.btnRodape)).perform(click());
        onView(withId(R.id.etDialog)).perform(replaceText(text),closeSoftKeyboard());
        onView(withId(android.R.id.button1)).perform(click());
        IntegrationTestSupport.awaitEnabled(R.id.btnRodape);
    }
    private void time(int hour,int minute) {
        onView(withId(R.id.tvHorario)).perform(click());
        onView(withId(R.id.pickerHora)).perform(new ViewAction() {
            public Matcher<View> getConstraints() { return isAssignableFrom(NumberPicker.class); }
            public String getDescription() { return "Selecionar o horário da refeição"; }
            public void perform(UiController ui,View view) {
                ((NumberPicker)view).setValue(hour);ui.loopMainThreadUntilIdle();
            }
        });
        onView(withId(R.id.pickerMinuto)).perform(new ViewAction() {
            public Matcher<View> getConstraints() { return isAssignableFrom(NumberPicker.class); }
            public String getDescription() { return "Selecionar os minutos da refeição"; }
            public void perform(UiController ui,View view) {
                ((NumberPicker)view).setValue(minute);ui.loopMainThreadUntilIdle();
            }
        });
        onView(withId(android.R.id.button1)).perform(click());
        // A troca de horário anima o card: espera o RecyclerView retirar o holder anterior.
        IntegrationTestSupport.await(() -> {
            for(android.app.Activity activity : androidx.test.runner.lifecycle.ActivityLifecycleMonitorRegistry
                    .getInstance().getActivitiesInStage(androidx.test.runner.lifecycle.Stage.RESUMED)) {
                androidx.recyclerview.widget.RecyclerView list=activity.findViewById(R.id.lista);
                if(list!=null && !list.isAnimating() && !list.isComputingLayout()) return true;
            }
            return false;
        });
    }
    private void editFood(String value) {
        onView(withId(R.id.etAlimento)).perform(replaceText(value));
        InstrumentationRegistry.getInstrumentation().runOnMainSync(() -> {
            for(android.app.Activity activity : androidx.test.runner.lifecycle.ActivityLifecycleMonitorRegistry
                    .getInstance().getActivitiesInStage(androidx.test.runner.lifecycle.Stage.RESUMED)) {
                View input=activity.findViewById(R.id.etAlimento);
                if(input!=null) {
                    ((android.view.inputmethod.InputMethodManager)activity.getSystemService(
                            android.content.Context.INPUT_METHOD_SERVICE)).hideSoftInputFromWindow(input.getWindowToken(),0);
                    input.clearFocus();
                }
            }
        });
    }
    private ViewAction clickVisibleDelete() {
        // O estilo existente desloca a lixeira 6dp para a borda; seu centro continua tocável.
        return new ViewAction() {
            public Matcher<View> getConstraints() { return allOf(isDisplayingAtLeast(60),isEnabled()); }
            public String getDescription() { return "Tocar no centro visível da lixeira"; }
            public void perform(UiController ui,View view) { click().perform(ui,view); }
        };
    }
    @Test public void nutricionistaIncluiEditaERemoveUltimaRefeicaoPelaTela() throws Exception {
        AccountSession p=IntegrationTestSupport.patient(),p2=IntegrationTestSupport.patient(),n=IntegrationTestSupport.nutritionist();
        link(n,p);link(n,p2);IntegrationTestSupport.enter(n);
        try(ActivityScenario<EditarPlanoActivity> screen=ActivityScenario.launch(editor(p))) {
            IntegrationTestSupport.awaitText("+ Adicionar Refeição");
            // O botão já existe durante a consulta; aguarda a conclusão do ViewModel.
            IntegrationTestSupport.await(() -> {
                androidx.recyclerview.widget.RecyclerView list=((EditarPlanoActivity)
                        androidx.test.runner.lifecycle.ActivityLifecycleMonitorRegistry.getInstance()
                                .getActivitiesInStage(androidx.test.runner.lifecycle.Stage.RESUMED).iterator().next()).findViewById(R.id.lista);
                return list.getAdapter().getItemCount()==1;
            });
            onView(withText(R.string.adicionar_refeicao)).perform(click());
            onView(withId(R.id.btnAdicionarAlimento)).perform(click());
            editFood("Pão da interface");
            time(8,15);
            onView(withId(R.id.btnSalvarRefeicao)).perform(click());
            assertEquals("08:15:00",awaitCount(p,"planned-meals",1).getJSONObject(0).getString("time"));
            IntegrationTestSupport.awaitText("Salvo");
            editFood("Aveia da interface");
            time(9,30);
            onView(withId(R.id.btnSalvarRefeicao)).perform(click());
            IntegrationTestSupport.awaitText("Salvo");
            IntegrationTestSupport.awaitText("Aveia da interface");
            assertEquals("09:30:00",records(p,"planned-meals").getJSONObject(0).getString("time"));
            assertEquals(0,records(p2,"planned-meals").length());
            IntegrationTestSupport.await(() -> {
                for(android.app.Activity activity : androidx.test.runner.lifecycle.ActivityLifecycleMonitorRegistry
                        .getInstance().getActivitiesInStage(androidx.test.runner.lifecycle.Stage.RESUMED)) {
                    androidx.recyclerview.widget.RecyclerView list=activity.findViewById(R.id.lista);
                    if(list!=null && list.getScrollState()==androidx.recyclerview.widget.RecyclerView.SCROLL_STATE_IDLE
                            && !list.isAnimating() && !list.hasPendingAdapterUpdates()) return true;
                }
                return false;
            });
            onView(withId(R.id.btnRemoverRefeicao)).perform(clickVisibleDelete());
            IntegrationTestSupport.awaitDialogText("A refeição e os alimentos dela serão removidos do plano.");
            onView(withId(android.R.id.button1)).perform(click());
            awaitCount(p,"planned-meals",0);
            screen.recreate();
            IntegrationTestSupport.awaitText("+ Adicionar Refeição");
        }
    }
    @Test public void pacienteMarcaDesmarcaMantemObservacaoEEditaOuLimpaAnotacao() throws Exception {
        AccountSession p=IntegrationTestSupport.patient(),n=IntegrationTestSupport.nutritionist();
        plan(link(n,p),"Café","Pão",n);IntegrationTestSupport.enter(p);
        String id=records(p,"planned-meals").getJSONObject(0).getString("id");
        try(ActivityScenario<PlanoAlimentarActivity> screen=ActivityScenario.launch(PlanoAlimentarActivity.class)) {
            IntegrationTestSupport.awaitEnabled(R.id.btnRodape);toggle(id,false);awaitCompleted(p,true);
            JSONObject record=records(p,"meal-records").getJSONObject(0);
            http("PATCH","/api/v1/patients/"+p.getId()+"/meal-records/"+record.getString("id"),
                    new JSONObject().put("notes","Comi menos pão"),p);
            IntegrationTestSupport.awaitEnabled(R.id.btnRodape);screen.recreate();
            IntegrationTestSupport.awaitEnabled(R.id.btnRodape);toggle(id,true);awaitCompleted(p,false);
            IntegrationTestSupport.awaitEnabled(R.id.btnRodape);note("Comi fruta a mais");
            screen.recreate();IntegrationTestSupport.awaitEnabled(R.id.btnRodape);
            onView(withId(R.id.btnRodape)).perform(click());
            onView(withId(R.id.etDialog)).check(matches(withText("Comi fruta a mais")));
            onView(withId(android.R.id.button2)).perform(click());
        }
        try(ActivityScenario<RegistroDiarioActivity> screen=ActivityScenario.launch(history(p))) {
            IntegrationTestSupport.awaitText("Comi fruta a mais");
            IntegrationTestSupport.awaitText("Comi menos pão");
            onView(withContentDescription(R.string.refeicao_nao_feita)).check(matches(isDisplayed()));
        }
        try(ActivityScenario<PlanoAlimentarActivity> screen=ActivityScenario.launch(PlanoAlimentarActivity.class)) {
            IntegrationTestSupport.awaitEnabled(R.id.btnRodape);note("");
            assertEquals("",records(p,"daily-notes").getJSONObject(0).getString("notes"));
            assertEquals("Comi menos pão",records(p,"meal-records").getJSONObject(0).getString("notes"));
            toggle(id,false);awaitCompleted(p,true);
        }
    }
    @Test public void retornoAoPlanoMostraAlteracaoDoNutricionistaSemPerderMarcacao() throws Exception {
        AccountSession p=IntegrationTestSupport.patient(),n=IntegrationTestSupport.nutritionist();
        JSONObject plan=plan(link(n,p),"Café antigo","Pão antigo",n);IntegrationTestSupport.enter(p);
        String id=records(p,"planned-meals").getJSONObject(0).getString("id");
        try(ActivityScenario<PlanoAlimentarActivity> screen=ActivityScenario.launch(PlanoAlimentarActivity.class)) {
            IntegrationTestSupport.awaitEnabled(R.id.btnRodape);toggle(id,false);awaitCompleted(p,true);
            screen.onActivity(a -> a.startActivity(history(p)));
            IntegrationTestSupport.awaitText("Nenhuma anotação neste dia.");
            JSONObject copy=copy(plan,n);plan=save(copy,copy.getJSONArray("meals").getJSONObject(0),"Café atualizado","Aveia atualizada","09:45:00",n);
            androidx.test.espresso.Espresso.pressBack();
            IntegrationTestSupport.awaitText("09:45 - Café atualizado");
            IntegrationTestSupport.awaitText("Aveia atualizada");IntegrationTestSupport.awaitEnabled(R.id.btnRodape);
            String newId=records(p,"planned-meals").getJSONObject(0).getString("id");
            toggle(newId,true);awaitCompleted(p,false);
            assertEquals(1,records(p,"meal-records").length());
        }
    }
    @Test public void historicoDosDoisPerfisIgnoraRascunhoEIncluiRegistroAnterior() throws Exception {
        AccountSession p=IntegrationTestSupport.patient(),n=IntegrationTestSupport.nutritionist();
        JSONObject published=plan(link(n,p),"Café publicado","Alimento publicado",n);
        JSONObject draft=copy(published,n),meal=draft.getJSONArray("meals").getJSONObject(0);
        http("PUT","/api/v1/meal-plans/"+draft.getString("id")+"/meals/"+meal.getString("id"),
                new JSONObject().put("name","Rascunho invisível").put("time","10:00:00"),n);
        http("POST","/api/v1/patients/"+p.getId()+"/meal-records",new JSONObject()
                .put("mealName","Refeição antiga registrada").put("consumedAt","2020-01-01T15:00:00Z")
                .put("notes","Observação antiga preservada"),p);
        for(AccountSession account:new AccountSession[]{p,n}) {
            IntegrationTestSupport.enter(account);
            try(ActivityScenario<RegistroDiarioActivity> screen=ActivityScenario.launch(history(p))) {
                IntegrationTestSupport.awaitText("Café publicado");
                onView(withText("Rascunho invisível")).check(doesNotExist());
                // Dois dias: o atual usa o plano publicado; o antigo contém só o registro conhecido.
                assertEquals(2,records(p,"records-history").length());
                onView(withId(R.id.lista)).perform(swipeUp());
                IntegrationTestSupport.awaitText("Refeição antiga registrada");
                IntegrationTestSupport.awaitText("Observação antiga preservada");
            }
        }
    }
    @Test public void faseDaPersistenciaAposEncerrarProcessoEReiniciarApi() throws Exception {
        Assume.assumeTrue(!arg("mealHistoryPhase").isEmpty());
        if("prepare".equals(arg("mealHistoryPhase"))) {
            AccountSession p=IntegrationTestSupport.patient(),n=IntegrationTestSupport.nutritionist();
            plan(link(n,p),"Café persistente","Alimento persistente",n);IntegrationTestSupport.enter(p);
            String id=records(p,"planned-meals").getJSONObject(0).getString("id");
            try(ActivityScenario<PlanoAlimentarActivity> screen=ActivityScenario.launch(PlanoAlimentarActivity.class)) {
                IntegrationTestSupport.awaitEnabled(R.id.btnRodape);toggle(id,false);awaitCompleted(p,true);
                IntegrationTestSupport.awaitEnabled(R.id.btnRodape);note("Anotação persistente");
            }
        } else if("reopen".equals(arg("mealHistoryPhase"))) {
            assertTrue(Sessao.temSessaoRemota());
            try(ActivityScenario<MainActivity> screen=ActivityScenario.launch(MainActivity.class)) {
                IntegrationTestSupport.awaitView(R.id.menuPerfil);
            }
            try(ActivityScenario<PlanoAlimentarActivity> screen=ActivityScenario.launch(PlanoAlimentarActivity.class)) {
                IntegrationTestSupport.awaitText("Café persistente");IntegrationTestSupport.awaitEnabled(R.id.btnRodape);
                onView(withContentDescription("Desmarcar realização")).check(matches(isDisplayed()));
                onView(withId(R.id.btnRodape)).perform(click());
                onView(withId(R.id.etDialog)).check(matches(withText("Anotação persistente")));
                onView(withId(android.R.id.button2)).perform(click());
            }
            try(ActivityScenario<RegistroDiarioActivity> screen=ActivityScenario.launch(RegistroDiarioActivity.class)) {
                IntegrationTestSupport.awaitText("Anotação persistente");
                onView(withContentDescription(R.string.refeicao_feita)).check(matches(isDisplayed()));
            }
        } else fail("Fase desconhecida.");
    }
}
