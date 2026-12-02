package br.edu.pucgoias.linkhealth.domain;

import java.time.Instant;
import java.util.*;

public interface InvitationAcceptanceNoticeRepository {
    void create(InvitationAcceptanceNotice notice);
    Optional<InvitationAcceptanceNotice> find(UUID id);
    List<InvitationAcceptanceNotice> pending(UUID nutritionistId);
    void acknowledge(UUID id, UUID nutritionistId, Instant at);
    void dismissPending(UUID nutritionistId, Instant at);
}
