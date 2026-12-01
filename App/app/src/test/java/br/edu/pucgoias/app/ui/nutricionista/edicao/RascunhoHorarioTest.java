package br.edu.pucgoias.app.ui.nutricionista.edicao;
import static org.junit.Assert.*;
import org.junit.Test;

public class RascunhoHorarioTest {
    @Test public void rascunhoPodeComecarSemHorario() {
        assertEquals("", new RascunhoRefeicao("Café", "").horario);
        assertEquals("", new RascunhoRefeicao("Café", null).horario);
    }
    @Test public void horarioInvalidoNaoViraMeiaNoite() {
        for (String time : new String[]{null, "", "invalido", "25:00:00", "12:99:00"}) assertEquals("", RascunhoRefeicao.horarioCurto(time));
    }
    @Test public void horarioSalvoPreservaMeiaNoiteEFormato24Horas() {
        assertEquals("00:00", RascunhoRefeicao.horarioCurto("00:00:00"));
        assertEquals("23:59", RascunhoRefeicao.horarioCurto("23:59:00"));
        assertEquals("08:05", RascunhoRefeicao.horarioCurto("08:05"));
    }
}
