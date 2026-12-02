package br.edu.pucgoias.linkhealth.service;

import br.edu.pucgoias.linkhealth.api.error.ForbiddenOperationException;
import br.edu.pucgoias.linkhealth.domain.*;
import java.time.*;
import java.util.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class InvitationAcceptanceService {
    private final InvitationAcceptanceNoticeRepository notices;
    private final NotificationPreferencesRepository preferences;
    private final ClinicalAccessService access;
    private final UserAccountService accounts;
    private final Clock clock;
    public InvitationAcceptanceService(InvitationAcceptanceNoticeRepository notices,NotificationPreferencesRepository preferences,
            ClinicalAccessService access,UserAccountService accounts,Clock clock) {
        this.notices=notices;this.preferences=preferences;this.access=access;this.accounts=accounts;this.clock=clock;
    }
    public record Notice(UUID id, UUID followUpId, UUID patientId, String patientName, Instant acceptedAt) {}
    public record Inbox(UUID nutritionistId, boolean enabled, List<Notice> notices) {}

    /** Executado na mesma transação que aceita o convite; não gera avisos para vínculos antigos. */
    @Transactional
    public void accepted(FollowUp followUp) {
        preferences.lockAccount(followUp.nutritionistId());
        Instant now=clock.instant();
        boolean enabled=preferences.find(followUp.nutritionistId()).map(NotificationPreferences::enabled).orElse(true);
        notices.create(new InvitationAcceptanceNotice(UUID.randomUUID(),followUp.id(),followUp.nutritionistId(),
                followUp.patientId(),now,enabled?null:now));
    }
    private UUID owner() {
        var actor=access.current();
        if(actor.role()!=AccountRole.NUTRICIONISTA)throw new ForbiddenOperationException("Os avisos de aceite pertencem ao nutricionista.");
        return actor.accountId();
    }
    @Transactional(readOnly=true)
    public Inbox inbox() {
        UUID id=owner();
        boolean enabled=preferences.find(id).map(NotificationPreferences::enabled).orElse(true);
        List<Notice> pending=enabled?notices.pending(id).stream().map(n->new Notice(n.id(),n.followUpId(),n.patientId(),
                accounts.find(n.patientId()).fullName(),n.acceptedAt())).toList():List.of();
        return new Inbox(id,enabled,pending);
    }
    @Transactional
    public int acknowledge(List<UUID> ids) {
        UUID id=owner();
        // Valida o lote inteiro antes de consumi-lo, inclusive quando a confirmação é repetida.
        for(UUID noticeId:ids) if(notices.find(noticeId).filter(n->n.nutritionistId().equals(id)).isEmpty())
            throw new ForbiddenOperationException("O aviso não pertence a este nutricionista.");
        for(UUID noticeId:new HashSet<>(ids))notices.acknowledge(noticeId,id,clock.instant());
        return new HashSet<>(ids).size();
    }
}
