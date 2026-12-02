package br.edu.pucgoias.app.ui.paciente;
import static org.junit.Assert.assertEquals;
import org.junit.Test;
import br.edu.pucgoias.app.R;

public class DicaHidratacaoTest {
    @Test public void fraseAcompanhaATemperaturaDoDia() {
        assertEquals(R.string.clima_calor_intenso, DicaHidratacao.frase(38));
        assertEquals(R.string.clima_calor_intenso, DicaHidratacao.frase(35));
        assertEquals(R.string.clima_calor, DicaHidratacao.frase(34));
        assertEquals(R.string.clima_calor, DicaHidratacao.frase(30));
        assertEquals(R.string.clima_quente, DicaHidratacao.frase(29));
        assertEquals(R.string.clima_quente, DicaHidratacao.frase(25));
        assertEquals(R.string.clima_ameno, DicaHidratacao.frase(24));
        assertEquals(R.string.clima_ameno, DicaHidratacao.frase(20));
        assertEquals(R.string.clima_frio, DicaHidratacao.frase(19));
        assertEquals(R.string.clima_frio, DicaHidratacao.frase(8));
    }
}
