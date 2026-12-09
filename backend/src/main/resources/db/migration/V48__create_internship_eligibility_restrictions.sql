-- Optional, additive eligibility gates a company can set on an internship. Unlike
-- internship_target_majors (V9, feed-scoring only — never blocks an application), an empty
-- set here means "open to everyone"; a non-empty set is enforced at application submission.
-- Both apply equally to free and PATH Plus students (never a PATH Plus feature).

CREATE TABLE internship_allowed_universities (
    internship_id UUID NOT NULL,
    university_name VARCHAR(200) NOT NULL,

    CONSTRAINT pk_internship_allowed_universities
        PRIMARY KEY (internship_id, university_name),

    CONSTRAINT fk_internship_allowed_universities_internship
        FOREIGN KEY (internship_id)
        REFERENCES internships(id)
        ON DELETE CASCADE
);

CREATE TABLE internship_allowed_majors (
    internship_id UUID NOT NULL,
    major_name VARCHAR(150) NOT NULL,

    CONSTRAINT pk_internship_allowed_majors
        PRIMARY KEY (internship_id, major_name),

    CONSTRAINT fk_internship_allowed_majors_internship
        FOREIGN KEY (internship_id)
        REFERENCES internships(id)
        ON DELETE CASCADE
);
