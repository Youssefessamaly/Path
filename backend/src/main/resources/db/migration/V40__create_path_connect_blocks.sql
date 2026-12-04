-- PATH Plus / PATH Connect (Phase 2): a student-initiated block, hiding one representative
-- from that student's own directory and request flow — never affects any other student's
-- view of that representative.
CREATE TABLE path_connect_blocks (
    id UUID PRIMARY KEY,

    intern_user_id UUID NOT NULL,
    representative_id UUID NOT NULL,

    created_at TIMESTAMP WITH TIME ZONE NOT NULL,

    CONSTRAINT fk_path_connect_blocks_intern
        FOREIGN KEY (intern_user_id) REFERENCES users(id) ON DELETE CASCADE,
    CONSTRAINT fk_path_connect_blocks_representative
        FOREIGN KEY (representative_id) REFERENCES path_connect_representatives(id) ON DELETE CASCADE
);

CREATE UNIQUE INDEX uk_path_connect_blocks_intern_representative
    ON path_connect_blocks (intern_user_id, representative_id);
