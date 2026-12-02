package br.edu.pucgoias.app;

import android.app.Dialog;
import android.content.Intent;
import android.graphics.Color;
import android.os.Bundle;
import android.os.Build;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.text.InputType;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Toast;

import androidx.activity.EdgeToEdge;
import androidx.activity.SystemBarStyle;
import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.DrawableRes;
import androidx.annotation.Nullable;
import androidx.annotation.StringRes;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;

import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.snackbar.Snackbar;

import br.edu.pucgoias.app.data.EstadoConexao;
import br.edu.pucgoias.app.data.MockData;
import br.edu.pucgoias.app.data.Sessao;
import br.edu.pucgoias.app.databinding.DialogInputBinding;
import br.edu.pucgoias.app.databinding.ItemMenuCardBinding;
import br.edu.pucgoias.app.databinding.ViewAvisoConexaoBinding;
import br.edu.pucgoias.app.databinding.ViewHeaderBinding;
import br.edu.pucgoias.app.model.Paciente;
import br.edu.pucgoias.app.ui.auth.LoginActivity;
import br.edu.pucgoias.app.util.Navegacao;

/**
 * Activity base do Link Health.
 * - Ativa o modo edge-to-edge e aplica o espaçamento das barras do sistema/teclado.
 * - Protege as telas quando a sessão se perde (o Android pode encerrar o processo em segundo plano).
 * - Oferece utilitários comuns (cabeçalho, cards de menu, diálogos de texto e toasts) usando View Binding.
 */
public abstract class BaseActivity extends AppCompatActivity {

    /** Callback usado pelos diálogos de entrada de texto. */
    public interface TextoCallback {
        void onTexto(String texto);
    }

    private boolean sessaoExpirada;
    /** Diálogo aberto no momento; é fechado em onDestroy para não vazar a janela ao girar a tela. */
    @Nullable private Dialog dialogAberto;
    /** Raiz da tela (setContentView) e aviso fixo de sem conexão com a API (R5). */
    @Nullable private View raizTela;
    @Nullable private Snackbar avisoConexao;
    /** O usuário fechou o aviso no X: não volta nesta tela até a conexão voltar. */
    private boolean avisoFechado;

    @Nullable private Runnable acaoAguardandoRede;
    private final android.os.Handler atualizacaoAvisos=new android.os.Handler(android.os.Looper.getMainLooper());
    private final Runnable consultarAceites=new Runnable() {
        @Override public void run() {
            if(!Sessao.temSessaoRemota() || Sessao.getPerfil()!=br.edu.pucgoias.app.model.Perfil.NUTRICIONISTA)return;
            br.edu.pucgoias.app.reminders.MealReminders reminders=br.edu.pucgoias.app.reminders.MealReminders.get(BaseActivity.this);
            if(reminders.enabled())reminders.refresh(true,null);
            atualizacaoAvisos.postDelayed(this,30000);
        }
    };
    private final ActivityResultLauncher<String> permissaoNotificacoes = registerForActivityResult(
            new ActivityResultContracts.RequestPermission(), granted -> {
                br.edu.pucgoias.app.reminders.MealReminders.get(this).reconcile();
                if (granted) {
                    br.edu.pucgoias.app.reminders.MealReminders.get(this).refresh(true,null);
                    solicitarLembretes(true);
                } else toast("Permita as notificações do Link Health nas configurações do Android para receber os avisos.");
            });
    private final ActivityResultLauncher<Intent> configuracaoLembretes = registerForActivityResult(
            new ActivityResultContracts.StartActivityForResult(), result -> {
                br.edu.pucgoias.app.reminders.MealReminders.get(this).reconcile();
                br.edu.pucgoias.app.reminders.MealReminders.get(this).refresh(true,null);
            });
    private final ActivityResultLauncher<String> permissaoRede = registerForActivityResult(
            new ActivityResultContracts.RequestPermission(), concedida -> {
                Runnable acao = acaoAguardandoRede;
                acaoAguardandoRede = null;
                if (concedida && acao != null) acao.run();
                else if (!concedida) toast("Permita Dispositivos próximos nas permissões do app para acessar o servidor na rede local.");
            });

    /** Só o debug local pede permissão; as telas e a autenticação continuam iguais. */
    protected void comAcessoRedeLocal(Runnable acao) {
        String host = Uri.parse(BuildConfig.BACKEND_BASE_URL).getHost();
        boolean loopback = "127.0.0.1".equals(host) || "localhost".equals(host) || "::1".equals(host);
        String permission = "android.permission.ACCESS_LOCAL_NETWORK";
        if (BuildConfig.DEBUG && Build.VERSION.SDK_INT >= 37 && !loopback
                && checkSelfPermission(permission) != PackageManager.PERMISSION_GRANTED) {
            if (acaoAguardandoRede == null) {
                acaoAguardandoRede = acao;
                permissaoRede.launch(permission);
            }
            return;
        }
        acao.run();
    }

    @Override
    protected void onCreate(@Nullable Bundle savedInstanceState) {
        EdgeToEdge.enable(this,
                SystemBarStyle.dark(Color.TRANSPARENT),
                SystemBarStyle.dark(Color.TRANSPARENT));
        super.onCreate(savedInstanceState);
        // Login e homes mostram o aviso enquanto a API não responde e o escondem quando ela volta.
        if (mostraAvisoConexao()) EstadoConexao.semConexao().observe(this, this::mostrarEstadoConexao);

        // A Application restaura a sessao cifrada; sem token valido localmente, retorna ao login.
        if (exigeSessao() && !Sessao.isLogado()) {
            sessaoExpirada = true;
            toast(R.string.sessao_expirada);
            Intent intent = new Intent(this, LoginActivity.class);
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
            startActivity(intent);
            finish();
        }
    }

    /** Telas que não precisam de usuário logado (login e cadastro) retornam false. */
    protected boolean exigeSessao() {
        return true;
    }

    /** As telas chamam isto logo após super.onCreate(): se true, não devem montar a interface. */
    protected boolean sessaoExpirada() {
        return sessaoExpirada;
    }

    @Override protected void onResume() {
        super.onResume();
        if (!Sessao.temSessaoRemota()) return;
        br.edu.pucgoias.app.reminders.MealReminders reminders =
                br.edu.pucgoias.app.reminders.MealReminders.get(this);
        reminders.reconcile();
        reminders.refresh(false,null);
        solicitarLembretes(false);
        atualizacaoAvisos.removeCallbacks(consultarAceites);
        if(Sessao.getPerfil()==br.edu.pucgoias.app.model.Perfil.NUTRICIONISTA)atualizacaoAvisos.postDelayed(consultarAceites,30000);
    }

    @Override protected void onPause() {
        atualizacaoAvisos.removeCallbacks(consultarAceites);
        super.onPause();
    }

    /**
     * Aviso fixo na parte de baixo da tela enquanto a API não responde. As consultas continuam
     * mostrando os dados salvos no aparelho (CacheLocal); o aviso some quando o servidor responde.
     */
    private void mostrarEstadoConexao(Boolean semConexao) {
        if (Boolean.TRUE.equals(semConexao)) {
            if (raizTela == null || avisoFechado
                    || (avisoConexao != null && avisoConexao.isShownOrQueued())) return;
            Snackbar aviso = Snackbar.make(raizTela, R.string.sem_conexao_api, Snackbar.LENGTH_INDEFINITE);
            // Conteúdo próprio (view_aviso_conexao.xml) para o X ficar no canto superior direito:
            // esconde o texto/ação padrão do Snackbar e usa a mensagem e os botões do layout.
            ViewGroup barra = (ViewGroup) aviso.getView();
            for (int i = 0; i < barra.getChildCount(); i++) barra.getChildAt(i).setVisibility(View.GONE);
            barra.setPadding(0, 0, 0, 0);
            ViewAvisoConexaoBinding conteudo = ViewAvisoConexaoBinding.inflate(getLayoutInflater(), barra, true);
            conteudo.btnTentarNovamente.setOnClickListener(v -> {
                aviso.dismiss();
                tentarReconectar();
            });
            conteudo.btnFecharAviso.setOnClickListener(v -> {
                avisoFechado = true;
                aviso.dismiss();
            });
            avisoConexao = aviso;
            aviso.show();
        } else {
            // A conexão voltou: o aviso some e poderá aparecer de novo numa próxima queda.
            avisoFechado = false;
            Snackbar aviso = avisoConexao;
            avisoConexao = null;
            if (aviso != null) aviso.dismiss();
        }
    }

    /**
     * Telas que mostram o aviso de sem conexão: só o login e as homes do paciente e do
     * nutricionista retornam true. As demais usam os dados salvos sem exibir o aviso.
     */
    protected boolean mostraAvisoConexao() {
        return false;
    }

    /** "Tentar novamente": recria a tela, que volta a buscar os dados na API. */
    protected void tentarReconectar() {
        recreate();
    }

    /** Permissoes do sistema, sem modificar a preferencia escolhida na conta. */
    protected void solicitarLembretes(boolean manual) {
        if (!Sessao.temSessaoRemota()) return;
        boolean paciente=Sessao.getPerfil()==br.edu.pucgoias.app.model.Perfil.PACIENTE;
        br.edu.pucgoias.app.reminders.MealReminders reminders =
                br.edu.pucgoias.app.reminders.MealReminders.get(this);
        if (!reminders.enabled()) return;
        if (Build.VERSION.SDK_INT>=33 && checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS)
                !=PackageManager.PERMISSION_GRANTED) {
            if (manual && reminders.asked("notifications") && !shouldShowRequestPermissionRationale(android.Manifest.permission.POST_NOTIFICATIONS)) {
                registrarDialog(new MaterialAlertDialogBuilder(this).setTitle(paciente?"Permitir notificações de refeições":"Permitir avisos de aceite")
                        .setMessage("Ative as notificações do Link Health nas configurações do Android.")
                        .setNegativeButton("Depois",null).setPositiveButton("Abrir configurações",(d,w)->
                                abrirConfiguracaoLembretes(new Intent(android.provider.Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                                        .putExtra(android.provider.Settings.EXTRA_APP_PACKAGE,getPackageName()))).show());
            } else if (manual || !reminders.asked("notifications")) {
                reminders.asked("notifications",true);
                permissaoNotificacoes.launch(android.Manifest.permission.POST_NOTIFICATIONS);
            }
            return;
        }
        if (!reminders.notificationsPermitted()) {
            if (manual) registrarDialog(new MaterialAlertDialogBuilder(this).setTitle("Notificações bloqueadas no Android")
                    .setMessage("Permita as notificações e o canal "+(paciente?"Lembretes de refeições":"Aceites de convites")+" nas configurações do aplicativo.")
                    .setNegativeButton("Depois",null).setPositiveButton("Abrir configurações",(d,w)->
                            abrirConfiguracaoLembretes(new Intent(android.provider.Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                                    .putExtra(android.provider.Settings.EXTRA_APP_PACKAGE,getPackageName()))).show());
            return;
        }
        if (paciente && Build.VERSION.SDK_INT>=31 && !reminders.exactPermitted() && (manual || !reminders.asked("exact"))) {
            reminders.asked("exact",true);
            registrarDialog(new MaterialAlertDialogBuilder(this).setTitle("Lembretes no horário das refeições")
                    .setMessage("Permita Alarmes e lembretes no Android para receber os avisos nos horários do plano. Sem essa permissão, o sistema pode atrasá-los.")
                    .setNegativeButton("Depois",null).setPositiveButton("Abrir configurações",(d,w)->
                            abrirConfiguracaoLembretes(new Intent(android.provider.Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM,
                                    Uri.parse("package:"+getPackageName())))).show());
        }
    }

    private void abrirConfiguracaoLembretes(Intent intent) {
        try { configuracaoLembretes.launch(intent); }
        catch (android.content.ActivityNotFoundException unavailable) {
            toast("Abra as configurações do Android e consulte as permissões do Link Health.");
        }
    }

    @Override
    public void setContentView(View view) {
        super.setContentView(view);
        raizTela = view;
        aplicarInsets(view);
    }

    @Override
    protected void onDestroy() {
        if (dialogAberto != null && dialogAberto.isShowing()) dialogAberto.dismiss();
        dialogAberto = null;
        super.onDestroy();
    }

    /** Guarda o diálogo exibido para fechá-lo junto com a tela. */
    protected void registrarDialog(Dialog dialog) {
        dialogAberto = dialog;
    }

    /** Soma o tamanho das barras do sistema (e do teclado) ao padding original da tela. */
    private static void aplicarInsets(View root) {
        final int left = root.getPaddingLeft();
        final int top = root.getPaddingTop();
        final int right = root.getPaddingRight();
        final int bottom = root.getPaddingBottom();
        ViewCompat.setOnApplyWindowInsetsListener(root, (v, insets) -> {
            Insets barras = insets.getInsets(
                    WindowInsetsCompat.Type.systemBars() | WindowInsetsCompat.Type.ime());
            v.setPadding(left + barras.left, top + barras.top,
                    right + barras.right, bottom + barras.bottom);
            return insets;
        });
    }

    /** Configura o cabeçalho padrão (layout view_header.xml). */
    protected void configurarHeader(ViewHeaderBinding header, String titulo) {
        header.tvTituloHeader.setText(titulo);
        header.btnVoltar.setOnClickListener(v -> finish());
    }

    protected void configurarHeader(ViewHeaderBinding header, @StringRes int titulo) {
        configurarHeader(header, getString(titulo));
    }

    /** Preenche um card de menu incluído com &lt;include layout="@layout/item_menu_card"&gt;. */
    protected void configurarMenu(ItemMenuCardBinding menu, @DrawableRes int icone, @StringRes int titulo,
                                  @StringRes int descricao, View.OnClickListener acao) {
        menu.ivIcone.setImageResource(icone);
        menu.tvTitulo.setText(titulo);
        menu.tvDescricao.setText(descricao);
        menu.getRoot().setOnClickListener(acao);
    }

    /** Abre um diálogo simples com um campo de texto. */
    protected void pedirTexto(String titulo, String hint, int inputType, @Nullable String valorInicial,
                              TextoCallback callback) {
        DialogInputBinding dialogBinding = DialogInputBinding.inflate(getLayoutInflater());
        dialogBinding.etDialog.setHint(hint);
        dialogBinding.etDialog.setInputType(inputType == 0 ? InputType.TYPE_CLASS_TEXT : inputType);
        if (valorInicial != null) {
            dialogBinding.etDialog.setText(valorInicial);
            dialogBinding.etDialog.setSelection(valorInicial.length());
        }
        registrarDialog(new MaterialAlertDialogBuilder(this)
                .setTitle(titulo)
                .setView(dialogBinding.getRoot())
                .setNegativeButton(R.string.cancelar, null)
                .setPositiveButton(R.string.salvar, (d, w) -> {
                    String texto = dialogBinding.etDialog.getText().toString().trim();
                    if (!texto.isEmpty()) callback.onTexto(texto);
                })
                .show());
    }

    /**
     * Lê o paciente enviado pela Intent explícita (identificado pelo CPF, que não muda
     * quando a lista é reordenada). Retorna null se o extra faltar ou não corresponder a ninguém.
     */
    @Nullable
    protected Paciente pacienteDaIntent() {
        String cpf = getIntent().getStringExtra(Navegacao.EXTRA_PACIENTE_CPF);
        return cpf == null ? null : MockData.buscarPorCpf(cpf);
    }

    /** Fecha a tela com um aviso quando o paciente recebido é inválido (em vez de travar o app). */
    protected void fecharPacienteNaoEncontrado() {
        toast(R.string.paciente_nao_encontrado);
        finish();
    }

    protected void toast(@StringRes int mensagem) {
        Toast.makeText(this, mensagem, Toast.LENGTH_SHORT).show();
    }

    protected void toast(String mensagem) {
        Toast.makeText(this, mensagem, Toast.LENGTH_SHORT).show();
    }
}
