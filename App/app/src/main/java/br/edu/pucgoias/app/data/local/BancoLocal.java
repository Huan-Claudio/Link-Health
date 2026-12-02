package br.edu.pucgoias.app.data.local;

import android.content.Context;

import androidx.annotation.Nullable;
import androidx.room.Database;
import androidx.room.Room;
import androidx.room.RoomDatabase;

/** Banco SQLite do aparelho (Room), aberto uma única vez para todo o app (Singleton). */
@Database(entities = {RespostaCache.class}, version = 1, exportSchema = false)
public abstract class BancoLocal extends RoomDatabase {

    static final String NOME_ARQUIVO = "link_health_local.db";

    private static volatile BancoLocal instancia;

    public abstract RespostaCacheDao respostas();

    public static BancoLocal obter(Context context) {
        if (instancia == null) {
            synchronized (BancoLocal.class) {
                if (instancia == null) {
                    instancia = Room.databaseBuilder(
                                    context.getApplicationContext(), BancoLocal.class, NOME_ARQUIVO)
                            .build();
                }
            }
        }
        return instancia;
    }

    /** Banco já aberto pela Application, ou null antes disso. */
    @Nullable
    static BancoLocal atual() {
        return instancia;
    }
}
