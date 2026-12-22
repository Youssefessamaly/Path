package com.internplatform.internshipapplication;

import com.internplatform.ats.access.CompanyAccessResolver;
import com.internplatform.ats.access.CompanyContext;
import com.internplatform.companyprofile.CompanyProfile;
import com.internplatform.internship.ApplicationMethod;
import com.internplatform.internship.Internship;
import com.internplatform.internship.InternshipRepository;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * Company-owned CRUD for an INTERNAL internship's custom application questions. Questions are
 * freely editable until the internship receives its first application — after that, every
 * mutation is rejected with 409 so every applicant for one internship answers the same
 * question set (see requireNotFrozen).
 */
@Service
public class InternshipApplicationQuestionService {

    private static final int MIN_MULTIPLE_CHOICE_OPTIONS = 2;
    private static final int MAX_MULTIPLE_CHOICE_OPTIONS = 10;

    private final InternshipApplicationQuestionRepository questionRepository;
    private final InternshipApplicationQuestionOptionRepository optionRepository;
    private final InternshipRepository internshipRepository;
    private final CompanyAccessResolver companyAccessResolver;
    private final InternshipApplicationRepository applicationRepository;
    private final boolean multipleChoiceQuestionsEnabled;

    public InternshipApplicationQuestionService(
            InternshipApplicationQuestionRepository questionRepository,
            InternshipApplicationQuestionOptionRepository optionRepository,
            InternshipRepository internshipRepository,
            CompanyAccessResolver companyAccessResolver,
            InternshipApplicationRepository applicationRepository,
            // Defaults OFF: the published iOS app (pre-V49) cannot render a MULTIPLE_CHOICE
            // question at all, so a company creating one via company-web would silently break
            // the application flow for every applicant still on that build. Flip this on only
            // once a mobile build that understands MULTIPLE_CHOICE has shipped and is the
            // universally-installed version.
            @Value("${MULTIPLE_CHOICE_QUESTIONS_ENABLED:false}") boolean multipleChoiceQuestionsEnabled
    ) {
        this.questionRepository = questionRepository;
        this.optionRepository = optionRepository;
        this.internshipRepository = internshipRepository;
        this.companyAccessResolver = companyAccessResolver;
        this.applicationRepository = applicationRepository;
        this.multipleChoiceQuestionsEnabled = multipleChoiceQuestionsEnabled;
    }

    @Transactional
    public InternshipApplicationQuestionResponse createQuestion(
            UUID userId, UUID internshipId, InternshipApplicationQuestionCreateRequest request
    ) {
        CompanyProfile profile = findCompanyProfileOrInternshipNotFound(userId);
        Internship internship = findOwnedInternshipOrThrow(internshipId, profile);

        requireInternalApplicationMethod(internship);
        requireNotFrozen(internship.getId());

        List<String> normalizedOptions = normalizeOptionsForType(request.questionType(), request.options());

        InternshipApplicationQuestion question = new InternshipApplicationQuestion(internship.getId());
        question.setQuestionText(request.questionText().trim());
        question.setQuestionType(request.questionType());
        question.setRequired(request.required());
        question.setDisplayOrder(request.displayOrder());

        InternshipApplicationQuestion saved = questionRepository.saveAndFlush(question);
        List<InternshipApplicationQuestionOption> savedOptions = saveOptions(saved.getId(), normalizedOptions);
        return toResponse(saved, savedOptions);
    }

    @Transactional(readOnly = true)
    public List<InternshipApplicationQuestionResponse> listQuestionsForCompany(UUID userId, UUID internshipId) {
        CompanyProfile profile = findCompanyProfileOrInternshipNotFound(userId);
        Internship internship = findOwnedInternshipOrThrow(internshipId, profile);

        return toResponsesWithOptions(
                questionRepository.findAllByInternshipIdOrderByDisplayOrderAscCreatedAtAsc(internship.getId()));
    }

    @Transactional
    public InternshipApplicationQuestionResponse updateQuestion(
            UUID userId, UUID internshipId, UUID questionId, InternshipApplicationQuestionUpdateRequest request
    ) {
        CompanyProfile profile = findCompanyProfileOrInternshipNotFound(userId);
        Internship internship = findOwnedInternshipOrThrow(internshipId, profile);
        InternshipApplicationQuestion question = findOwnedQuestionOrThrow(questionId, internship.getId());

        requireNotFrozen(internship.getId());

        if (request.questionText() != null) {
            String trimmed = request.questionText().trim();
            if (trimmed.isEmpty()) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Question text cannot be blank");
            }
            question.setQuestionText(trimmed);
        }

        // The FINAL type (possibly unchanged) governs how `options` below is interpreted —
        // computed before either is applied, same pattern InternshipService uses for
        // applicationMethod + externalApplicationUrl.
        ApplicationQuestionType finalType =
                request.questionType() != null ? request.questionType() : question.getQuestionType();
        boolean typeChanging = request.questionType() != null && request.questionType() != question.getQuestionType();

        if (request.questionType() != null) {
            question.setQuestionType(request.questionType());
        }

        if (request.required() != null) {
            question.setRequired(request.required());
        }

        if (request.displayOrder() != null) {
            question.setDisplayOrder(request.displayOrder());
        }

        InternshipApplicationQuestion saved = questionRepository.saveAndFlush(question);

        List<InternshipApplicationQuestionOption> savedOptions;
        if (finalType != ApplicationQuestionType.MULTIPLE_CHOICE) {
            // A question that isn't (or no longer is) MULTIPLE_CHOICE never has options —
            // clear any left over from before a type change, regardless of whether `options`
            // was also sent in this same request.
            optionRepository.deleteAllByQuestionId(saved.getId());
            savedOptions = List.of();
        } else if (request.options() != null) {
            savedOptions = replaceOptions(saved.getId(), normalizeOptionsForType(finalType, request.options()));
        } else if (typeChanging) {
            // Changing a SHORT_TEXT/LONG_TEXT question into MULTIPLE_CHOICE with no options
            // supplied has nothing to fall back to — unlike an in-place MULTIPLE_CHOICE edit,
            // there is no existing option set to keep unchanged.
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST, "Options are required when changing a question to multiple choice");
        } else {
            savedOptions = optionRepository.findAllByQuestionIdOrderByDisplayOrderAscCreatedAtAsc(saved.getId());
        }

        return toResponse(saved, savedOptions);
    }

    @Transactional
    public void deleteQuestion(UUID userId, UUID internshipId, UUID questionId) {
        CompanyProfile profile = findCompanyProfileOrInternshipNotFound(userId);
        Internship internship = findOwnedInternshipOrThrow(internshipId, profile);
        InternshipApplicationQuestion question = findOwnedQuestionOrThrow(questionId, internship.getId());

        requireNotFrozen(internship.getId());

        questionRepository.delete(question);
    }

    /** Only INTERNAL internships use Pathora's own application flow, so only they may have
     *  Pathora-hosted application questions. Applies to create/update only — delete remains
     *  allowed regardless, as cleanup for a question left over from before an internship was
     *  switched to EXTERNAL. */
    private void requireInternalApplicationMethod(Internship internship) {
        if (internship.getApplicationMethod() != ApplicationMethod.INTERNAL) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Application questions are only available for internships using Pathora's internal application process"
            );
        }
    }

    private void requireNotFrozen(UUID internshipId) {
        if (applicationRepository.existsByInternshipId(internshipId)) {
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "Application questions can no longer be changed once this internship has received applications"
            );
        }
    }

    private CompanyProfile findCompanyProfileOrInternshipNotFound(UUID userId) {
        CompanyContext context = companyAccessResolver.requireActiveMember(userId);
        return companyAccessResolver.findCompanyProfile(context).orElseThrow(this::internshipNotFound);
    }

    private Internship findOwnedInternshipOrThrow(UUID internshipId, CompanyProfile profile) {
        return internshipRepository.findByIdAndCompanyProfileId(internshipId, profile.getId())
                .orElseThrow(this::internshipNotFound);
    }

    private InternshipApplicationQuestion findOwnedQuestionOrThrow(UUID questionId, UUID internshipId) {
        return questionRepository.findByIdAndInternshipId(questionId, internshipId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Question not found"));
    }

    private ResponseStatusException internshipNotFound() {
        return new ResponseStatusException(HttpStatus.NOT_FOUND, "Internship not found");
    }

    /**
     * Validates and trims a candidate option list against the question's (possibly
     * newly-requested) type. MULTIPLE_CHOICE requires 2-10 non-blank options; every other type
     * must have none at all — a caller sending options for a text question is almost certainly
     * a client bug, so this is rejected clearly rather than silently ignored.
     */
    private List<String> normalizeOptionsForType(ApplicationQuestionType type, List<String> rawOptions) {
        if (type != ApplicationQuestionType.MULTIPLE_CHOICE) {
            if (rawOptions != null && !rawOptions.isEmpty()) {
                throw new ResponseStatusException(
                        HttpStatus.BAD_REQUEST, "Only a multiple-choice question may have answer options");
            }
            return List.of();
        }

        if (!multipleChoiceQuestionsEnabled) {
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "Multiple-choice questions aren't available yet — the published PATH app can't "
                            + "display them. Use short or long text for now."
            );
        }

        if (rawOptions == null) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST, "A multiple-choice question requires between 2 and 10 options");
        }

        List<String> trimmed = new ArrayList<>();
        for (String rawOption : rawOptions) {
            String option = rawOption == null ? "" : rawOption.trim();
            if (option.isEmpty()) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Answer options cannot be blank");
            }
            trimmed.add(option);
        }

        if (trimmed.size() < MIN_MULTIPLE_CHOICE_OPTIONS || trimmed.size() > MAX_MULTIPLE_CHOICE_OPTIONS) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "A multiple-choice question requires between "
                            + MIN_MULTIPLE_CHOICE_OPTIONS + " and " + MAX_MULTIPLE_CHOICE_OPTIONS + " options");
        }

        return trimmed;
    }

    private List<InternshipApplicationQuestionOption> saveOptions(UUID questionId, List<String> optionTexts) {
        List<InternshipApplicationQuestionOption> options = new ArrayList<>();
        for (int index = 0; index < optionTexts.size(); index++) {
            InternshipApplicationQuestionOption option = new InternshipApplicationQuestionOption(questionId);
            option.setOptionText(optionTexts.get(index));
            option.setDisplayOrder(index);
            options.add(option);
        }
        return optionRepository.saveAll(options);
    }

    /** Full replacement, same semantics as targetMajors/skillIds elsewhere: the old option set
     *  (and with it, each option's id) is discarded entirely in favor of the new one. Safe to
     *  do here specifically because this only ever runs before the internship's first
     *  application (see requireNotFrozen) — no answer snapshot can reference an option id that
     *  this could invalidate. */
    private List<InternshipApplicationQuestionOption> replaceOptions(UUID questionId, List<String> optionTexts) {
        optionRepository.deleteAllByQuestionId(questionId);
        return saveOptions(questionId, optionTexts);
    }

    private List<InternshipApplicationQuestionResponse> toResponsesWithOptions(
            List<InternshipApplicationQuestion> questions
    ) {
        List<UUID> questionIds = questions.stream().map(InternshipApplicationQuestion::getId).toList();
        Map<UUID, List<InternshipApplicationQuestionOption>> optionsByQuestionId =
                optionRepository.findAllByQuestionIdInOrderByDisplayOrderAscCreatedAtAsc(questionIds).stream()
                        .collect(Collectors.groupingBy(InternshipApplicationQuestionOption::getQuestionId));

        return questions.stream()
                .map(question -> toResponse(
                        question, optionsByQuestionId.getOrDefault(question.getId(), List.of())))
                .toList();
    }

    private InternshipApplicationQuestionResponse toResponse(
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
}
