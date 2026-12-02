package br.edu.pucgoias.app.ui.paciente;

import androidx.lifecycle.MutableLiveData;
import androidx.lifecycle.ViewModel;

import br.edu.pucgoias.app.data.remote.ClimaApi;

import java.time.LocalDate;
import java.time.ZoneId;

/**
 * Temperatura de hoje em Goiânia para a dica de hidratação do card de água (R7, Open-Meteo).
 * Consulta no máximo uma vez por dia (o valor fica guardado enquanto o app está aberto). Se a API
 * externa falhar, a dica só não aparece; a meta de água continua sendo a do nutricionista.
 */
public class ClimaViewModel extends ViewModel {

    private static final ZoneId FUSO_GOIANIA = ZoneId.of("America/Sao_Paulo");

    /** Máxima de hoje em °C, arredondada; null enquanto carrega ou se a Open-Meteo não respondeu. */
    public final MutableLiveData<Integer> temperatura = new MutableLiveData<>();

    private static volatile Integer temperaturaGuardada;
    private static volatile LocalDate diaGuardado;
    private volatile boolean carregando;

    /** Chamado no onResume da Home: usa a temperatura já buscada hoje ou consulta a Open-Meteo. */
    public void carregar() {
        LocalDate hoje = LocalDate.now(FUSO_GOIANIA);
        if (hoje.equals(diaGuardado)) {
            temperatura.setValue(temperaturaGuardada);
            return;
        }
        if (carregando) return;
        carregando = true;
        ClimaApi.temperaturaMaximaHoje(
                new ClimaApi.Callback() {
                    @Override
                    public void onSuccess(double temperaturaMaxima) {
                        int graus = (int) Math.round(temperaturaMaxima);
                        temperaturaGuardada = graus;
                        diaGuardado = hoje;
                        carregando = false;
                        temperatura.postValue(graus);
                    }

                    @Override
                    public void onError() {
                        carregando = false;
                        temperatura.postValue(null);
                    }
                });
    }
}
