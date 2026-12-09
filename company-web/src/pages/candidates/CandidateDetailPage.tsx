import { useCallback, useEffect, useState, type FormEvent } from 'react'
import { useNavigate, useParams } from 'react-router-dom'
import { useAuth } from '../../auth/useAuth'
import { ErrorView, LoadingView } from '../../components/StateViews'
import {
  approveCandidateFeedback,
  ApiError,
  type CandidateDetail,
  type CandidateFeedback,
  type CandidateFeedbackRevision,
  createInterviewSession,
  editPublishedCandidateFeedback,
  getCandidateDetail,
  getCandidateFeedback,
  getInterviewAssessment,
  type InterviewAssessment,
  type InterviewSession,
  listCandidateFeedbackRevisions,
  listInterviewSessions,
  markInterviewSessionConducted,
  type OverallRating,
  publishCandidateFeedback,
  saveCandidateFeedbackDraft,
  saveInterviewAssessment,
  submitCandidateFeedback,
} from '../../lib/api'
import { formatDisplayDate } from '../../lib/date'

function describeError(err: unknown, fallback: string): string {
  return err instanceof ApiError ? err.message : fallback
}

const RATING_OPTIONS: { value: OverallRating; label: string }[] = [
  { value: 'STRONG_YES', label: 'Strong yes' },
  { value: 'YES', label: 'Yes' },
  { value: 'NEUTRAL', label: 'Neutral' },
  { value: 'NO', label: 'No' },
  { value: 'STRONG_NO', label: 'Strong no' },
]

function SessionWorkspace({ session, isOwner }: { session: InterviewSession; isOwner: boolean }) {
  const [assessment, setAssessment] = useState<InterviewAssessment | null>(null)
  const [feedback, setFeedback] = useState<CandidateFeedback | null>(null)
  const [revisions, setRevisions] = useState<CandidateFeedbackRevision[] | null>(null)
  const [error, setError] = useState<string | null>(null)

  const [rating, setRating] = useState<OverallRating | ''>('')
  const [internalNotes, setInternalNotes] = useState('')
  const [assessmentSaving, setAssessmentSaving] = useState(false)
  const [assessmentSavedAt, setAssessmentSavedAt] = useState<number | null>(null)

  const [strengths, setStrengths] = useState('')
  const [growthAreas, setGrowthAreas] = useState('')
  const [summary, setSummary] = useState('')
  const [feedbackError, setFeedbackError] = useState<string | null>(null)
  const [feedbackActing, setFeedbackActing] = useState(false)

  const load = useCallback(() => {
    setError(null)
    Promise.all([getInterviewAssessment(session.id), getCandidateFeedback(session.id)])
      .then(([assessmentResult, feedbackResult]) => {
        setAssessment(assessmentResult)
        setRating(assessmentResult.overallRating ?? '')
        setInternalNotes(assessmentResult.internalNotes ?? '')
        setFeedback(feedbackResult)
        setStrengths(feedbackResult.strengths ?? '')
        setGrowthAreas(feedbackResult.growthAreas ?? '')
        setSummary(feedbackResult.summary ?? '')
        if (feedbackResult.status === 'PUBLISHED') {
          listCandidateFeedbackRevisions(session.id).then(setRevisions).catch(() => undefined)
        }
      })
      .catch((err: unknown) => setError(describeError(err, 'Unable to load this session.')))
  }, [session.id])

  useEffect(() => {
    load()
  }, [load])

  async function handleSaveAssessment() {
    setAssessmentSaving(true)
    try {
      const updated = await saveInterviewAssessment(session.id, {
        overallRating: rating === '' ? null : rating,
        internalNotes,
      })
      setAssessment(updated)
      setAssessmentSavedAt(Date.now())
    } catch (err) {
      setError(describeError(err, 'Unable to save the assessment.'))
    } finally {
      setAssessmentSaving(false)
    }
  }

  async function handleSaveDraft() {
    setFeedbackActing(true)
    setFeedbackError(null)
    try {
      const updated =
        feedback?.status === 'PUBLISHED'
          ? await editPublishedCandidateFeedback(session.id, { strengths, growthAreas, summary })
          : await saveCandidateFeedbackDraft(session.id, { strengths, growthAreas, summary })
      setFeedback(updated)
      if (updated.status === 'PUBLISHED') {
        listCandidateFeedbackRevisions(session.id).then(setRevisions).catch(() => undefined)
      }
    } catch (err) {
      setFeedbackError(describeError(err, 'Unable to save this feedback.'))
    } finally {
      setFeedbackActing(false)
    }
  }

  async function handleSubmit() {
    setFeedbackActing(true)
    setFeedbackError(null)
    try {
      // The backend only transitions an already-persisted draft row — it has no row to submit
      // if the recruiter never clicked "Save draft" first. Save the current form content before
      // submitting so "Submit for approval" always reflects what's on screen.
      await saveCandidateFeedbackDraft(session.id, { strengths, growthAreas, summary })
      setFeedback(await submitCandidateFeedback(session.id))
    } catch (err) {
      setFeedbackError(describeError(err, 'Unable to submit this feedback for approval.'))
    } finally {
      setFeedbackActing(false)
    }
  }

  async function handleApprove() {
    setFeedbackActing(true)
    setFeedbackError(null)
    try {
      setFeedback(await approveCandidateFeedback(session.id))
    } catch (err) {
      setFeedbackError(describeError(err, 'Unable to approve this feedback.'))
    } finally {
      setFeedbackActing(false)
    }
  }

  async function handlePublish() {
    if (!window.confirm('Publish this feedback? The candidate will be able to see it immediately.')) return
    setFeedbackActing(true)
    setFeedbackError(null)
    try {
      setFeedback(await publishCandidateFeedback(session.id))
    } catch (err) {
      setFeedbackError(describeError(err, 'Unable to publish this feedback.'))
    } finally {
      setFeedbackActing(false)
    }
  }

  if (error) {
    return <ErrorView message={error} onRetry={load} />
  }
  if (!assessment || !feedback) {
    return <LoadingView />
  }

  const canEditDraft = feedback.status !== 'PUBLISHED' || isOwner

  return (
    <div style={{ display: 'flex', flexDirection: 'column', gap: 20 }}>
      <div className="card">
        <h2 className="section-title">Internal assessment (never shown to the candidate)</h2>
        <div className="field mt-4">
          <label htmlFor="rating">Overall rating</label>
          <select id="rating" value={rating} onChange={(event) => setRating(event.target.value as OverallRating | '')}>
            <option value="">— Not rated —</option>
            {RATING_OPTIONS.map((option) => (
              <option key={option.value} value={option.value}>
                {option.label}
              </option>
            ))}
          </select>
        </div>
        <div className="field mt-4">
          <label htmlFor="internal-notes">Internal notes</label>
          <textarea
            id="internal-notes"
            rows={4}
            value={internalNotes}
            onChange={(event) => setInternalNotes(event.target.value)}
            placeholder="Private notes for your hiring team only"
          />
        </div>
        {assessmentSavedAt && <div className="banner banner-success mt-4">Assessment saved.</div>}
        <button type="button" className="btn btn-primary mt-4" disabled={assessmentSaving} onClick={handleSaveAssessment}>
          {assessmentSaving ? 'Saving…' : 'Save assessment'}
        </button>
      </div>

      <div className="card">
        <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center' }}>
          <h2 className="section-title">Candidate-facing feedback</h2>
          <span className={`badge ${feedback.status === 'PUBLISHED' ? 'badge-approved' : 'badge-pending'}`}>
            {feedback.status.replace('_', ' ')}
          </span>
        </div>
        <p className="text-secondary mt-2">
          This is what the candidate will see once published — visible only to PATH Plus subscribers.
          Never includes the internal notes above.
        </p>

        <div className="field mt-4">
          <label htmlFor="strengths">Strengths</label>
          <textarea id="strengths" rows={2} value={strengths} disabled={!canEditDraft} onChange={(event) => setStrengths(event.target.value)} />
        </div>
        <div className="field mt-4">
          <label htmlFor="growth-areas">Growth areas</label>
          <textarea
            id="growth-areas"
            rows={2}
            value={growthAreas}
            disabled={!canEditDraft}
            onChange={(event) => setGrowthAreas(event.target.value)}
          />
        </div>
        <div className="field mt-4">
          <label htmlFor="summary">Summary</label>
          <textarea id="summary" rows={2} value={summary} disabled={!canEditDraft} onChange={(event) => setSummary(event.target.value)} />
        </div>

        {feedbackError && <div className="banner banner-warning mt-4">{feedbackError}</div>}

        <div style={{ display: 'flex', gap: 8, marginTop: 12, flexWrap: 'wrap' }}>
          {canEditDraft && (
            <button type="button" className="btn btn-secondary" disabled={feedbackActing} onClick={handleSaveDraft}>
              {feedback.status === 'PUBLISHED' ? 'Save edit (recorded as a revision)' : 'Save draft'}
            </button>
          )}
          {feedback.status === 'DRAFT' && (
            <button type="button" className="btn btn-primary" disabled={feedbackActing} onClick={handleSubmit}>
              Submit for approval
            </button>
          )}
          {feedback.status === 'PENDING_APPROVAL' && isOwner && (
            <button type="button" className="btn btn-primary" disabled={feedbackActing} onClick={handleApprove}>
              Approve
            </button>
          )}
          {feedback.status === 'APPROVED' && isOwner && (
            <button type="button" className="btn btn-primary" disabled={feedbackActing} onClick={handlePublish}>
              Publish
            </button>
          )}
          {feedback.status === 'PENDING_APPROVAL' && !isOwner && (
            <span className="text-secondary">Waiting on the company owner to approve.</span>
          )}
        </div>

        {feedback.status === 'PUBLISHED' && revisions && revisions.length > 0 && (
          <div className="mt-4">
            <h3 style={{ fontSize: 14, marginBottom: 8 }}>Edit history</h3>
            {revisions.map((revision) => (
              <div key={revision.id} className="cell-secondary" style={{ marginBottom: 6 }}>
                {formatDisplayDate(revision.editedAt)} — previous summary: {revision.previousSummary ?? '—'}
              </div>
            ))}
          </div>
        )}
      </div>
    </div>
  )
}

/** Deliberately minimal: the applicant's profile, the interview sessions for this application,
 *  and — once a session is selected — its internal assessment and candidate-feedback workflow.
 *  See CandidatesListPage's Javadoc-equivalent comment for why this is new, scoped-down ground
 *  rather than a full ATS candidate view. */
export function CandidateDetailPage() {
  const { internshipId, applicationId } = useParams<{ internshipId: string; applicationId: string }>()
  const navigate = useNavigate()
  const { membership } = useAuth()
  const isOwner = membership?.role === 'OWNER'

  const [candidate, setCandidate] = useState<CandidateDetail | null>(null)
  const [error, setError] = useState<string | null>(null)

  const [sessions, setSessions] = useState<InterviewSession[] | null>(null)
  const [selectedSessionId, setSelectedSessionId] = useState<string | null>(null)

  const [scheduledAt, setScheduledAt] = useState('')
  const [createError, setCreateError] = useState<string | null>(null)
  const [isCreating, setIsCreating] = useState(false)
  const [markingId, setMarkingId] = useState<string | null>(null)

  const loadCandidate = useCallback(() => {
    if (!internshipId || !applicationId) return
    setCandidate(null)
    setError(null)
    getCandidateDetail(internshipId, applicationId)
      .then(setCandidate)
      .catch((err: unknown) => setError(describeError(err, 'Unable to load this candidate.')))
  }, [internshipId, applicationId])

  const loadSessions = useCallback(() => {
    if (!applicationId) return
    listInterviewSessions(applicationId)
      .then((result) => {
        setSessions(result)
        if (result.length > 0 && !selectedSessionId) {
          setSelectedSessionId(result[0].id)
        }
      })
      .catch((err: unknown) => setError(describeError(err, 'Unable to load interview sessions.')))
    // selectedSessionId deliberately excluded — this only auto-selects once, on first load.
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [applicationId])

  useEffect(() => {
    loadCandidate()
    loadSessions()
  }, [loadCandidate, loadSessions])

  async function handleCreateSession(event: FormEvent) {
    event.preventDefault()
    if (!applicationId || !scheduledAt || isCreating) return
    setCreateError(null)
    setIsCreating(true)
    try {
      const created = await createInterviewSession(applicationId, { scheduledAt: new Date(scheduledAt).toISOString() })
      setScheduledAt('')
      // Update sessions state optimistically with the server's response rather than relying on
      // loadSessions() (async refetch) to land before the selectedSessionId change below renders —
      // otherwise sessions.find() wouldn't find the new session yet and SessionWorkspace would
      // receive session={undefined}.
      setSessions((prev) => (prev ? [...prev, created] : [created]))
      setSelectedSessionId(created.id)
    } catch (err) {
      setCreateError(describeError(err, 'Unable to schedule this interview session.'))
    } finally {
      setIsCreating(false)
    }
  }

  async function handleMarkConducted(session: InterviewSession) {
    if (!applicationId) return
    setMarkingId(session.id)
    try {
      await markInterviewSessionConducted(applicationId, session.id)
      loadSessions()
    } catch (err) {
      setError(describeError(err, 'Unable to update this session.'))
    } finally {
      setMarkingId(null)
    }
  }

  if (!internshipId || !applicationId) {
    return <ErrorView message="No candidate selected." onRetry={() => navigate('/internships')} />
  }
  if (error) {
    return <ErrorView message={error} onRetry={loadCandidate} />
  }
  if (!candidate) {
    return <LoadingView />
  }

  const applicant = candidate.applicant

  return (
    <div>
      <button type="button" className="back-link" onClick={() => navigate(`/internships/${internshipId}/candidates`)}>
        ← Back to candidates
      </button>

      <div className="page-header">
        <h1>
          {applicant.firstName} {applicant.lastName}
        </h1>
      </div>

      <div className="card">
        <h2 className="section-title">Applicant</h2>
        <div className="detail-grid mt-2">
          <div>
            <span className="cell-secondary">Institution</span>
            <div>{applicant.institutionName ?? '—'}</div>
          </div>
          <div>
            <span className="cell-secondary">Major</span>
            <div>{applicant.major ?? '—'}</div>
          </div>
        </div>
        {candidate.coverLetter && (
          <>
            <h3 style={{ fontSize: 14, marginTop: 16, marginBottom: 6 }}>Cover letter / interest</h3>
            <p>{candidate.coverLetter}</p>
          </>
        )}
        {candidate.answers.length > 0 && (
          <>
            <h3 style={{ fontSize: 14, marginTop: 16, marginBottom: 6 }}>Application questions</h3>
            {candidate.answers.map((answer) => (
              <div key={answer.questionId} className="field mt-2">
                <span className="cell-secondary">{answer.questionText}</span>
                <p style={{ whiteSpace: 'pre-wrap' }}>{answer.answerText}</p>
              </div>
            ))}
          </>
        )}
      </div>

      <div className="card mt-6">
        <h2 className="section-title">Interview sessions</h2>

        <form onSubmit={handleCreateSession} className="mt-4" style={{ display: 'flex', gap: 8, alignItems: 'flex-end', flexWrap: 'wrap' }}>
          <div className="field">
            <label htmlFor="scheduledAt">Schedule a new session</label>
            <input
              id="scheduledAt"
              type="datetime-local"
              value={scheduledAt}
              onChange={(event) => setScheduledAt(event.target.value)}
              required
            />
          </div>
          <button type="submit" className="btn btn-primary" disabled={isCreating}>
            {isCreating ? 'Scheduling…' : 'Schedule session'}
          </button>
        </form>
        {createError && <div className="banner banner-warning mt-4">{createError}</div>}

        {sessions === null && <LoadingView />}
        {sessions && sessions.length === 0 && (
          <p className="text-secondary mt-4">No interview sessions recorded yet.</p>
        )}

        {sessions && sessions.length > 0 && (
          <div style={{ display: 'flex', gap: 8, marginTop: 16, flexWrap: 'wrap' }}>
            {sessions.map((session) => (
              <button
                key={session.id}
                type="button"
                className={`btn ${selectedSessionId === session.id ? 'btn-primary' : 'btn-secondary'}`}
                onClick={() => setSelectedSessionId(session.id)}
              >
                {formatDisplayDate(session.scheduledAt)}
                {session.conductedAt && ' ✓'}
              </button>
            ))}
          </div>
        )}

        {sessions && selectedSessionId && (
          <div className="mt-4">
            {(() => {
              const selected = sessions.find((s) => s.id === selectedSessionId)
              if (!selected) return null
              return (
                !selected.conductedAt && (
                  <button
                    type="button"
                    className="btn btn-secondary"
                    disabled={markingId === selected.id}
                    onClick={() => handleMarkConducted(selected)}
                  >
                    Mark as conducted
                  </button>
                )
              )
            })()}
          </div>
        )}
      </div>

      {selectedSessionId && sessions?.find((s) => s.id === selectedSessionId) && (
        <div className="mt-6">
          <SessionWorkspace
            key={selectedSessionId}
            session={sessions.find((s) => s.id === selectedSessionId)!}
            isOwner={isOwner}
          />
        </div>
      )}
    </div>
  )
}
