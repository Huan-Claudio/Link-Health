package br.edu.pucgoias.linkhealth.infrastructure.local;

import br.edu.pucgoias.linkhealth.domain.*;
import java.time.Instant;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Repository;

@Repository
@Profile("local")
public class LocalInvitationAcceptanceNoticeRepository implements InvitationAcceptanceNoticeRepository {
    private final Map<UUID,InvitationAcceptanceNotice> rows=new ConcurrentHashMap<>();
    public synchronized void create(InvitationAcceptanceNotice notice) {
        if(rows.values().stream().noneMatch(n->n.followUpId().equals(notice.followUpId()))) rows.put(notice.id(),notice);
    }
    public Optional<InvitationAcceptanceNotice> find(UUID id) { return Optional.ofNullable(rows.get(id)); }
    public List<InvitationAcceptanceNotice> pending(UUID nutritionistId) {
        return rows.values().stream().filter(n->n.nutritionistId().equals(nutritionistId)&&n.acknowledgedAt()==null)
                .sorted(Comparator.comparing(InvitationAcceptanceNotice::acceptedAt).thenComparing(InvitationAcceptanceNotice::id))
                .limit(100).toList();
    }
    public void acknowledge(UUID id, UUID nutritionistId, Instant at) {
        rows.computeIfPresent(id,(key,n)->n.nutritionistId().equals(nutritionistId)&&n.acknowledgedAt()==null
                ?new InvitationAcceptanceNotice(n.id(),n.followUpId(),n.nutritionistId(),n.patientId(),n.acceptedAt(),at):n);
    }
    public void dismissPending(UUID nutritionistId, Instant at) {
        rows.values().stream().filter(n->n.nutritionistId().equals(nutritionistId))
                .forEach(n->acknowledge(n.id(),nutritionistId,at));
    }
}
