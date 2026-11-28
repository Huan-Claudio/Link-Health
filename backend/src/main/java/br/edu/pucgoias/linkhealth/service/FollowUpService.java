package br.edu.pucgoias.linkhealth.service;

import br.edu.pucgoias.linkhealth.api.error.InvalidRequestException;
import br.edu.pucgoias.linkhealth.api.error.ResourceNotFoundException;
import br.edu.pucgoias.linkhealth.domain.AccountRole;
import br.edu.pucgoias.linkhealth.domain.FollowUp;
import br.edu.pucgoias.linkhealth.domain.FollowUpRepository;
import br.edu.pucgoias.linkhealth.domain.FollowUpStatus;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Profile({"local", "postgres"})
public class FollowUpService {
    private final FollowUpRepository repository;
    private final UserAccountService accounts;

    public FollowUpService(FollowUpRepository repository, UserAccountService accounts) {
        this.repository = repository;
        this.accounts = accounts;
    }

    @Transactional
    public synchronized FollowUp invite(UUID nutritionistId, UUID patientId, String objective, Integer waterGoalMl) {
        if (accounts.find(nutritionistId).role() != AccountRole.NUTRICIONISTA) {
            throw new InvalidRequestException("O convite deve ser feito por um nutricionista.");
        }
        if (accounts.find(patientId).role() != AccountRole.PACIENTE) {
            throw new InvalidRequestException("O convite deve ser enviado a um paciente.");
        }
        boolean existing = repository.findByNutritionistId(nutritionistId).stream()
                .anyMatch(item -> item.patientId().equals(patientId)
                        && (item.status() == FollowUpStatus.PENDENTE || item.status() == FollowUpStatus.ATIVO));
        if (existing) {
            throw new InvalidRequestException("Já existe um convite ou acompanhamento para este paciente.");
        }
        if (waterGoalMl != null && waterGoalMl <= 0) {
            throw new InvalidRequestException("A meta de água deve ser maior que zero.");
        }
        return repository.save(new FollowUp(UUID.randomUUID(), nutritionistId, patientId,
                FollowUpStatus.PENDENTE, normalizeObjective(objective), waterGoalMl, Instant.now()));
    }

    @Transactional
    public synchronized FollowUp respond(UUID followUpId, UUID patientId, boolean accept) {
        FollowUp current = lock(followUpId);
        if (!current.patientId().equals(patientId)) {
            throw new InvalidRequestException("O convite não pertence a este paciente.");
        }
        if (current.status() != FollowUpStatus.PENDENTE) {
            throw new InvalidRequestException("Este convite já foi respondido.");
        }
        return repository.save(new FollowUp(current.id(), current.nutritionistId(), current.patientId(),
                accept ? FollowUpStatus.ATIVO : FollowUpStatus.RECUSADO,
                current.objective(), current.waterGoalMl(), current.invitedAt()));
    }

    @Transactional
    public synchronized FollowUp updateDetails(UUID followUpId, UUID nutritionistId,
            String objective, Integer waterGoalMl) {
        FollowUp current = requireActiveNutritionist(followUpId, nutritionistId);
        if (waterGoalMl != null && waterGoalMl <= 0) {
            throw new InvalidRequestException("A meta de água deve ser maior que zero.");
        }
        return repository.save(new FollowUp(current.id(), current.nutritionistId(), current.patientId(),
                current.status(), normalizeObjective(objective), waterGoalMl, current.invitedAt()));
    }

    @Transactional
    public synchronized FollowUp deactivate(UUID followUpId, UUID nutritionistId) {
        FollowUp current = requireActiveNutritionist(followUpId, nutritionistId);
        return repository.save(new FollowUp(current.id(), current.nutritionistId(), current.patientId(),
                FollowUpStatus.INATIVO, current.objective(), current.waterGoalMl(), current.invitedAt()));
    }

    private String normalizeObjective(String objective) {
        if (objective == null) {
            return null;
        }
        String text = objective.trim();
        if (text.length() > 100) {
            throw new InvalidRequestException("O objetivo deve ter no máximo 100 caracteres.");
        }
        return text;
    }

    private FollowUp requireActiveNutritionist(UUID followUpId, UUID nutritionistId) {
        FollowUp current = lock(followUpId);
        if (!current.nutritionistId().equals(nutritionistId)) {
            throw new InvalidRequestException("O acompanhamento não pertence a este nutricionista.");
        }
        if (current.status() != FollowUpStatus.ATIVO) {
            throw new InvalidRequestException("É necessário um acompanhamento ativo.");
        }
        return current;
    }

    public FollowUp find(UUID id) {
        return repository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Acompanhamento não encontrado."));
    }

    private FollowUp lock(UUID id) {
        // O bloqueio permanece ate commit/rollback, inclusive entre instancias da API.
        return repository.findByIdForUpdate(id)
                .orElseThrow(() -> new ResourceNotFoundException("Acompanhamento não encontrado."));
    }

    public List<FollowUp> byNutritionist(UUID nutritionistId) {
        if (accounts.find(nutritionistId).role() != AccountRole.NUTRICIONISTA) {
            throw new InvalidRequestException("Usuário não é nutricionista.");
        }
        return repository.findByNutritionistId(nutritionistId);
    }

    public List<FollowUp> byPatient(UUID patientId) {
        if (accounts.find(patientId).role() != AccountRole.PACIENTE) {
            throw new InvalidRequestException("Usuário não é paciente.");
        }
        return repository.findByPatientId(patientId);
    }
}
