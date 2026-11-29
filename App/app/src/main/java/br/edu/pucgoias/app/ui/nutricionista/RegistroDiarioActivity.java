package br.edu.pucgoias.app.ui.nutricionista;

import android.os.Bundle;
import androidx.lifecycle.ViewModelProvider;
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
import br.edu.pucgoias.app.model.Perfil;
import br.edu.pucgoias.app.ui.adapter.PlanoStatusAdapter;
import br.edu.pucgoias.app.ui.adapter.RegistroDiaAdapter;
import br.edu.pucgoias.app.ui.comum.RecordFormatting;
import br.edu.pucgoias.app.ui.comum.RecordsViewModel;
import br.edu.pucgoias.app.util.PatientNavigation;
import org.json.JSONArray;
import org.json.JSONObject;

/** Os dois perfis consultam o mesmo histórico por data, resolvido pelo servidor. */
public class RegistroDiarioActivity extends BaseActivity {
    private RecordsViewModel vm;
    private PlanoStatusAdapter status;
    private RegistroDiaAdapter adapter;
    private final List<RegistroDiaAdapter.Dia> dias = new ArrayList<>();

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        if (sessaoExpirada()) return;
        UUID patient = PatientNavigation.patientId(getIntent());
        if (patient == null) {
            fecharPacienteNaoEncontrado();
            return;
        }
        ActivityListaSimplesBinding binding = ActivityListaSimplesBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());
        configurarHeader(binding.header, Sessao.getPerfil() == Perfil.PACIENTE
                ? R.string.meu_registro_diario : R.string.registro_diario);
        vm = new ViewModelProvider(this).get(RecordsViewModel.class);
        status = new PlanoStatusAdapter(() -> vm.reload());
        adapter = new RegistroDiaAdapter(dias);
        binding.lista.setLayoutManager(new LinearLayoutManager(this));
        binding.lista.setAdapter(new ConcatAdapter(status, adapter));
        vm.changes.observe(this, ignorado -> render());
        vm.configure(patient, Sessao.getAccessToken(), true, RecordsApi.HISTORY);
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (vm != null) vm.reload();
    }

    private void render() {
        if (vm.loading > 0) {
            if (dias.isEmpty()) status.mostrar(getString(R.string.registros_carregando), "");
            return;
        }
        montarDias();
        adapter.notifyDataSetChanged();
        if (!vm.error.isEmpty()) {
            status.mostrar(getString(R.string.plano_status_erro),
                    vm.error + "\n" + getString(R.string.toque_tentar_novamente));
        } else if (dias.isEmpty()) {
            status.mostrar(getString(R.string.registros_vazio_titulo),
                    getString(R.string.registros_vazio_msg));
        } else {
            status.ocultar();
        }
    }

    private void montarDias() {
        dias.clear();
        JSONObject resumo = vm.summary;
        Integer meta = resumo == null || resumo.isNull("waterGoalMilliliters")
                ? null : resumo.optInt("waterGoalMilliliters");
        JSONArray historico = vm.items(RecordsApi.HISTORY);
        for (int i = 0; i < historico.length(); i++) {
            JSONObject dia = historico.optJSONObject(i);
            if (dia == null) continue;
            List<RegistroDiaAdapter.Refeicao> refeicoes = new ArrayList<>();
            JSONArray meals = dia.optJSONArray("meals");
            for (int k = 0; meals != null && k < meals.length(); k++) {
                JSONObject meal = meals.optJSONObject(k);
                if (meal == null) continue;
                List<String> alimentos = new ArrayList<>();
                JSONArray foods = meal.optJSONArray("foods");
                for (int j = 0; foods != null && j < foods.length(); j++) alimentos.add(foods.optString(j));
                refeicoes.add(new RegistroDiaAdapter.Refeicao(meal.optString("name"),
                        meal.optBoolean("completed"), alimentos));
            }
            dias.add(new RegistroDiaAdapter.Dia(RecordFormatting.date(dia.optString("date")),
                    dia.optLong("waterMilliliters"), meta, refeicoes, RecordFormatting.value(dia, "notes")));
        }
    }
}
