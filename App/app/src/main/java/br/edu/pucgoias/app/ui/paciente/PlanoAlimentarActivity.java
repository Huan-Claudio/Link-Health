package br.edu.pucgoias.app.ui.paciente;

import android.os.Bundle;
import android.text.InputType;
import android.view.View;

import androidx.appcompat.app.AlertDialog;
import androidx.lifecycle.ViewModelProvider;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import androidx.recyclerview.widget.ConcatAdapter;
import androidx.recyclerview.widget.LinearLayoutManager;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import br.edu.pucgoias.app.BaseActivity;
import br.edu.pucgoias.app.R;
import br.edu.pucgoias.app.data.Sessao;
import br.edu.pucgoias.app.data.remote.RecordsApi;
import br.edu.pucgoias.app.databinding.ActivityListaSimplesBinding;
import br.edu.pucgoias.app.databinding.DialogInputBinding;
import br.edu.pucgoias.app.model.Perfil;
import br.edu.pucgoias.app.ui.adapter.PlanoStatusAdapter;
import br.edu.pucgoias.app.ui.adapter.RefeicaoPacienteAdapter;
import br.edu.pucgoias.app.ui.adapter.ShoppingMessageAdapter;
import br.edu.pucgoias.app.ui.comum.RecordFormatting;
import br.edu.pucgoias.app.ui.comum.RecordsViewModel;
import br.edu.pucgoias.app.util.PatientNavigation;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

/**
 * Figma: "Meu Plano Alimentar" (layout activity_lista_simples.xml + RecyclerView).
 * Um card por refeição do plano publicado (horário, nome e alimentos); tocar no card marca ou
 * desmarca a refeição como feita hoje. O botão do rodapé "Adicionar anotação" grava a anotação
 * do dia, que aparece em "Anotações do dia" no Registro diário.
 */
public class PlanoAlimentarActivity extends BaseActivity {

    private ActivityListaSimplesBinding binding;
    private RecordsViewModel vm;
    private PlanoStatusAdapter status;
    private RefeicaoPacienteAdapter adapter;
    /** Erro em texto simples no topo (mesmo formato da Lista de compras); só entra na lista quando há erro. */
    private ShoppingMessageAdapter mensagemErro;
    private ConcatAdapter lista;
    private boolean erroVisivel;
    private boolean own;

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        if (sessaoExpirada()) return;
        UUID patient = PatientNavigation.patientId(getIntent());
        if (patient == null) {
            fecharPacienteNaoEncontrado();
            return;
        }
        own = Sessao.getPerfil() == Perfil.PACIENTE;
        binding = ActivityListaSimplesBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());
        configurarHeader(binding.header, R.string.meu_plano_alimentar);

        vm = new ViewModelProvider(this).get(RecordsViewModel.class);
        status = new PlanoStatusAdapter(() -> vm.reload());
        adapter = new RefeicaoPacienteAdapter(this::alternar);
        binding.lista.setLayoutManager(new LinearLayoutManager(this));
        mensagemErro = new ShoppingMessageAdapter(() -> vm.reload());
        lista = new ConcatAdapter(status, adapter);
        binding.lista.setAdapter(lista);

        // Rodapé: "Adicionar anotação" (só o próprio paciente escreve a anotação do dia).
        binding.btnRodape.setText(R.string.adicionar_anotacao);
        binding.btnRodape.setVisibility(own ? View.VISIBLE : View.GONE);
        binding.btnRodape.setOnClickListener(v -> abrirAnotacao());

        vm.changes.observe(this, ignorado -> render());
        vm.configure(patient, Sessao.getAccessToken(), false, RecordsApi.PLAN, RecordsApi.MEALS, RecordsApi.DAILY_NOTES);
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (vm != null) vm.reload();
        if (Sessao.temSessaoRemota()) br.edu.pucgoias.app.reminders.MealReminders.get(this).refresh(true,null);
    }

    private void render() {
        JSONArray plano = vm.items(RecordsApi.PLAN);
        List<RefeicaoPacienteAdapter.Item> itens = new ArrayList<>();
        for (int i = 0; i < plano.length(); i++) {
            JSONObject meal = plano.optJSONObject(i);
            if (meal == null) continue;
            String id = meal.optString("id");
            StringBuilder alimentos = new StringBuilder();
            JSONArray foods = meal.optJSONArray("foods");
            for (int j = 0; foods != null && j < foods.length(); j++) {
                if (alimentos.length() > 0) alimentos.append('\n');
                alimentos.append("• ").append(foods.optString(j));
            }
            String horario = meal.optString("time", "");
            if (horario.length() >= 5) horario = horario.substring(0, 5);
            String nome = meal.optString("name");
            itens.add(new RefeicaoPacienteAdapter.Item(id, horario + " - " + nome,
                    alimentos.toString(), realizadaHoje(meal)));
        }
        adapter.atualizar(itens, own && podeGravar());
        binding.btnRodape.setEnabled(podeGravar());

        // Erro (ex.: sem conexão com a API): mensagem simples no topo, como na Lista de compras.
        mostrarErro(vm.error.isEmpty() ? ""
                : vm.error + " " + getString(R.string.toque_tentar_novamente));
        if (vm.loading > 0 && itens.isEmpty()) {
            status.mostrar(getString(R.string.plano_carregando), "");
        } else if (vm.loading == 0 && itens.isEmpty() && vm.error.isEmpty()) {
            status.mostrar(getString(R.string.plano_paciente_vazio),
                    getString(R.string.plano_paciente_vazio_msg));
        } else {
            status.ocultar();
        }

        if (!vm.message.isEmpty()) {
            toast(vm.message);
            vm.message = "";
        }
    }

    /** Mostra (ou tira) a mensagem de erro no topo da lista; tocar nela tenta carregar de novo. */
    private void mostrarErro(String texto) {
        if (texto.isEmpty()) {
            if (erroVisivel) {
                lista.removeAdapter(mensagemErro);
                erroVisivel = false;
            }
            return;
        }
        mensagemErro.update(texto);
        if (!erroVisivel) {
            lista.addAdapter(0, mensagemErro);
            erroVisivel = true;
        }
    }

    private boolean podeGravar() {
        return vm.ready() && vm.error.isEmpty();
    }

    /** O estado é idempotente e usa a identidade da refeição, inclusive entre versões do plano. */
    private void alternar(RefeicaoPacienteAdapter.Item item) {
        if (!own || !podeGravar()) return;
        try {
            vm.save(RecordsApi.MEAL_COMPLETIONS, null, new JSONObject()
                    .put("plannedMealId", item.id)
                    .put("date", RecordFormatting.todayDate().toString())
                    .put("completed", !item.feita));
        } catch (JSONException e) {
            vm.report("Não foi possível preparar o registro.");
        }
    }

    private void abrirAnotacao() {
        if (!podeGravar()) return;
        String atual = "";
        JSONArray notas = vm.items(RecordsApi.DAILY_NOTES);
        for (int i = 0; i < notas.length(); i++) {
            JSONObject nota = notas.optJSONObject(i);
            if (nota != null && RecordFormatting.todayDate().toString().equals(nota.optString("date"))) {
                atual = RecordFormatting.value(nota, "notes");
                break;
            }
        }
        DialogInputBinding campo = DialogInputBinding.inflate(getLayoutInflater());
        campo.etDialog.setHint(R.string.anotacao_hint);
        campo.etDialog.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE
                | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
        campo.etDialog.setText(atual);
        campo.etDialog.setSelection(atual.length());
        AlertDialog dialog = new MaterialAlertDialogBuilder(this)
                .setTitle(R.string.anotacao_do_dia_titulo)
                .setView(campo.getRoot())
                .setNegativeButton(R.string.cancelar, null)
                .setPositiveButton(R.string.salvar, null)
                .create();
        registrarDialog(dialog);
        dialog.setOnShowListener(ignored -> dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
            String texto = campo.etDialog.getText().toString().trim();
            if (texto.length() > 500) {
                toast(R.string.anotacao_muito_longa);
                return;
            }
            try {
                vm.save(RecordsApi.DAILY_NOTES, null, new JSONObject()
                        .put("date", RecordFormatting.todayDate().toString()).put("notes", texto));
                dialog.dismiss();
            } catch (JSONException e) {
                vm.report("Não foi possível preparar a anotação.");
            }
        }));
        dialog.show();
    }

    private boolean realizadaHoje(JSONObject meal) {
        JSONArray registros = vm.items(RecordsApi.MEALS);
        for (int i = 0; i < registros.length(); i++) {
            JSONObject r = registros.optJSONObject(i);
            if (r == null || !RecordFormatting.today(r.optString("consumedAt"))) continue;
            String logical = RecordFormatting.value(meal, "logicalId");
            if ((!logical.isEmpty() && logical.equals(RecordFormatting.value(r, "logicalMealId")))
                    || meal.optString("id").equals(RecordFormatting.value(r, "mealPlanItemId"))) {
                return r.optBoolean("completed", true);
            }
        }
        return false;
    }
}
