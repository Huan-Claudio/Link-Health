package br.edu.pucgoias.app;

import android.content.Intent;
import android.os.Bundle;

import androidx.appcompat.app.AppCompatActivity;

import br.edu.pucgoias.app.ui.auth.LoginActivity;

/**
 * Ponto de entrada. A tela de login valida a sessao cifrada restaurada pela Application
 * e abre automaticamente a home correspondente quando o token continua valido.
 */
public class MainActivity extends AppCompatActivity {

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        startActivity(new Intent(this, LoginActivity.class));
        finish();
    }
}
