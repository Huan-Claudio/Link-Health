package br.edu.pucgoias.app.data.local;

import androidx.annotation.NonNull;
import androidx.room.Entity;
import androidx.room.PrimaryKey;

/**
 * Tabela do banco local (Room): a última resposta de cada consulta à API, por conta.
 * chave = id do usuário + caminho da consulta (ex.: ".../api/v1/patients/{id}/planned-meals").
 */
@Entity(tableName = "respostas_cache")
public class RespostaCache {

    @PrimaryKey
    @NonNull
    public String chave;

    /** JSON devolvido pela API. */
    @NonNull
    public String corpo;

    /** Quando foi salva (milissegundos), usado para apagar respostas antigas. */
    public long salvoEm;

    public RespostaCache(@NonNull String chave, @NonNull String corpo, long salvoEm) {
        this.chave = chave;
        this.corpo = corpo;
        this.salvoEm = salvoEm;
    }
}
