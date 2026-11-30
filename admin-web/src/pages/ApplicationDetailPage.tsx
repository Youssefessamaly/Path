import { useCallback, useEffect, useState } from 'react'
import { Link, useParams } from 'react-router-dom'
import { ErrorView, LoadingView } from '../components/StateViews'
import { ApiError, getApplication, type AdminApplicationDetail } from '../lib/api'
import { formatDisplayDate } from '../lib/date'

function Field({ label, value }: { label: string; value: string | null | undefined }) {
  return (
    <div className="detail-field">
      <label>{label}</label>
      {value ? <p>{value}</p> : <p className="empty">Not provided</p>}
    </div>
  )
}

/** Read-only application detail. There is deliberately no status-change control anywhere on
 *  this page — the platform's existing company-driven workflow is the only place a status ever
 *  changes (see AdminApplicationService). CV content is never shown here, only its file name. */
export function ApplicationDetailPage() {
  const { applicationId } = useParams<{ applicationId: string }>()

  const [application, setApplication] = useState<AdminApplicationDetail | null>(null)
  const [loadError, setLoadError] = useState<string | null>(null)

  const load = useCallback(() => {
    if (!applicationId) {
      return
    }
    setApplication(null)
    setLoadError(null)
    getApplication(applicationId)
      .then(setApplication)
      .catch((error: unknown) => {
        setLoadError(error instanceof ApiError ? error.message : 'Unable to load this application.')
      })
  }, [applicationId])

  useEffect(() => {
    load()
  }, [load])

  const statusBadgeClass = (s: string) =>
    s === 'ACCEPTED' ? 'badge-approved' : s === 'REJECTED' ? 'badge-rejected' : 'badge-pending'

  return (
    <div>
      <Link to="/applications" className="back-link">
        ← Back to applications
      </Link>

      {application === null && !loadError && <LoadingView />}
      {loadError && <ErrorView message={loadError} onRetry={load} />}

      {application && (
        <div className="card">
          <div className="detail-header">
            <h1>{application.applicantName ?? 'Unknown applicant'}</h1>
            <span className={`badge ${statusBadgeClass(application.status)}`}>{application.status}</span>
          </div>
          <p className="text-secondary">{application.applicantEmail}</p>

          <div className="detail-sections">
            <div className="detail-section">
              <h2>Internship</h2>
              <div className="detail-grid">
                <Field label="Title" value={application.internshipTitle} />
                <Field label="Company" value={application.companyName} />
              </div>
              {application.internshipId && (
                <p className="mt-4">
                  <Link to={`/internships/${application.internshipId}`} className="back-link" style={{ marginBottom: 0 }}>
                    View internship →
                  </Link>
                </p>
              )}
            </div>

            <div className="detail-section">
              <h2>Application</h2>
              <div className="detail-field">
                <label>Cover letter</label>
                {application.coverLetter ? <p>{application.coverLetter}</p> : <p className="empty">Not provided</p>}
              </div>
              <div className="detail-field mt-4">
                <label>Interest reason</label>
                {application.interestReason ? <p>{application.interestReason}</p> : <p className="empty">Not provided</p>}
              </div>
              <div className="detail-grid mt-4">
                <Field label="LinkedIn" value={application.linkedinUrl} />
                <Field label="Portfolio" value={application.portfolioUrl} />
              </div>
            </div>

            <div className="detail-section">
              <h2>CV</h2>
              <div className="detail-grid">
                <Field label="File name" value={application.cvFileName} />
                <Field
                  label="Uploaded"
                  value={application.cvUploadedAt ? formatDisplayDate(application.cvUploadedAt) : null}
                />
                <Field label="AI analysis consent" value={application.aiAnalysisConsent ? 'Given' : 'Not given'} />
              </div>
              <p className="text-tertiary mt-4">
                CV content is not shown here — only its file name and upload date.
              </p>
            </div>

            <div className="detail-section">
              <h2>Timeline</h2>
              <div className="detail-grid">
                <Field label="Applied" value={formatDisplayDate(application.appliedAt)} />
                <Field label="Last updated" value={formatDisplayDate(application.updatedAt)} />
              </div>
            </div>
          </div>
        </div>
      )}
    </div>
  )
}
