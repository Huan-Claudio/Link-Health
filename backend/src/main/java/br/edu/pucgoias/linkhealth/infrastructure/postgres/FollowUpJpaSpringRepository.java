package br.edu.pucgoias.linkhealth.infrastructure.postgres;

import java.util.List;
import java.util.UUID;
import java.util.Optional;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

interface FollowUpJpaSpringRepository extends JpaRepository<FollowUpEntity, UUID> {
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select f from FollowUpEntity f where f.id = :id")
    Optional<FollowUpEntity> findByIdForUpdate(@Param("id") UUID id);

    @Query(value = "select patient_id from follow_ups where id = :id", nativeQuery = true)
    Optional<UUID> findPatientId(@Param("id") UUID id);

    @Query(value = "select user_id from patients where user_id = :id for update", nativeQuery = true)
    Optional<UUID> lockPatient(@Param("id") UUID id);

    List<FollowUpEntity> findAllByNutritionistIdOrderByInvitedAtAsc(UUID nutritionistId);

    List<FollowUpEntity> findAllByPatientIdOrderByInvitedAtAsc(UUID patientId);
}
