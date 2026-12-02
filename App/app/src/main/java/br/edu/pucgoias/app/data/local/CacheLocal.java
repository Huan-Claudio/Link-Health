package br.edu.pucgoias.app.data.local;

import android.content.Context;

import androidx.annotation.Nullable;

import java.util.UUID;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import br.edu.pucgoias.app.data.Sessao;

/**
 * Persistência local para uso parcial sem conexão (R5).
 * BackendApi guarda aqui cada consulta (GET) que deu certo e, quando a API não responde, devolve a
 * última resposta salva: as telas de consulta continuam mostrando os dados. Gravações (salvar,
 * editar, remover) precisam da API e não são feitas sem conexão.
 * Os dados ficam separados por conta, são apagados ao sair da conta e após 30 dias.
 */
public final class CacheLocal {

    private static final long VALIDADE_MS = 30L * 24 * 60 * 60 * 1000;
    private static final ExecutorService LIMPEZA = Executors.newSingleThreadExecutor();

    private CacheLocal() {}

    /** Chamado pela Application: abre o banco e apaga respostas com mais de 30 dias. */
    public static void inicializar(Context context) {
        FotosLocais.inicializar(context);
        BancoLocal banco = BancoLocal.obter(context);
        LIMPEZA.execute(() -> {
            try {
                banco.respostas().removerAntigas(System.currentTimeMillis() - VALIDADE_MS);
            } catch (RuntimeException ignorada) {
                // o cache é opcional: sem ele o app só não mostra dados sem conexão
            }
        });
    }

    /** Guarda a resposta de uma consulta da conta logada. Chamado fora da thread principal. */
    public static void salvar(String caminho, String corpo) {
        BancoLocal banco = BancoLocal.atual();
        String chave = chave(caminho);
        if (banco == null || chave == null || corpo == null) return;
        try {
            banco.respostas().salvar(new RespostaCache(chave, corpo, System.currentTimeMillis()));
        } catch (RuntimeException ignorada) {
            // falha ao gravar o cache não impede a tela de usar a resposta da API
        }
    }

    /** Última resposta salva para a consulta, ou null. Chamado fora da thread principal. */
    @Nullable
    public static String ler(String caminho) {
        BancoLocal banco = BancoLocal.atual();
        String chave = chave(caminho);
        if (banco == null || chave == null) return null;
        try {
            RespostaCache salva = banco.respostas().buscar(chave);
            return salva == null ? null : salva.corpo;
        } catch (RuntimeException falha) {
            return null;
        }
    }

    /** Apaga tudo (respostas e fotos de evolução) ao sair da conta. */
    public static void limpar() {
        FotosLocais.limpar();
        BancoLocal banco = BancoLocal.atual();
        if (banco == null) return;
        LIMPEZA.execute(() -> {
            try {
                banco.respostas().limpar();
            } catch (RuntimeException ignorada) {
                // nada a fazer: o banco será limpo na próxima vez
            }
        });
    }

    /** Busca de pacientes muda a cada letra digitada e não vale guardar. */
    public static boolean podeGuardar(String caminho) {
        return caminho != null && !caminho.contains("/search");
    }

    @Nullable
    private static String chave(String caminho) {
        UUID usuario = Sessao.getUsuarioId();
        return usuario == null || caminho == null ? null : usuario + "|" + caminho;
    }
}
