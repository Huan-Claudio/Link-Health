package br.edu.pucgoias.app.ui.comum;

import android.content.Intent;
import android.os.Bundle;
import android.net.Uri;
import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.core.content.FileProvider;
import androidx.lifecycle.ViewModelProvider;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import br.edu.pucgoias.app.data.remote.AccountApi;
import java.io.File;
import java.util.UUID;
import android.view.View;

import androidx.annotation.DrawableRes;
import androidx.annotation.Nullable;
import androidx.annotation.StringRes;

import br.edu.pucgoias.app.BaseActivity;
import br.edu.pucgoias.app.R;
import br.edu.pucgoias.app.data.Sessao;
import br.edu.pucgoias.app.data.remote.ClinicalApi;
import br.edu.pucgoias.app.databinding.ActivityConfiguracoesBinding;
import br.edu.pucgoias.app.databinding.ItemConfigOpcaoBinding;
import br.edu.pucgoias.app.model.Paciente;
import br.edu.pucgoias.app.model.Perfil;
import br.edu.pucgoias.app.ui.auth.LoginActivity;

/** Figma: "Perfil Paciente" e "Perfil Nutricionista" (tela Configurações). */
public class ConfiguracoesActivity extends BaseActivity {

    private ActivityConfiguracoesBinding binding;
    private ProfileImageViewModel image;
    private String cameraName;
    private boolean atualizandoNotificacoes;
    private br.edu.pucgoias.app.reminders.MealReminders reminders;
    private Runnable observarNotificacoes;
    private final ActivityResultLauncher<String[]> gallery = registerForActivityResult(
            new ActivityResultContracts.OpenDocument(), uri -> { if (uri != null) image.photo(uri, null); });
    private final ActivityResultLauncher<Uri> camera = registerForActivityResult(
            new ActivityResultContracts.TakePicture(), ok -> {
                File file = cameraFile();
                if (file != null) { if (ok) image.photo(Uri.fromFile(file), file); else file.delete(); }
                cameraName = null;
            });

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        if (sessaoExpirada()) return;
        binding = ActivityConfiguracoesBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());
        configurarHeader(binding.header, R.string.configuracoes);
        if (savedInstanceState != null) cameraName = savedInstanceState.getString("profileCamera");
        image = new ViewModelProvider(this).get(ProfileImageViewModel.class);
        image.changes.observe(this, ignored -> {
            binding.btnEditarFoto.setEnabled(!image.busy);
            if (image.message != null) { toast(image.message); image.message = null; }
        });

        boolean nutri = Sessao.getPerfil() == Perfil.NUTRICIONISTA;
        if (nutri) {
            binding.tvPacientesAtivos.setVisibility(View.VISIBLE);
            binding.tvPacientesAtivos.setText(getString(R.string.pacientes_ativos, 0));
            carregarPacientesAtivos();
        }

        configurarOpcao(binding.opcaoDados, R.drawable.ic_phone,
                nutri ? R.string.alterar_dados_pessoais : R.string.dados_contato,
                v -> startActivity(new Intent(this, EditarInformacoesActivity.class)));
        configurarOpcao(binding.opcaoNotificacoes, R.drawable.ic_notifications, R.string.notificacoes,
                v -> binding.opcaoNotificacoes.switchOpcao.toggle());
        binding.opcaoNotificacoes.switchOpcao.setVisibility(View.VISIBLE);
        binding.opcaoNotificacoes.switchOpcao.setSaveEnabled(false);
        reminders=br.edu.pucgoias.app.reminders.MealReminders.get(this);
        observarNotificacoes=()-> {
            if(isFinishing()||isDestroyed())return;
            atualizandoNotificacoes=true;
            binding.opcaoNotificacoes.switchOpcao.setChecked(reminders.enabled());
            atualizandoNotificacoes=false;
        };
        observarNotificacoes.run();
        reminders.observe(observarNotificacoes);
        binding.opcaoNotificacoes.switchOpcao.setOnCheckedChangeListener((button,enabled)->{
            if(atualizandoNotificacoes)return;
            reminders.choose(enabled);
            if(enabled)solicitarLembretes(true);
        });

        binding.btnEditarFoto.setOnClickListener(v -> escolherImagem());
        binding.btnSair.setOnClickListener(v -> sair());
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (binding == null) return;
        if(reminders!=null)reminders.refresh(true,null);
        // Atualiza nome/iniciais caso tenham sido alterados em "Editar Informações".
        String nome = Sessao.getNomeUsuario();
        boolean nutri = Sessao.getPerfil() == Perfil.NUTRICIONISTA;
        binding.tvAvatar.setText(nutri ? "DR" : Paciente.iniciais(nome));
        binding.tvOlaNome.setText(getString(R.string.ola_nome, nome));
        if (Sessao.temSessaoRemota()) {
            String token = Sessao.getAccessToken(), version = Sessao.getImageVersion();
            new AccountApi().profile(token, new AccountApi.ProfileCallback() {
                public void onSuccess(org.json.JSONObject profile) { runOnUiThread(() -> {
                    if (isFinishing() || isDestroyed() || !token.equals(Sessao.getAccessToken())
                            || !version.equals(Sessao.getImageVersion())) return;
                    Sessao.atualizarPerfil(profile);
                    binding.tvOlaNome.setText(getString(R.string.ola_nome, Sessao.getNomeUsuario()));
                }); }
                public void onError(String message) { /* Dados locais continuam visiveis; edicao consulta o servidor. */ }
            });
        }
    }

    private void escolherImagem() {
        if (!Sessao.temSessaoRemota() || image.busy) return;
        registrarDialog(new MaterialAlertDialogBuilder(this).setTitle(R.string.editar_foto)
                .setItems(new String[]{"Escolher da galeria", "Tirar foto", "Escolher avatar"}, (dialog, item) -> {
                    if (item == 0) gallery.launch(new String[]{"image/*"});
                    else if (item == 1) tirarFoto();
                    else registrarDialog(new MaterialAlertDialogBuilder(this).setTitle("Escolher avatar")
                            .setItems(new String[]{"Iniciais do nome", "Bonequinho azul", "Bonequinho verde", "Bonequinho lilás"},
                                    (d, selected) -> image.avatar(new String[]{"INITIALS", "BLUE", "GREEN", "PURPLE"}[selected])).show());
                }).show());
    }
    private File cameraFile() {
        return cameraName == null ? null : new File(new File(getCacheDir(), "evolution-camera"), cameraName);
    }
    private void tirarFoto() {
        cameraName = "profile-" + UUID.randomUUID() + ".jpg";
        File file = cameraFile();
        try {
            if (!file.getParentFile().exists() && !file.getParentFile().mkdirs()) throw new java.io.IOException();
            if (!file.createNewFile()) throw new java.io.IOException();
            camera.launch(FileProvider.getUriForFile(this, getPackageName() + ".evolution-files", file));
        } catch (Exception e) { if (file != null) file.delete(); cameraName = null; toast("Não foi possível abrir a câmera."); }
    }
    @Override protected void onSaveInstanceState(Bundle state) {
        super.onSaveInstanceState(state); state.putString("profileCamera", cameraName);
    }

    private void configurarOpcao(ItemConfigOpcaoBinding opcao, @DrawableRes int icone, @StringRes int titulo,
                                 @Nullable View.OnClickListener acao) {
        opcao.ivIcone.setImageResource(icone);
        opcao.tvTitulo.setText(titulo);
        opcao.getRoot().setOnClickListener(acao);
    }

    private void sair() {
        if (Sessao.temSessaoRemota()) {
            // O token é capturado antes de limpar a sessão local. Falhas de rede não prendem o usuário no app.
            br.edu.pucgoias.app.data.SessionRevocations.enqueue(Sessao.getAccessToken(), Sessao.getExpiresAt());
            br.edu.pucgoias.app.data.SessionRevocations.flush();
        }
        Sessao.sair();
        Intent intent = new Intent(this, LoginActivity.class);
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
        startActivity(intent);
        finish();
    }

    private void carregarPacientesAtivos() {
        if (!Sessao.temSessaoRemota()) return;
        new ClinicalApi().request("GET", "/api/v1/me/follow-ups", null, new ClinicalApi.Callback() {
            @Override public void success(String body) {
                try {
                    org.json.JSONArray links = new org.json.JSONArray(body);
                    int ativos = 0;
                    for (int i = 0; i < links.length(); i++)
                        if ("ATIVO".equals(links.getJSONObject(i).optString("status"))) ativos++;
                    int total = ativos;
                    runOnUiThread(() -> binding.tvPacientesAtivos.setText(getString(R.string.pacientes_ativos, total)));
                } catch (org.json.JSONException ignored) { }
            }
            @Override public void error(String message) { }
        });
    }

    @Override protected void onDestroy() {
        if(reminders!=null && observarNotificacoes!=null)reminders.removeObserver(observarNotificacoes);
        super.onDestroy();
    }
}
