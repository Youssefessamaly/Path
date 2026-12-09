-- Adds MULTIPLE_CHOICE as a third application question type, alongside the existing
-- SHORT_TEXT/LONG_TEXT from V14. A MULTIPLE_CHOICE question owns 2-10 answer options; the
-- student picks exactly one (single-select only — multi-select is a possible future
-- enhancement, not built here). Purely additive: no existing row, column, or constraint from
-- V14 is dropped, only widened/extended.

CREATE TABLE internship_application_question_options (
    id UUID PRIMARY KEY,

    question_id UUID NOT NULL,

    option_text VARCHAR(200) NOT NULL,
    display_order INTEGER NOT NULL,

    created_at TIMESTAMP WITH TIME ZONE NOT NULL,
    updated_at TIMESTAMP WITH TIME ZONE NOT NULL,

    CONSTRAINT fk_internship_application_question_options_question
        FOREIGN KEY (question_id)
        REFERENCES internship_application_questions(id)
        ON DELETE CASCADE
);

CREATE INDEX idx_internship_application_question_options_question_order
    ON internship_application_question_options (question_id, display_order);

ALTER TABLE internship_application_questions
    DROP CONSTRAINT chk_internship_application_questions_type;

ALTER TABLE internship_application_questions
    ADD CONSTRAINT chk_internship_application_questions_type
        CHECK (question_type IN ('SHORT_TEXT', 'LONG_TEXT', 'MULTIPLE_CHOICE'));

-- Which option a MULTIPLE_CHOICE answer snapshot selected. Nullable — always null for
-- SHORT_TEXT/LONG_TEXT answers (historical rows included, via the default below). Restricted
-- rather than cascaded, same as fk_internship_application_answers_question in V14: an
-- answered option can never be deleted out from under its answers (in practice questions and
-- their options already freeze once any application exists).
ALTER TABLE internship_application_answers
    ADD COLUMN selected_option_id UUID NULL;

ALTER TABLE internship_application_answers
    ADD CONSTRAINT fk_internship_application_answers_selected_option
        FOREIGN KEY (selected_option_id)
        REFERENCES internship_application_question_options(id)
        ON DELETE RESTRICT;

ALTER TABLE internship_application_answers
    DROP CONSTRAINT chk_internship_application_answers_type;

ALTER TABLE internship_application_answers
    ADD CONSTRAINT chk_internship_application_answers_type
        CHECK (question_type_snapshot IN ('SHORT_TEXT', 'LONG_TEXT', 'MULTIPLE_CHOICE'));
