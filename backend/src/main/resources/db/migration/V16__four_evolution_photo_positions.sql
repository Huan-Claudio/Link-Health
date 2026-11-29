-- Mantem a lateral antiga sem presumir se a imagem e do lado direito ou esquerdo.
ALTER TABLE evolution_assessments ALTER COLUMN side_photo_id DROP NOT NULL;
ALTER TABLE evolution_assessments
    ADD COLUMN right_side_photo_id UUID UNIQUE REFERENCES evolution_photo_records(id),
    ADD COLUMN left_side_photo_id UUID UNIQUE REFERENCES evolution_photo_records(id);

-- Uma avaliacao usa o formato antigo de tres fotos ou as quatro posicoes explicitas.
ALTER TABLE evolution_assessments ADD CONSTRAINT ck_assessment_photo_positions CHECK (
    (side_photo_id IS NOT NULL AND right_side_photo_id IS NULL AND left_side_photo_id IS NULL)
    OR
    (side_photo_id IS NULL AND right_side_photo_id IS NOT NULL AND left_side_photo_id IS NOT NULL)
);
ALTER TABLE evolution_assessments ADD CONSTRAINT ck_assessment_distinct_sides CHECK (
    right_side_photo_id IS NULL OR (
        right_side_photo_id <> front_photo_id AND right_side_photo_id <> back_photo_id
        AND left_side_photo_id <> front_photo_id AND left_side_photo_id <> back_photo_id
        AND right_side_photo_id <> left_side_photo_id
    )
);
