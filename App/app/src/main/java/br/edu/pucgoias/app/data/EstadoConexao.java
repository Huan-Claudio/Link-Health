package br.edu.pucgoias.app.data;

import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;

/**
 * Situação da conexão com a API, compartilhada por todas as telas (R5).
 * BackendApi marca "sem conexão" quando a chamada falha por rede e "conectado" assim que o servidor
 * responde. A BaseActivity observa este estado para mostrar ou esconder o aviso de sem conexão.
 */
public final class EstadoConexao {

    private static final MutableLiveData<Boolean> semConexao = new MutableLiveData<>(false);

    private EstadoConexao() {}

    public static LiveData<Boolean> semConexao() {
        return semConexao;
    }

    /** Chamado fora da thread principal (postValue). */
    public static void marcarSemConexao() {
        semConexao.postValue(true);
    }

    /** Chamado fora da thread principal (postValue). */
    public static void marcarConectado() {
        semConexao.postValue(false);
    }
}
