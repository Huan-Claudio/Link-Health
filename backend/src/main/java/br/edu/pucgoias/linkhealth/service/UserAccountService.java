package br.edu.pucgoias.linkhealth.service;

import br.edu.pucgoias.linkhealth.api.error.InvalidRequestException;
import br.edu.pucgoias.linkhealth.api.error.ResourceNotFoundException;
import br.edu.pucgoias.linkhealth.domain.AccountRole;
import br.edu.pucgoias.linkhealth.domain.UserAccount;
import br.edu.pucgoias.linkhealth.domain.UserAccountRepository;
import java.time.Instant;
import java.time.LocalDate;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import org.springframework.context.annotation.Profile;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.stereotype.Service;

@Service
@Profile({"local", "postgres"})
public class UserAccountService {
    private final UserAccountRepository repository;
    private final BCryptPasswordEncoder passwordEncoder = new BCryptPasswordEncoder();

    public UserAccountService(UserAccountRepository repository) {
        this.repository = repository;
    }

    public synchronized UserAccount register(
            String fullName,
            LocalDate birthDate,
            String email,
            String phone,
            String document,
            String password,
            AccountRole role) {
        validatePassword(password);
        if (password.length() < 8) throw new InvalidRequestException("A senha deve ter pelo menos 8 caracteres.");
        if (birthDate != null && !birthDate.isBefore(LocalDate.now()))
            throw new InvalidRequestException("Informe uma data de nascimento anterior a hoje.");
        String normalizedEmail = email.trim().toLowerCase(Locale.ROOT);
        String normalizedDocument = document.trim().toUpperCase(Locale.ROOT);
        if (repository.findByEmail(normalizedEmail).isPresent()) {
            throw new InvalidRequestException("Este e-mail já está cadastrado.");
        }
        if (repository.findByDocument(normalizedDocument).isPresent()) {
            throw new InvalidRequestException("Este documento já está cadastrado.");
        }
        UserAccount account = new UserAccount(
                UUID.randomUUID(),
                fullName.trim(),
                birthDate,
                normalizedEmail,
                phone == null ? null : phone.trim(),
                normalizedDocument,
                passwordEncoder.encode(password),
                role,
                Instant.now());
        return repository.save(account);
    }

    public UserAccount checkCredentials(String email, String password) {
        validatePassword(password);
        String normalizedEmail = email.trim().toLowerCase(Locale.ROOT);
        UserAccount account = repository.findByEmail(normalizedEmail)
                .orElseThrow(() -> new InvalidRequestException("E-mail ou senha inválidos."));
        if (!passwordEncoder.matches(password, account.passwordHash())) {
            throw new InvalidRequestException("E-mail ou senha inválidos.");
        }
        return account;
    }

    public UserAccount checkCredentials(String email, String password, AccountRole role) {
        UserAccount account = checkCredentials(email, password);
        if (role == null || account.role() != role)
            throw new InvalidRequestException("E-mail, senha ou perfil inválidos. Confira Paciente/Nutricionista.");
        return account;
    }

    public UserAccount find(UUID id) {
        return repository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Usuário não encontrado."));
    }

    public synchronized UserAccount update(UUID id, String name, LocalDate birthDate, String email,
            String phone, String currentPassword, String newPassword) {
        UserAccount current = find(id);
        String normalizedEmail = email.trim().toLowerCase(Locale.ROOT);
        if (!current.email().equals(normalizedEmail) || newPassword != null) {
            validatePassword(currentPassword);
            if (!passwordEncoder.matches(currentPassword, current.passwordHash())) {
                throw new InvalidRequestException("Confirme sua senha atual para alterar o e-mail ou a senha.");
            }
        }
        if (repository.findByEmail(normalizedEmail).filter(a -> !a.id().equals(id)).isPresent()) {
            throw new InvalidRequestException("Este e-mail já está cadastrado.");
        }
        String hash = current.passwordHash();
        if (newPassword != null) {
            validatePassword(newPassword);
            if (newPassword.length() < 8) throw new InvalidRequestException("A nova senha deve ter pelo menos 8 caracteres.");
            hash = passwordEncoder.encode(newPassword);
        }
        return repository.save(new UserAccount(current.id(), name.trim(), birthDate, normalizedEmail,
                phone == null ? null : phone.trim(), current.document(), hash, current.role(), current.createdAt()));
    }

    public void requirePatient(UUID id) {
        if (find(id).role() != AccountRole.PACIENTE) {
            throw new InvalidRequestException("A conta informada não é de um paciente.");
        }
    }

    private void validatePassword(String password) {
        if (password == null || password.isEmpty()
                || password.getBytes(StandardCharsets.UTF_8).length > 72) {
            throw new InvalidRequestException("A senha deve ter no máximo 72 bytes em UTF-8; acentos e emojis ocupam mais de um byte.");
        }
    }

    public List<UserAccount> searchPatients(String query) {
        String text = query == null ? "" : query.trim().toLowerCase(Locale.ROOT);
        if (text.isEmpty()) {
            return List.of();
        }
        String digits = text.replaceAll("\\D", "");
        boolean cpfQuery = !digits.isEmpty() && text.matches("[0-9.\\-\\s]+");
        return repository.findByRole(AccountRole.PACIENTE).stream()
                .filter(account -> cpfQuery
                        ? account.document().replaceAll("\\D", "").startsWith(digits)
                        : account.fullName().toLowerCase(Locale.ROOT).startsWith(text) || account.email().startsWith(text))
                .toList();
    }
}
