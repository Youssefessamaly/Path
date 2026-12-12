package com.internplatform.internshipapplication;

import com.internplatform.ats.candidate.ApplicationSubmittedEvent;
import com.internplatform.moderation.ModerationService;
import com.internplatform.companyprofile.CompanyProfile;
import com.internplatform.companyprofile.CompanyProfileRepository;
import com.internplatform.profilephoto.ProfilePhotoUrls;
import com.internplatform.internprofile.CvStorageService;
import com.internplatform.internprofile.InternProfile;
import com.internplatform.internprofile.InternProfileRepository;
import com.internplatform.internship.AcademicYearEligibility;
import com.internplatform.internship.ApplicationMethod;
import com.internplatform.internship.Internship;
import com.internplatform.internship.InternshipEligibility;
import com.internplatform.internship.InternshipRepository;
import com.internplatform.internship.InternshipStatus;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.web.server.ResponseStatusException;

import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

@Service
public class InternshipApplicationService {

    private static final int MAX_SHORT_TEXT_ANSWER_LENGTH = 500;
    private static final int MAX_LONG_TEXT_ANSWER_LENGTH = 5000;

    private static final String EXTERNAL_APPLICATION_METHOD_MESSAGE =
            "This internship accepts applications on the company's website, not inside Pathora";

    private final InternshipApplicationRepository applicationRepository;
    private final InternshipApplicationQuestionRepository questionRepository;
    private final InternshipApplicationQuestionOptionRepository optionRepository;
    private final InternshipApplicationAnswerRepository answerRepository;
    private final InternProfileRepository internProfileRepository;
    private final InternshipRepository internshipRepository;
    private final CompanyProfileRepository companyProfileRepository;
    private final CvStorageService cvStorageService;
    private final ApplicationEventPublisher eventPublisher;
    private final ModerationService moderation;

    public InternshipApplicationService(
            InternshipApplicationRepository applicationRepository,
            InternshipApplicationQuestionRepository questionRepository,
            InternshipApplicationQuestionOptionRepository optionRepository,
            InternshipApplicationAnswerRepository answerRepository,
            InternProfileRepository internProfileRepository,
            InternshipRepository internshipRepository,
            CompanyProfileRepository companyProfileRepository,
            CvStorageService cvStorageService,
            ApplicationEventPublisher eventPublisher, ModerationService moderation
    ) {
        this.applicationRepository = applicationRepository;
        this.questionRepository = questionRepository;
        this.optionRepository = optionRepository;
        this.answerRepository = answerRepository;
        this.internProfileRepository = internProfileRepository;
        this.internshipRepository = internshipRepository;
        this.companyProfileRepository = companyProfileRepository;
        this.cvStorageService = cvStorageService;
        this.eventPublisher = eventPublisher;
        this.moderation = moderation;
    }

    @Transactional
    public InternshipApplicationResponse submitApplication(
            UUID userId, UUID internshipId, InternshipApplicationRequest request
    ) {
        InternProfile profile = requireCompletedInternProfile(userId);
        Internship internship = requireEligibleInternship(internshipId, profile);

        // EXTERNAL internships are real and visible (they already passed the eligibility
        // lookup above) — they get their own clear 400 rather than being folded into the
        // generic "not found" 404, since the client needs to tell the two cases apart to
        // decide whether to show this form at all or just open externalApplicationUrl.
        if (internship.getApplicationMethod() == ApplicationMethod.EXTERNAL) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, EXTERNAL_APPLICATION_METHOD_MESSAGE);
        }

        // University/major restrictions (V48) are deliberately NOT folded into the generic
        // 404 above — unlike academic-year eligibility, the internship stays visible/browsable
        // to an ineligible student, so submission must explain clearly why it was rejected.
        InternshipEligibility.Result eligibility = InternshipEligibility.evaluate(internship, profile);
        if (!eligibility.eligible()) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, eligibility.reason());
        }

        if (profile.getCvStorageKey() == null) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Upload a CV to your profile before applying to this internship"
            );
        }

        if (applicationRepository.existsByInternshipIdAndInternProfileId(internship.getId(), profile.getId())) {
            throw duplicateApplication();
        }

        // 1-2. Validate the application and its answers BEFORE anything is mutated — a thrown
        // exception here leaves the CV untouched and creates no application/answer rows.
        List<InternshipApplicationQuestion> questions =
                questionRepository.findAllByInternshipIdOrderByDisplayOrderAscCreatedAtAsc(internship.getId());
        List<ValidatedAnswer> validatedAnswers = validateAnswers(questions, request.answers());

        // 3. Independent, physically separate copy of the CV bytes as they stand right now —
        // never the live storage key, so a later CV replacement on the profile (which deletes
        // its old file) can never affect what this application represents.
        byte[] cvSnapshotBytes = cvStorageService.read(profile.getCvStorageKey());
        String cvSnapshotStorageKey = cvStorageService.storeSnapshot(profile.getId(), cvSnapshotBytes);
        // If saving the application fails, remove the orphaned R2 snapshot.
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override public void afterCompletion(int status) {
                if (status != STATUS_COMMITTED) cvStorageService.delete(cvSnapshotStorageKey);
            }
        });

        // 4. Create the application (always APPLIED).
        InternshipApplication application = new InternshipApplication(internship.getId(), profile.getId());
        application.setCoverLetter(request.coverLetter());
        application.setLinkedinUrl(request.linkedinUrl());
        application.setPortfolioUrl(request.portfolioUrl());
        application.setCvFileName(profile.getCvOriginalFilename());
        application.setCvStorageKey(cvSnapshotStorageKey);
        application.setCvContentType(profile.getCvContentType());
        application.setCvSizeBytes(profile.getCvSizeBytes());
        application.setCvUploadedAt(profile.getCvUploadedAt());
        application.setAiAnalysisConsent(
                Boolean.TRUE.equals(request.aiAnalysisConsent()), OffsetDateTime.now(ZoneOffset.UTC));

        InternshipApplication saved;
        try {
            saved = applicationRepository.saveAndFlush(application);
        } catch (DataIntegrityViolationException exception) {
            // The pre-check above lost a race to a concurrent request — the DB's
            // UNIQUE(internship_id, intern_profile_id) constraint is the final backstop.
            throw duplicateApplication();
        }

        // 5. Create the answer snapshot rows.
        List<InternshipApplicationAnswer> answerEntities = validatedAnswers.stream()
                .map(answer -> toAnswerEntity(saved.getId(), answer))
                .toList();
        answerRepository.saveAll(answerEntities);

        // 6. Notify the ATS to place this application in its internship's pipeline, if one is
        // assigned — handled strictly after this transaction commits (see
        // AtsApplicationIntakeService), so nothing about that can ever affect this submission.
        eventPublisher.publishEvent(new ApplicationSubmittedEvent(saved.getId(), internship.getId()));

        return toResponse(saved, internship.getTitle(), companyNameFor(internship), toAnswerResponses(answerEntities));
    }

    @Transactional(readOnly = true)
    public List<InternshipApplicationQuestionResponse> getApplicationQuestions(UUID userId, UUID internshipId) {
        InternProfile profile = requireCompletedInternProfile(userId);
        Internship internship = requireEligibleInternship(internshipId, profile);

        // Same explicit rejection as submission — consistent across the whole "can I apply
        // internally to this internship" question so the client never sees an ambiguous empty
        // list standing in for "this is actually an EXTERNAL internship."
        if (internship.getApplicationMethod() == ApplicationMethod.EXTERNAL) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, EXTERNAL_APPLICATION_METHOD_MESSAGE);
        }

        List<InternshipApplicationQuestion> questions =
                questionRepository.findAllByInternshipIdOrderByDisplayOrderAscCreatedAtAsc(internship.getId());
        List<UUID> questionIds = questions.stream().map(InternshipApplicationQuestion::getId).toList();
        Map<UUID, List<InternshipApplicationQuestionOption>> optionsByQuestionId =
                optionRepository.findAllByQuestionIdInOrderByDisplayOrderAscCreatedAtAsc(questionIds).stream()
                        .collect(Collectors.groupingBy(InternshipApplicationQuestionOption::getQuestionId));

        return questions.stream()
                .map(question -> toQuestionResponse(
                        question, optionsByQuestionId.getOrDefault(question.getId(), List.of())))
                .toList();
    }

    @Transactional(readOnly = true)
    public List<InternshipApplicationResponse> listOwnApplications(UUID userId) {
        InternProfile profile = requireCompletedInternProfile(userId);

        return applicationRepository.findAllByInternProfileIdOrderByAppliedAtDesc(profile.getId()).stream()
                .map(this::toCompactResponse)
                .toList();
    }

    @Transactional(readOnly = true)
    public InternshipApplicationResponse getOwnApplication(UUID userId, UUID applicationId) {
        InternProfile profile = requireCompletedInternProfile(userId);

        InternshipApplication application = applicationRepository
                .findByIdAndInternProfileId(applicationId, profile.getId())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Application not found"));

        return toResponseWithAnswers(application);
    }

    /**
     * Withdraws a previously granted AI-analysis consent for one specific application — the
     * applicant's own choice, reversible at any time, independent of recruiter action. Does
     * NOT delete or alter any AI suggestion a recruiter may already have seen on screen before
     * this call: CompanyAiAssistService never persists AI suggestions server-side (see its own
     * class doc — "writes NOTHING"), so there is no stored AI result row to invalidate here.
     * This only prevents any FUTURE "Analyze with AI" call for this application — enforced by
     * CompanyAiAssistService#analyzeEvidence re-reading this flag fresh on every call, with no
     * caching anywhere in between. Idempotent: withdrawing already-withdrawn (or never-granted)
     * consent succeeds and simply leaves it false. Granting consent is only ever possible at
     * submission time (see submitApplication) — this method can only move true to false.
     */
    @Transactional
    public InternshipApplicationResponse withdrawAiAnalysisConsent(UUID userId, UUID applicationId) {
        InternProfile profile = requireCompletedInternProfile(userId);

        InternshipApplication application = applicationRepository
                .findByIdAndInternProfileId(applicationId, profile.getId())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Application not found"));

        application.setAiAnalysisConsent(false, null);
        InternshipApplication saved = applicationRepository.saveAndFlush(application);

        return toResponseWithAnswers(saved);
    }

    /**
     * Validates submitted answers against the internship's currently configured questions and
     * returns the validated, trimmed set ready to snapshot. Rules (checked per submitted
     * answer, in order): the question must belong to this internship (an unknown id and an id
     * from another internship both simply aren't in the map, so both collapse to the same
     * "unknown question" 400); no question may be answered twice in one submission; an answer
     * may not exceed the max length for its question's type. After processing every submitted
     * answer, every REQUIRED question from the live set must have a non-blank answer, or the
     * whole submission is rejected — an optional question may be omitted entirely, and zero
     * configured questions always succeeds trivially.
     */
    private List<ValidatedAnswer> validateAnswers(
            List<InternshipApplicationQuestion> questions,
            List<InternshipApplicationAnswerRequest> submittedAnswers
    ) {
        Map<UUID, InternshipApplicationQuestion> questionsById = questions.stream()
                .collect(Collectors.toMap(InternshipApplicationQuestion::getId, question -> question));

        List<UUID> multipleChoiceQuestionIds = questions.stream()
                .filter(question -> question.getQuestionType() == ApplicationQuestionType.MULTIPLE_CHOICE)
                .map(InternshipApplicationQuestion::getId)
                .toList();
        Map<UUID, List<InternshipApplicationQuestionOption>> optionsByQuestionId =
                optionRepository.findAllByQuestionIdInOrderByDisplayOrderAscCreatedAtAsc(multipleChoiceQuestionIds)
                        .stream()
                        .collect(Collectors.groupingBy(InternshipApplicationQuestionOption::getQuestionId));

        List<InternshipApplicationAnswerRequest> safeSubmitted =
                submittedAnswers != null ? submittedAnswers : List.of();

        Map<UUID, ValidatedAnswer> validatedByQuestionId = new HashMap<>();
        Set<UUID> seenQuestionIds = new HashSet<>();

        for (InternshipApplicationAnswerRequest submitted : safeSubmitted) {
            UUID questionId = submitted.questionId();
            InternshipApplicationQuestion question = questionsById.get(questionId);

            if (question == null) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Unknown question id: " + questionId);
            }

            if (!seenQuestionIds.add(questionId)) {
                throw new ResponseStatusException(
                        HttpStatus.BAD_REQUEST, "Duplicate answer submitted for the same question");
            }

            if (question.getQuestionType() == ApplicationQuestionType.MULTIPLE_CHOICE) {
                if (submitted.optionId() == null) {
                    // No option selected — treated exactly like an omitted/blank text answer
                    // below (required-question check still applies).
                    continue;
                }

                InternshipApplicationQuestionOption selected = optionsByQuestionId
                        .getOrDefault(questionId, List.of()).stream()
                        .filter(option -> option.getId().equals(submitted.optionId()))
                        .findFirst()
                        .orElseThrow(() -> new ResponseStatusException(
                                HttpStatus.BAD_REQUEST,
                                "Selected option does not belong to question: " + question.getQuestionText()));

                validatedByQuestionId.put(questionId, new ValidatedAnswer(
                        question.getId(),
                        question.getQuestionText(),
                        question.getQuestionType(),
                        question.isRequired(),
                        question.getDisplayOrder(),
                        selected.getOptionText(),
                        selected.getId()
                ));
                continue;
            }

            String trimmed = submitted.answer() != null ? submitted.answer().trim() : "";
            int maxLength = question.getQuestionType() == ApplicationQuestionType.SHORT_TEXT
                    ? MAX_SHORT_TEXT_ANSWER_LENGTH
                    : MAX_LONG_TEXT_ANSWER_LENGTH;

            if (trimmed.length() > maxLength) {
                throw new ResponseStatusException(
                        HttpStatus.BAD_REQUEST,
                        "Answer to \"" + question.getQuestionText() + "\" must be at most " + maxLength + " characters"
                );
            }

            if (!trimmed.isEmpty()) {
                validatedByQuestionId.put(questionId, new ValidatedAnswer(
                        question.getId(),
                        question.getQuestionText(),
                        question.getQuestionType(),
                        question.isRequired(),
                        question.getDisplayOrder(),
                        trimmed,
                        null
                ));
            }
        }

        for (InternshipApplicationQuestion question : questions) {
            if (question.isRequired() && !validatedByQuestionId.containsKey(question.getId())) {
                throw new ResponseStatusException(
                        HttpStatus.BAD_REQUEST,
                        "Please answer the required question: " + question.getQuestionText()
                );
            }
        }

        return questions.stream()
                .map(question -> validatedByQuestionId.get(question.getId()))
                .filter(Objects::nonNull)
                .toList();
    }

    private InternshipApplicationAnswer toAnswerEntity(UUID applicationId, ValidatedAnswer answer) {
        InternshipApplicationAnswer entity = new InternshipApplicationAnswer(applicationId, answer.questionId());
        entity.setQuestionTextSnapshot(answer.questionText());
        entity.setQuestionTypeSnapshot(answer.questionType());
        entity.setRequiredSnapshot(answer.required());
        entity.setDisplayOrderSnapshot(answer.displayOrder());
        entity.setAnswerText(answer.answerText());
        entity.setSelectedOptionId(answer.selectedOptionId());
        return entity;
    }

    private ResponseStatusException duplicateApplication() {
        return new ResponseStatusException(HttpStatus.CONFLICT, "You have already applied to this internship");
    }

    private InternProfile requireCompletedInternProfile(UUID userId) {
        InternProfile profile = internProfileRepository.findByUserId(userId).orElse(null);

        if (profile == null || profile.getOnboardingCompletedAt() == null) {
            throw new ResponseStatusException(
                    HttpStatus.FORBIDDEN,
                    "Intern profile must be completed before applying to internships"
            );
        }

        return profile;
    }

    /**
     * Exists + OPEN + not expired + academic-year eligible, collapsed into one 404 — exactly
     * the same rule and the same collapsing behavior InternInternshipFeedService uses for
     * GET /intern/internships/{id}, via the shared AcademicYearEligibility helper, so the feed
     * and submission can never disagree about what an intern is allowed to see/apply to.
     */
    private Internship requireEligibleInternship(UUID internshipId, InternProfile profile) {
        Internship internship = internshipRepository
                .findByIdAndStatusAndApplicationDeadlineGreaterThanEqual(
                        internshipId, InternshipStatus.OPEN, LocalDate.now(ZoneOffset.UTC))
                .filter(found -> AcademicYearEligibility.satisfies(found, profile))
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Internship not found"));
        moderation.requireVisible(profile.getId(), internship.getCompanyProfileId(), internship.getId());
        return internship;
    }

    private String companyNameFor(Internship internship) {
        return companyProfileRepository.findById(internship.getCompanyProfileId())
                .map(CompanyProfile::getCompanyName)
                .orElse(null);
    }

    private InternshipApplicationResponse toCompactResponse(InternshipApplication application) {
        Internship internship = internshipRepository.findById(application.getInternshipId()).orElse(null);
        String internshipTitle = internship != null ? internship.getTitle() : null;
        String companyName = internship != null ? companyNameFor(internship) : null;

        return toResponse(application, internshipTitle, companyName, List.of());
    }

    private InternshipApplicationResponse toResponseWithAnswers(InternshipApplication application) {
        Internship internship = internshipRepository.findById(application.getInternshipId()).orElse(null);
        String internshipTitle = internship != null ? internship.getTitle() : null;
        String companyName = internship != null ? companyNameFor(internship) : null;

        List<InternshipApplicationAnswerResponse> answers = toAnswerResponses(
                answerRepository.findAllByApplicationIdOrderByDisplayOrderSnapshotAsc(application.getId()));

        return toResponse(application, internshipTitle, companyName, answers);
    }

    private List<InternshipApplicationAnswerResponse> toAnswerResponses(List<InternshipApplicationAnswer> answers) {
        return answers.stream()
                .map(answer -> new InternshipApplicationAnswerResponse(
                        answer.getQuestionId(),
                        answer.getQuestionTextSnapshot(),
                        answer.getQuestionTypeSnapshot(),
                        answer.isRequiredSnapshot(),
                        answer.getDisplayOrderSnapshot(),
                        answer.getAnswerText(),
                        answer.getSelectedOptionId()
                ))
                .toList();
    }

    private InternshipApplicationQuestionResponse toQuestionResponse(
            InternshipApplicationQuestion question, List<InternshipApplicationQuestionOption> options
    ) {
        List<InternshipApplicationQuestionOptionResponse> optionResponses = options.stream()
                .sorted(Comparator.comparingInt(InternshipApplicationQuestionOption::getDisplayOrder))
                .map(option -> new InternshipApplicationQuestionOptionResponse(
                        option.getId(), option.getOptionText(), option.getDisplayOrder()))
                .toList();

        return new InternshipApplicationQuestionResponse(
                question.getId(),
                question.getInternshipId(),
                question.getQuestionText(),
                question.getQuestionType(),
                question.isRequired(),
                question.getDisplayOrder(),
                optionResponses,
                question.getCreatedAt(),
                question.getUpdatedAt()
        );
    }

    private InternshipApplicationResponse toResponse(
            InternshipApplication application,
            String internshipTitle,
            String companyName,
            List<InternshipApplicationAnswerResponse> answers
    ) {
        return new InternshipApplicationResponse(
                application.getId(),
                application.getInternshipId(),
                internshipTitle,
                companyName,
                internshipRepository.findById(application.getInternshipId())
                        .flatMap(internship -> companyProfileRepository.findById(internship.getCompanyProfileId()))
                        .map(ProfilePhotoUrls::company).orElse(null),
                application.getStatus(),
                application.getCoverLetter(),
                application.getLinkedinUrl(),
                application.getPortfolioUrl(),
                application.getCvFileName(),
                application.getAppliedAt(),
                application.getUpdatedAt(),
                answers,
                application.isAiAnalysisConsent()
        );
    }

    private record ValidatedAnswer(
            UUID questionId,
            String questionText,
            ApplicationQuestionType questionType,
            boolean required,
            int displayOrder,
            String answerText,
            UUID selectedOptionId
    ) {
    }
}
