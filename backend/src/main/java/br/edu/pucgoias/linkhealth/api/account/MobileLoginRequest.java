package br.edu.pucgoias.linkhealth.api.account;

import br.edu.pucgoias.linkhealth.domain.AccountRole;
import jakarta.validation.constraints.*;

public record MobileLoginRequest(@NotBlank @Email @Size(max = 150) String email,
        @NotBlank @Size(max = 72) String password, @NotNull AccountRole role) {}
