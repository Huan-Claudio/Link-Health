CREATE TABLE invitation_acceptance_notices (
    id UUID PRIMARY KEY,
    follow_up_id UUID NOT NULL UNIQUE REFERENCES follow_ups(id),
    nutritionist_id UUID NOT NULL REFERENCES user_accounts(id),
    patient_id UUID NOT NULL REFERENCES user_accounts(id),
    accepted_at TIMESTAMPTZ NOT NULL,
    acknowledged_at TIMESTAMPTZ
);

CREATE INDEX invitation_acceptance_pending_idx
    ON invitation_acceptance_notices(nutritionist_id, accepted_at, id)
    WHERE acknowledged_at IS NULL;
