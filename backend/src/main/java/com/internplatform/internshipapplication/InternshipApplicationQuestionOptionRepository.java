package com.internplatform.internshipapplication;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Collection;
import java.util.List;
import java.util.UUID;

public interface InternshipApplicationQuestionOptionRepository extends JpaRepository<InternshipApplicationQuestionOption, UUID> {

    List<InternshipApplicationQuestionOption> findAllByQuestionIdOrderByDisplayOrderAscCreatedAtAsc(UUID questionId);

    /** Bulk load for a whole question set at once (listing/validation) — avoids one query per
     *  MULTIPLE_CHOICE question. */
    List<InternshipApplicationQuestionOption> findAllByQuestionIdInOrderByDisplayOrderAscCreatedAtAsc(
            Collection<UUID> questionIds);

    void deleteAllByQuestionId(UUID questionId);
}
