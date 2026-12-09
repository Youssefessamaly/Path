package com.internplatform.internshipapplication;

public enum ApplicationQuestionType {
    SHORT_TEXT,
    LONG_TEXT,
    /** Single-select only (radio buttons) — owns 2-10 InternshipApplicationQuestionOption rows.
     *  Multi-select is a possible future enhancement, not supported here. */
    MULTIPLE_CHOICE
}
