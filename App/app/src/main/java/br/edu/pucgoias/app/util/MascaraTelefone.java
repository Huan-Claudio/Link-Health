package br.edu.pucgoias.app.util;

import android.text.Editable;
import android.text.Selection;
import android.text.TextWatcher;
import android.widget.EditText;

/** Máscara com cursor por posição de dígito e exclusão contínua ao atravessar os separadores. */
public final class MascaraTelefone implements TextWatcher {
    private boolean formatting;
    private String previous = "";
    private int start, removed, inserted, oldStart, oldEnd;

    private MascaraTelefone() { }

    public static void aplicar(EditText field) {
        field.addTextChangedListener(new MascaraTelefone());
        String current = field.getText().toString();
        String formatted = TelefoneBrasileiro.formatar(current);
        if (!current.equals(formatted)) field.setText(formatted);
    }

    @Override public void beforeTextChanged(CharSequence text, int start, int count, int after) {
        if (formatting) return;
        previous = text.toString(); this.start = start; removed = count; inserted = after;
        oldStart = Selection.getSelectionStart(text); oldEnd = Selection.getSelectionEnd(text);
    }
    @Override public void onTextChanged(CharSequence text, int start, int before, int count) { }

    @Override public void afterTextChanged(Editable text) {
        if (formatting || !TelefoneBrasileiro.nacional(text.toString())) return;
        String current = text.toString(), number = TelefoneBrasileiro.digitos(current);
        int selectionStart = Selection.getSelectionStart(text), selectionEnd = Selection.getSelectionEnd(text);
        if (selectionStart < 0) selectionStart = current.length();
        if (selectionEnd < 0) selectionEnd = selectionStart;
        int first = TelefoneBrasileiro.contarAte(current, selectionStart);
        int last = TelefoneBrasileiro.contarAte(current, selectionEnd);

        // Apagar só um parêntese/espaço/hífen não pode prender o cursor na máscara.
        if (removed == 1 && inserted == 0 && oldStart >= 0 && oldStart == oldEnd
                && TelefoneBrasileiro.nacional(previous) && number.equals(TelefoneBrasileiro.digitos(previous))) {
            int index = TelefoneBrasileiro.contarAte(previous, start) - (start < oldStart ? 1 : 0);
            if (index >= 0 && index < number.length()) {
                number = number.substring(0, index) + number.substring(index + 1);
                first = last = index;
            }
        }
        String formatted = TelefoneBrasileiro.formatar(number);
        if (formatted.equals(current)) return;
        formatting = true;
        try {
            text.replace(0, text.length(), formatted);
            Selection.setSelection(text, TelefoneBrasileiro.posicao(formatted, first), TelefoneBrasileiro.posicao(formatted, last));
        } finally { formatting = false; }
    }
}
