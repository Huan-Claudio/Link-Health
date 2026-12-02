package br.edu.pucgoias.app.ui.auth;

import android.os.Bundle;
import android.text.InputType;
import android.util.Patterns;
import android.widget.EditText;

import br.edu.pucgoias.app.BaseActivity;
import br.edu.pucgoias.app.R;
import br.edu.pucgoias.app.data.Sessao;
import br.edu.pucgoias.app.data.remote.AccountApi;
import br.edu.pucgoias.app.data.remote.AccountSession;
import br.edu.pucgoias.app.databinding.ActivityCadastroBinding;
import br.edu.pucgoias.app.model.Perfil;
import br.edu.pucgoias.app.util.Formatador;
import br.edu.pucgoias.app.util.Navegacao;
import br.edu.pucgoias.app.util.PerfilToggle;
import br.edu.pucgoias.app.util.MascaraTelefone;
import br.edu.pucgoias.app.util.TelefoneBrasileiro;

/** Figma: "Cadastro Paciente" e "Cadastro Nutricionista". */
public class CadastroActivity extends BaseActivity {

    /** Extra opcional com o nome do Perfil (Perfil.name()) já selecionado no login. */
    public static final String EXTRA_PERFIL = "br.edu.pucgoias.app.EXTRA_PERFIL";

    private ActivityCadastroBinding binding;
    private PerfilToggle toggle;
    private final AccountApi accountApi = new AccountApi();

    @Override
    protected boolean exigeSessao() {
        return false;
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        binding = ActivityCadastroBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());
        configurarHeader(binding.header, R.string.criar_conta);

        Formatador.configurarCampoData(this, binding.etDataNascimento);
        MascaraTelefone.aplicar(binding.etTelefone);

        // Nutricionista informa o CRN; paciente informa o CPF.
        toggle = new PerfilToggle(binding.togglePerfil, perfilDaIntent(), perfil -> {
            boolean nutri = perfil == Perfil.NUTRICIONISTA;
            binding.tvLabelDocumento.setText(nutri ? R.string.label_crn : R.string.label_cpf);
            binding.etDocumento.setHint(nutri ? R.string.hint_crn : R.string.hint_cpf);
            binding.etDocumento.setInputType(nutri
                    ? InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_CHARACTERS
                    : InputType.TYPE_CLASS_NUMBER);
            binding.etDocumento.setText("");
        });

        binding.btnFinalizar.setOnClickListener(v -> comAcessoRedeLocal(this::finalizar));
    }

    /** Lê o perfil enviado pelo login sem travar se o valor vier inválido. */
    private Perfil perfilDaIntent() {
        String extra = getIntent().getStringExtra(EXTRA_PERFIL);
        if (extra == null) return Perfil.PACIENTE;
        try {
            return Perfil.valueOf(extra);
        } catch (IllegalArgumentException e) {
            return Perfil.PACIENTE;
        }
    }

    private void finalizar() {
        EditText[] obrigatorios = {binding.etNome, binding.etEmail, binding.etDocumento, binding.etSenha};
        boolean valido = true;
        for (EditText campo : obrigatorios) {
            if (campo.getText().toString().trim().isEmpty()) {
                campo.setError(getString(R.string.campo_obrigatorio));
                valido = false;
            }
        }
        if (!valido) return;

        String nome = binding.etNome.getText().toString().trim();
        String email = binding.etEmail.getText().toString().trim();
        String senha = binding.etSenha.getText().toString();
        if (nome.length() > 150) { binding.etNome.setError("Use até 150 caracteres."); return; }
        if (binding.etTelefone.getText().toString().trim().length() > 20) { binding.etTelefone.setError("Use até 20 caracteres."); return; }
        if (binding.etDocumento.getText().toString().trim().length() > 30) { binding.etDocumento.setError("Use até 30 caracteres."); return; }
        String birth = binding.etDataNascimento.getText().toString().trim();
        if (!birth.isEmpty()) {
            try {
                java.time.LocalDate parsed = java.time.LocalDate.parse(birth, java.time.format.DateTimeFormatter
                        .ofPattern("dd/MM/uuuu").withResolverStyle(java.time.format.ResolverStyle.STRICT));
                if (!parsed.isBefore(java.time.LocalDate.now())) throw new IllegalArgumentException();
            } catch (Exception e) { binding.etDataNascimento.setError("Informe uma data de nascimento anterior a hoje."); return; }
        }
        if (!Patterns.EMAIL_ADDRESS.matcher(email).matches()) {
            binding.etEmail.setError(getString(R.string.email_invalido));
            return;
        }
        if (senha.length() < 8 || senha.getBytes(java.nio.charset.StandardCharsets.UTF_8).length > 72) {
            binding.etSenha.setError("Use pelo menos 8 caracteres e até 72 bytes UTF-8.");
            return;
        }

        setEnviando(true);
        accountApi.register(new AccountApi.RegisterData(
                nome,
                binding.etDataNascimento.getText().toString().trim(),
                email,
                TelefoneBrasileiro.paraSalvar(binding.etTelefone.getText().toString(), ""),
                binding.etDocumento.getText().toString().trim(),
                senha,
                toggle.getPerfil()), new AccountApi.Callback() {
            @Override
            public void onSuccess(AccountSession session) {
                runOnUiThread(() -> concluirCadastro(session));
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

    private void concluirCadastro(AccountSession session) {
        if (isFinishing() || isDestroyed()) return;
        if (!Sessao.entrar(session)) { setEnviando(false); toast("Conta criada. Não foi possível guardar a sessão; entre novamente."); return; }
        toast(R.string.cadastro_sucesso);
        Navegacao.abrirHome(this, session.getPerfil());
    }

    private void setEnviando(boolean enviando) {
        binding.btnFinalizar.setEnabled(!enviando);
        for (EditText field : new EditText[]{binding.etNome, binding.etEmail, binding.etTelefone,
                binding.etDocumento, binding.etDataNascimento, binding.etSenha}) field.setEnabled(!enviando);
        binding.togglePerfil.btnOpcaoPaciente.setEnabled(!enviando);
        binding.togglePerfil.btnOpcaoNutricionista.setEnabled(!enviando);
        binding.btnFinalizar.setText(enviando ? R.string.aguarde : R.string.finalizar_cadastro);
    }
}
