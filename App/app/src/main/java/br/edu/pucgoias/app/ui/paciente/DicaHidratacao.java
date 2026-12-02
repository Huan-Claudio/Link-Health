package br.edu.pucgoias.app.ui.paciente;

import androidx.annotation.StringRes;

import br.edu.pucgoias.app.R;

/**
 * Frase da dica de hidratação conforme a temperatura de hoje em Goiânia (R7, Open-Meteo).
 * É só uma dica: a meta de água continua sendo a definida pelo nutricionista.
 */
public final class DicaHidratacao {

    private DicaHidratacao() {}

    /** Texto (com %1$d = temperatura) para a máxima do dia, em °C. */
    @StringRes
    public static int frase(int graus) {
        if (graus >= 35) return R.string.clima_calor_intenso;
        if (graus >= 30) return R.string.clima_calor;
        if (graus >= 25) return R.string.clima_quente;
        if (graus >= 20) return R.string.clima_ameno;
        return R.string.clima_frio;
    }
}
