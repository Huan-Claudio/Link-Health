-- Acrescenta a linha do tempo sem alterar nomes, refeicoes ou registros existentes.
ALTER TABLE follow_ups ADD COLUMN ended_at TIMESTAMPTZ;
ALTER TABLE meal_plans ADD COLUMN published_at TIMESTAMPTZ;
ALTER TABLE meal_plans ADD COLUMN valid_until TIMESTAMPTZ;
ALTER TABLE planned_meals ADD COLUMN logical_id UUID;
UPDATE planned_meals SET logical_id = id;
ALTER TABLE planned_meals ALTER COLUMN logical_id SET NOT NULL;

-- A data de publicacao dos planos antigos nao foi armazenada. Somente o plano
-- atualmente vigente passa a ter cobertura conhecida a partir desta migracao.
UPDATE meal_plans p SET published_at = CURRENT_TIMESTAMP
FROM follow_ups f WHERE p.follow_up_id = f.id AND p.active AND f.status = 'ATIVO';
CREATE INDEX idx_meal_plans_timeline ON meal_plans (follow_up_id, published_at);

ALTER TABLE meal_records ADD COLUMN logical_meal_id UUID;
ALTER TABLE meal_records ADD COLUMN completed BOOLEAN NOT NULL DEFAULT TRUE;
UPDATE meal_records r SET logical_meal_id = m.logical_id
FROM planned_meals m WHERE r.meal_plan_item_id = m.id;
CREATE UNIQUE INDEX uq_meal_completion_logical_day ON meal_records
    (patient_id, logical_meal_id, ((consumed_at AT TIME ZONE 'America/Sao_Paulo')::date))
    WHERE logical_meal_id IS NOT NULL;

CREATE TABLE patient_daily_notes (
    patient_id UUID NOT NULL REFERENCES patients(user_id),
    record_date DATE NOT NULL,
    notes VARCHAR(500) NOT NULL,
    updated_at TIMESTAMPTZ NOT NULL,
    PRIMARY KEY (patient_id, record_date)
);
