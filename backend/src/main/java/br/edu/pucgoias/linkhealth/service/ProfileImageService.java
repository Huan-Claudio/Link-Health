package br.edu.pucgoias.linkhealth.service;

import br.edu.pucgoias.linkhealth.api.error.*;
import br.edu.pucgoias.linkhealth.domain.*;
import br.edu.pucgoias.linkhealth.infrastructure.security.PhotoEncryptionService;
import java.awt.Color;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.*;
import java.util.*;
import javax.imageio.ImageIO;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

@Service
public class ProfileImageService {
    private final ProfileImageRepository repository;
    private final PhotoEncryptionService encryption;
    private final EvolutionPhotoRecordService validator;
    public ProfileImageService(ProfileImageRepository repository, PhotoEncryptionService encryption,
            EvolutionPhotoRecordService validator) {
        this.repository = repository; this.encryption = encryption; this.validator = validator;
    }
    public ProfileImage metadata(UUID account) {
        return repository.find(account).orElse(new ProfileImage(account, "INITIALS", null, null, null));
    }
    @Transactional
    public void avatar(UUID account, String code) {
        if (code == null || !Set.of("INITIALS", "BLUE", "GREEN", "PURPLE").contains(code))
            throw new InvalidRequestException("Escolha um dos avatares disponíveis.");
        repository.save(new ProfileImage(account, code, null, null, UUID.randomUUID()));
    }
    @Transactional
    public void upload(UUID account, MultipartFile file) {
        validator.validateUpload(file); // Reutiliza validacao real de JPEG/PNG, dimensoes e limite de 5 MB.
        try {
            BufferedImage source;
            try (InputStream input = file.getInputStream()) { source = ImageIO.read(input); }
            if (source == null) throw new InvalidRequestException("A foto não é válida.");
            int side = Math.min(source.getWidth(), source.getHeight());
            int size = Math.min(512, side);
            BufferedImage clean = new BufferedImage(size, size, BufferedImage.TYPE_INT_RGB);
            var graphics = clean.createGraphics();
            try {
                graphics.setColor(Color.WHITE); graphics.fillRect(0, 0, size, size);
                graphics.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
                int x = (source.getWidth() - side) / 2, y = (source.getHeight() - side) / 2;
                graphics.drawImage(source, 0, 0, size, size, x, y, x + side, y + side, null);
            } finally { graphics.dispose(); source.flush(); }
            ByteArrayOutputStream bytes = new ByteArrayOutputStream();
            ImageIO.write(clean, "jpeg", bytes); clean.flush();
            byte[] encrypted = encryption.encrypt(new ByteArrayInputStream(bytes.toByteArray()));
            repository.save(new ProfileImage(account, null, encrypted, "image/jpeg", UUID.randomUUID()));
        } catch (IOException e) { throw new InvalidRequestException("Não foi possível preparar a foto do perfil."); }
    }
    public byte[] content(UUID account) {
        ProfileImage image = repository.find(account)
                .filter(i -> i.encryptedContent() != null)
                .orElseThrow(() -> new ResourceNotFoundException("Este perfil não tem foto cadastrada."));
        return encryption.decrypt(image.encryptedContent());
    }
}
