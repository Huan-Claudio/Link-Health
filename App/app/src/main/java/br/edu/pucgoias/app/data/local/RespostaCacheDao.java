package br.edu.pucgoias.app.data.local;

import androidx.annotation.Nullable;
import androidx.room.Dao;
import androidx.room.Insert;
import androidx.room.OnConflictStrategy;
import androidx.room.Query;

/** Operações da tabela respostas_cache. Nunca é chamado na thread principal. */
@Dao
public interface RespostaCacheDao {

    /** Insere ou substitui a resposta guardada para a mesma chave. */
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    void salvar(RespostaCache resposta);

    @Nullable
    @Query("SELECT * FROM respostas_cache WHERE chave = :chave LIMIT 1")
    RespostaCache buscar(String chave);

    @Query("DELETE FROM respostas_cache WHERE salvoEm < :limite")
    int removerAntigas(long limite);

    @Query("DELETE FROM respostas_cache")
    void limpar();
}
