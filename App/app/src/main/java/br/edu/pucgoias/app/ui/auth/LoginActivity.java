package br.edu.pucgoias.app.ui.auth;

import android.content.Intent;
import android.os.Bundle;
import android.util.Patterns;

import br.edu.pucgoias.app.BaseActivity;
import br.edu.pucgoias.app.R;
import br.edu.pucgoias.app.data.Sessao;
import br.edu.pucgoias.app.data.remote.AccountApi;
import br.edu.pucgoias.app.data.remote.AccountSession;
import br.edu.pucgoias.app.databinding.ActivityLoginBinding;
import br.edu.pucgoias.app.model.Perfil;
import br.edu.pucgoias.app.util.Navegacao;
import br.edu.pucgoias.app.util.PerfilToggle;

/** Figma: "Login and role selection". */
public class LoginActivity extends BaseActivity {

    /** Mostra o aviso "Sem conexão com a API" (ver BaseActivity). */
    @Override
    protected boolean mostraAvisoConexao() {
        return true;
    }

    private ActivityLoginBinding binding;
    private PerfilToggle toggle;
    private final AccountApi accountApi = new AccountApi();
    private boolean restaurando;

    @Override
    protected boolean exigeSessao() {
        return false;
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        binding = ActivityLoginBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());

        // A API usa e-mail para os dois perfis; o perfil real é confirmado pela resposta do servidor.
        toggle = new PerfilToggle(binding.togglePerfil, Perfil.PACIENTE,
                perfil -> binding.tvLabelLogin.setText(R.string.label_email));

        binding.btnEntrar.setOnClickListener(v -> comAcessoRedeLocal(() -> {
            if (Sessao.temSessaoRemota()) restaurar(); else entrar();
        }));
        binding.btnCriarConta.setOnClickListener(v -> {
            if (Sessao.temSessaoRemota()) {
                br.edu.pucgoias.app.data.SessionRevocations.enqueue(Sessao.getAccessToken(), Sessao.getExpiresAt());
                br.edu.pucgoias.app.data.SessionRevocations.flush();
                Sessao.sair(); setEnviando(false); return;
            }
            Sessao.sair();
            Intent intent = new Intent(this, CadastroActivity.class);
            intent.putExtra(CadastroActivity.EXTRA_PERFIL, toggle.getPerfil().name());
            startActivity(intent);
        });
        if (Sessao.temSessaoRemota()) comAcessoRedeLocal(this::restaurar);
    }

    private void entrar() {
        br.edu.pucgoias.app.data.SessionRevocations.flush();
        boolean valido = true;
        String email = binding.etLogin.getText().toString().trim();
        String senha = binding.etSenha.getText().toString();
        if (!Patterns.EMAIL_ADDRESS.matcher(email).matches()) {
            binding.etLogin.setError(getString(R.string.email_invalido));
            valido = false;
        }
        if (senha.isEmpty()) {
            binding.etSenha.setError(getString(R.string.campo_obrigatorio));
            valido = false;
        }
        if (!valido) return;

        setEnviando(true);
        accountApi.login(email, senha, toggle.getPerfil(), new AccountApi.Callback() {
            @Override
            public void onSuccess(AccountSession session) {
                runOnUiThread(() -> concluirLogin(session));
            }

            @Override
            public void onError(String message) {
                runOnUiThread(() -> {
                    setEnviando(false);
                    toast(message);
                });
            }
        });
    }

    private void concluirLogin(AccountSession session) {
        if (isFinishing() || isDestroyed()) return;
        if (!Sessao.entrar(session)) {
            setEnviando(false); toast("Não foi possível guardar sua sessão com segurança. Tente novamente."); return;
        }
        // Atualiza a imagem e os dados do perfil sem exigir senha novamente.
        restaurar();
    }

    private void restaurar() {
        br.edu.pucgoias.app.data.SessionRevocations.flush();
        if (restaurando || !Sessao.temSessaoRemota()) return;
        restaurando = true; setEnviando(true);
        String token = Sessao.getAccessToken();
        accountApi.profile(token, new AccountApi.ProfileCallback() {
            public void onSuccess(org.json.JSONObject profile) { runOnUiThread(() -> {
                if (isFinishing() || isDestroyed() || !token.equals(Sessao.getAccessToken())) return;
                restaurando = false; Sessao.atualizarPerfil(profile);
                Navegacao.abrirHome(LoginActivity.this, Sessao.getPerfil());
            }); }
            public void onError(String message) { runOnUiThread(() -> {
                if (isFinishing() || isDestroyed()) return;
                restaurando = false; setEnviando(false);
                binding.btnEntrar.setText("Tentar novamente");
                toast(message); // Falha de rede preserva o token: pode tentar novamente sem digitar senha.
            }); }
            public void onUnauthorized(String message) { runOnUiThread(() -> {
                if (isFinishing() || isDestroyed()) return;
                Sessao.sair(); restaurando = false; setEnviando(false); toast("Sua sessão expirou. Entre novamente.");
            }); }
        });
    }

    private void setEnviando(boolean enviando) {
        binding.btnEntrar.setEnabled(!enviando);
        binding.btnCriarConta.setEnabled(!enviando);
        binding.togglePerfil.btnOpcaoPaciente.setEnabled(!enviando);
        binding.togglePerfil.btnOpcaoNutricionista.setEnabled(!enviando);
        binding.etLogin.setEnabled(!enviando); binding.etSenha.setEnabled(!enviando);
        binding.btnCriarConta.setText(Sessao.temSessaoRemota() ? "Entrar em outra conta" : getString(R.string.criar_conta));
        binding.btnEntrar.setText(enviando ? R.string.aguarde : R.string.entrar_no_app);
    }
}
