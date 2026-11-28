package br.edu.pucgoias.linkhealth.domain;

import java.util.UUID;

/** Conteudo criptografado ou avatar escolhido; a identidade pertence sempre a conta. */
public record ProfileImage(UUID accountId, String avatarCode, byte[] encryptedContent,
        String contentType, UUID version) {}
