package br.edu.pucgoias.app.data.local;

import android.content.Context;
import android.security.keystore.KeyGenParameterSpec;
import android.security.keystore.KeyProperties;

import androidx.annotation.Nullable;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.security.KeyStore;
import java.security.MessageDigest;
import java.util.Arrays;
import java.util.UUID;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import javax.crypto.Cipher;
import javax.crypto.KeyGenerator;
import javax.crypto.SecretKey;
import javax.crypto.spec.GCMParameterSpec;

import br.edu.pucgoias.app.data.Sessao;

/**
 * Fotos da evolução corporal guardadas no aparelho para ver sem conexão (R5).
 * BackendApi salva cada foto baixada e, quando a API não responde, entrega a cópia local.
 * As fotos são do corpo do paciente: ficam cifradas (AES-GCM, chave no Android Keystore) na pasta
 * interna do app, separadas por conta, fora do backup, e são apagadas ao sair da conta, após
 * 30 dias ou quando passam de 100 MB (as mais antigas primeiro).
 */
public final class FotosLocais {

    private static final String PASTA = "fotos_evolucao";
    private static final String ALIAS = "LinkHealthFotosLocaisKey";
    private static final long VALIDADE_MS = 30L * 24 * 60 * 60 * 1000;
    private static final long LIMITE_BYTES = 100L * 1024 * 1024;
    private static final ExecutorService LIMPEZA = Executors.newSingleThreadExecutor();

    @Nullable private static File pasta;

    private FotosLocais() {}

    /** Chamado pelo CacheLocal na abertura do app: prepara a pasta e apaga fotos antigas. */
    static void inicializar(Context context) {
        File dir = new File(context.getApplicationContext().getFilesDir(), PASTA);
        pasta = dir;
        LIMPEZA.execute(() -> {
            if (!dir.exists() && !dir.mkdirs()) return;
            long limite = System.currentTimeMillis() - VALIDADE_MS;
            File[] arquivos = dir.listFiles();
            if (arquivos == null) return;
            for (File arquivo : arquivos) {
                if (arquivo.lastModified() < limite) apagar(arquivo);
            }
        });
    }

    /** Só as fotos de evolução corporal são guardadas. */
    public static boolean podeGuardar(String caminho) {
        return caminho != null && caminho.contains("/evolution-photos/");
    }

    /** Guarda a foto baixada (cifrada). Chamado fora da thread principal. */
    public static void salvar(String caminho, byte[] bytes) {
        File arquivo = arquivo(caminho);
        if (arquivo == null || bytes == null || bytes.length == 0) return;
        File temporario = new File(arquivo.getPath() + ".tmp");
        try {
            File dir = arquivo.getParentFile();
            if (dir != null && !dir.exists() && !dir.mkdirs()) return;
            Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(Cipher.ENCRYPT_MODE, chave());
            byte[] iv = cipher.getIV();
            byte[] cifrado = cipher.doFinal(bytes);
            try (FileOutputStream saida = new FileOutputStream(temporario)) {
                saida.write(iv.length);
                saida.write(iv);
                saida.write(cifrado);
            }
            if (!temporario.renameTo(arquivo)) apagar(temporario);
            respeitarLimite();
        } catch (Exception falha) {
            // sem a cópia local a foto só não aparece sem conexão
            apagar(temporario);
        }
    }

    /** Foto guardada para o caminho, ou null. Chamado fora da thread principal. */
    @Nullable
    public static byte[] ler(String caminho) {
        File arquivo = arquivo(caminho);
        if (arquivo == null || !arquivo.isFile()) return null;
        try (InputStream entrada = new FileInputStream(arquivo)) {
            int tamanhoIv = entrada.read();
            if (tamanhoIv <= 0 || tamanhoIv > 32) throw new IOException("Arquivo inválido");
            byte[] iv = new byte[tamanhoIv];
            if (entrada.read(iv) != tamanhoIv) throw new IOException("Arquivo inválido");
            ByteArrayOutputStream cifrado = new ByteArrayOutputStream();
            byte[] buffer = new byte[8192];
            int lidos;
            while ((lidos = entrada.read(buffer)) != -1) cifrado.write(buffer, 0, lidos);
            Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(Cipher.DECRYPT_MODE, chave(), new GCMParameterSpec(128, iv));
            return cipher.doFinal(cifrado.toByteArray());
        } catch (Exception arquivoInvalido) {
            apagar(arquivo);
            return null;
        }
    }

    /** Apaga todas as fotos guardadas (ao sair da conta). */
    static void limpar() {
        File dir = pasta;
        if (dir == null) return;
        LIMPEZA.execute(() -> {
            File[] arquivos = dir.listFiles();
            if (arquivos == null) return;
            for (File arquivo : arquivos) apagar(arquivo);
        });
    }

    /** Arquivo da foto: hash do id da conta + caminho, para não expor ids no nome. */
    @Nullable
    private static File arquivo(String caminho) {
        File dir = pasta;
        UUID usuario = Sessao.getUsuarioId();
        if (dir == null || usuario == null || caminho == null) return null;
        try {
            byte[] hash = MessageDigest.getInstance("SHA-256")
                    .digest((usuario + "|" + caminho).getBytes(StandardCharsets.UTF_8));
            StringBuilder nome = new StringBuilder();
            for (byte b : hash) nome.append(String.format("%02x", b));
            return new File(dir, nome + ".foto");
        } catch (Exception falha) {
            return null;
        }
    }

    /** Passou de 100 MB: apaga as fotos mais antigas. */
    private static void respeitarLimite() {
        File dir = pasta;
        File[] arquivos = dir == null ? null : dir.listFiles();
        if (arquivos == null) return;
        long total = 0;
        for (File arquivo : arquivos) total += arquivo.length();
        if (total <= LIMITE_BYTES) return;
        Arrays.sort(arquivos, (a, b) -> Long.compare(a.lastModified(), b.lastModified()));
        for (File arquivo : arquivos) {
            if (total <= LIMITE_BYTES) break;
            total -= arquivo.length();
            apagar(arquivo);
        }
    }

    private static SecretKey chave() throws Exception {
        KeyStore store = KeyStore.getInstance("AndroidKeyStore");
        store.load(null);
        if (store.containsAlias(ALIAS)) return (SecretKey) store.getKey(ALIAS, null);
        KeyGenerator gerador = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore");
        gerador.init(new KeyGenParameterSpec.Builder(ALIAS,
                KeyProperties.PURPOSE_ENCRYPT | KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .build());
        return gerador.generateKey();
    }

    private static void apagar(File arquivo) {
        if (arquivo != null && arquivo.exists() && !arquivo.delete()) arquivo.deleteOnExit();
    }
}
