package br.edu.pucgoias.linkhealth.domain;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface FollowUpRepository {
    Optional<FollowUp> findById(UUID id);

    /** Leitura usada dentro da transacao que altera o convite/acompanhamento. */
    Optional<FollowUp> findByIdForUpdate(UUID id);

    Optional<UUID> findPatientId(UUID followUpId);

    /** Serializa as mudancas de vinculo de um mesmo paciente, inclusive entre instancias. */
    void lockPatient(UUID patientId);

    List<FollowUp> findByNutritionistId(UUID nutritionistId);

    List<FollowUp> findByPatientId(UUID patientId);

    FollowUp save(FollowUp followUp);
}
