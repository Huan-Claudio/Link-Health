package br.edu.pucgoias.app.util;

import static org.junit.Assert.*;
import org.junit.Test;

public class TelefoneBrasileiroTest {
    @Test public void distingueFixoECelularSemAcrescentarNonoDigito() {
        assertEquals("(62) 3333-4444", TelefoneBrasileiro.formatar("6233334444"));
        assertEquals("(62) 99999-9999", TelefoneBrasileiro.formatar("62999999999"));
        assertEquals("(11) 8888-7777", TelefoneBrasileiro.formatar("1188887777"));
    }
    @Test public void mascaraParcialNaoCompletaNumero() {
        String number = "62999999999";
        for (int i = 0; i <= number.length(); i++) {
            String partial = number.substring(0, i), formatted = TelefoneBrasileiro.formatar(partial);
            assertEquals(partial, TelefoneBrasileiro.digitos(formatted));
            assertEquals(formatted, TelefoneBrasileiro.formatar(formatted));
        }
        assertEquals("", TelefoneBrasileiro.formatar(null));
    }
    @Test public void preservaInternacionaisNumerosLongosELegados() {
        for (String value : new String[]{"+55 62 99999-9999", "5562999999999", "+1 202 555 0100", "ramal 123"}) {
            assertEquals(value, TelefoneBrasileiro.formatar(value));
            assertEquals(value, TelefoneBrasileiro.paraSalvar(value, ""));
        }
    }
    @Test public void salvaNumerosNovosComoDigitosEMantemRepresentacaoAnteriorSemEdicao() {
        assertEquals("62999999999", TelefoneBrasileiro.paraSalvar("(62) 99999-9999", ""));
        assertEquals("6233334444", TelefoneBrasileiro.paraSalvar("(62) 3333-4444", "6233334444"));
        assertEquals("(62)3333-4444", TelefoneBrasileiro.paraSalvar("(62) 3333-4444", "(62)3333-4444"));
        assertEquals("11988887777", TelefoneBrasileiro.paraSalvar("(11) 98888-7777", "(62)3333-4444"));
        assertEquals("", TelefoneBrasileiro.paraSalvar("", "6233334444"));
    }
    @Test public void reposicionaCursorPelaContagemDeDigitos() {
        String value = "(62) 3333-4444";
        assertEquals(3, TelefoneBrasileiro.posicao(value, 2));
        assertEquals(9, TelefoneBrasileiro.posicao(value, 6));
        assertEquals(6, TelefoneBrasileiro.contarAte(value, 10));
        assertEquals(value.length(), TelefoneBrasileiro.posicao(value, 10));
    }
}
