package br.edu.pucgoias.app;

import android.app.Application;
import br.edu.pucgoias.app.data.Sessao;

public class LinkHealthApplication extends Application {
    @Override public void onCreate() {
        super.onCreate();
        Sessao.inicializar(this);
        br.edu.pucgoias.app.data.SessionRevocations.initialize(this);
        br.edu.pucgoias.app.data.SessionRevocations.flush();
        br.edu.pucgoias.app.reminders.MealReminders.get(this);
    }
}
