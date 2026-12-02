package br.edu.pucgoias.app;

import android.app.Application;
import br.edu.pucgoias.app.data.Sessao;

public class LinkHealthApplication extends Application {
    @Override public void onCreate() {
        super.onCreate();
        // Banco local (Room) antes da sessão: ao sair da conta os dados salvos são apagados.
        br.edu.pucgoias.app.data.local.CacheLocal.inicializar(this);
        Sessao.inicializar(this);
        br.edu.pucgoias.app.data.SessionRevocations.initialize(this);
        br.edu.pucgoias.app.data.SessionRevocations.flush();
        br.edu.pucgoias.app.reminders.MealReminders.get(this);
    }
}
