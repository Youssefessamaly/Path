package com.internplatform.plus.roadmap;

import com.internplatform.internprofile.InternProfileRepository;
import com.internplatform.internshipapplication.InternshipApplication;
import com.internplatform.internshipapplication.InternshipApplicationRepository;
import com.internplatform.interviewfeedback.CandidateFeedback;
import com.internplatform.interviewfeedback.CandidateFeedbackRepository;
import com.internplatform.interviewfeedback.FeedbackStatus;
import com.internplatform.interviewfeedback.InterviewSession;
import com.internplatform.interviewfeedback.InterviewSessionRepository;
import com.internplatform.plus.cv.CvAnalysisResult;
import com.internplatform.plus.cv.CvIntelligenceService;
import com.internplatform.plus.cv.SkillInsight;
import com.internplatform.plus.fit.InternshipFitAnalysis;
import com.internplatform.plus.fit.InternshipFitRepository;
import com.internplatform.plus.fit.InternshipFitResult;
import com.internplatform.plus.fit.InternshipFitService;
import com.internplatform.plus.fit.MatchedSkill;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;
import java.util.UUID;

/**
 * Aggregates three source-backed origins into one list: CV_GAP (from CvIntelligenceService's
 * areasToStrengthen), INTERVIEW_FEEDBACK (from the intern's own PUBLISHED CandidateFeedback
 * rows' growthAreas — released, company-authored text, never invented here), and
 * INTERNSHIP_FIT (missing skills from every InternshipFitAnalysis already computed for this
 * intern). refresh() only ever ADDS newly-discovered items — see RoadmapItem's Javadoc for why
 * it never touches an existing item's status.
 */
@Service
public class RoadmapService {

    private final RoadmapItemRepository roadmapItemRepository;
    private final InternProfileRepository internProfileRepository;
    private final CvIntelligenceService cvIntelligenceService;
    private final InternshipFitRepository fitRepository;
    private final InternshipFitService fitService;
    private final InternshipApplicationRepository applicationRepository;
    private final InterviewSessionRepository sessionRepository;
    private final CandidateFeedbackRepository candidateFeedbackRepository;

    public RoadmapService(
            RoadmapItemRepository roadmapItemRepository,
            InternProfileRepository internProfileRepository,
            CvIntelligenceService cvIntelligenceService,
            InternshipFitRepository fitRepository,
            InternshipFitService fitService,
            InternshipApplicationRepository applicationRepository,
            InterviewSessionRepository sessionRepository,
            CandidateFeedbackRepository candidateFeedbackRepository
    ) {
        this.roadmapItemRepository = roadmapItemRepository;
        this.internProfileRepository = internProfileRepository;
        this.cvIntelligenceService = cvIntelligenceService;
        this.fitRepository = fitRepository;
        this.fitService = fitService;
        this.applicationRepository = applicationRepository;
        this.sessionRepository = sessionRepository;
        this.candidateFeedbackRepository = candidateFeedbackRepository;
    }

    @Transactional
    public List<RoadmapItemResponse> refreshAndList(UUID userId) {
        UUID internProfileId = internProfileRepository.findByUserId(userId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Profile not found"))
                .getId();

        addCvGapItems(internProfileId);
        addInterviewFeedbackItems(internProfileId);
        addInternshipFitItems(internProfileId);

        return roadmapItemRepository.findAllByInternProfileIdOrderByCreatedAtDesc(internProfileId).stream()
                .map(RoadmapItemResponse::from)
                .toList();
    }

    @Transactional
    public RoadmapItemResponse updateStatus(UUID userId, UUID itemId, RoadmapItemStatus status) {
        UUID internProfileId = internProfileRepository.findByUserId(userId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Profile not found"))
                .getId();
        RoadmapItem item = roadmapItemRepository.findByIdAndInternProfileId(itemId, internProfileId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Roadmap item not found"));
        item.updateStatus(status);
        return RoadmapItemResponse.from(roadmapItemRepository.save(item));
    }

    private void addCvGapItems(UUID internProfileId) {
        CvAnalysisResult analysis = cvIntelligenceService.getOrGenerate(internProfileId);
        for (SkillInsight insight : analysis.areasToStrengthen()) {
            if (!roadmapItemRepository.existsByInternProfileIdAndSourceTypeAndSkillIdAndSourceReferenceId(
                    internProfileId, RoadmapSourceType.CV_GAP, insight.skillId(), null)) {
                roadmapItemRepository.save(new RoadmapItem(
                        internProfileId, insight.skillId(),
                        "Strengthen your evidence for " + insight.skillName(),
                        "Your CV currently shows only " + insight.strength() + " evidence for this skill.",
                        RoadmapSourceType.CV_GAP, null));
            }
        }
    }

    private void addInterviewFeedbackItems(UUID internProfileId) {
        List<InternshipApplication> applications = applicationRepository.findAllByInternProfileIdOrderByAppliedAtDesc(internProfileId);
        for (InternshipApplication application : applications) {
            List<InterviewSession> sessions = sessionRepository.findAllByApplicationIdOrderByScheduledAtDesc(application.getId());
            for (InterviewSession session : sessions) {
                candidateFeedbackRepository.findBySessionId(session.getId())
                        .filter(feedback -> feedback.getStatus() == FeedbackStatus.PUBLISHED)
                        .filter(feedback -> feedback.getGrowthAreas() != null && !feedback.getGrowthAreas().isBlank())
                        .ifPresent(feedback -> addInterviewFeedbackItem(internProfileId, feedback));
            }
        }
    }

    private void addInterviewFeedbackItem(UUID internProfileId, CandidateFeedback feedback) {
        if (!roadmapItemRepository.existsByInternProfileIdAndSourceTypeAndSkillIdAndSourceReferenceId(
                internProfileId, RoadmapSourceType.INTERVIEW_FEEDBACK, null, feedback.getId())) {
            roadmapItemRepository.save(new RoadmapItem(
                    internProfileId, null, "Coaching from your interview feedback",
                    feedback.getGrowthAreas(), RoadmapSourceType.INTERVIEW_FEEDBACK, feedback.getId()));
        }
    }

    private void addInternshipFitItems(UUID internProfileId) {
        List<InternshipFitAnalysis> fitAnalyses = fitRepository.findAllByInternProfileId(internProfileId);
        for (InternshipFitAnalysis fitAnalysis : fitAnalyses) {
            InternshipFitResult result = fitService.parseStored(fitAnalysis);
            for (MatchedSkill missing : result.missingSkills()) {
                if (!roadmapItemRepository.existsByInternProfileIdAndSourceTypeAndSkillIdAndSourceReferenceId(
                        internProfileId, RoadmapSourceType.INTERNSHIP_FIT, missing.skillId(), fitAnalysis.getInternshipId())) {
                    roadmapItemRepository.save(new RoadmapItem(
                            internProfileId, missing.skillId(),
                            "Build " + missing.skillName() + " for an internship you're interested in",
                            "This skill is listed on an internship you viewed your fit for.",
                            RoadmapSourceType.INTERNSHIP_FIT, fitAnalysis.getInternshipId()));
                }
            }
        }
    }
}
