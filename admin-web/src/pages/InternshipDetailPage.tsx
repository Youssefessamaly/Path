import { useCallback, useEffect, useState } from 'react'
import { Link, useParams } from 'react-router-dom'
import { ErrorView, LoadingView } from '../components/StateViews'
import { ApiError, closeInternship, getInternship, type AdminInternshipDetail } from '../lib/api'
import { formatDisplayDate } from '../lib/date'

function Field({ label, value }: { label: string; value: string | number | null | undefined }) {
  return (
    <div className="detail-field">
      <label>{label}</label>
      {value !== null && value !== undefined && value !== '' ? (
        <p>{value}</p>
      ) : (
        <p className="empty">Not provided</p>
      )}
    </div>
  )
}

/** One internship's full detail. Closing it here is a distinct, admin-initiated moderation
 *  action (see AdminInternshipService.closeInternship) — never presented as something the
 *  owning company did. There is no re-open action: nothing in the platform supports that. */
export function InternshipDetailPage() {
  const { internshipId } = useParams<{ internshipId: string }>()

  const [internship, setInternship] = useState<AdminInternshipDetail | null>(null)
  const [loadError, setLoadError] = useState<string | null>(null)
  const [actionError, setActionError] = useState<string | null>(null)
  const [actionMessage, setActionMessage] = useState<string | null>(null)
  const [isClosing, setIsClosing] = useState(false)

  const load = useCallback(() => {
    if (!internshipId) {
      return
    }
    setInternship(null)
    setLoadError(null)
    getInternship(internshipId)
      .then(setInternship)
      .catch((error: unknown) => {
        setLoadError(error instanceof ApiError ? error.message : 'Unable to load this internship.')
      })
  }, [internshipId])

  useEffect(() => {
    load()
  }, [load])

  async function handleClose() {
    if (!internshipId || !internship || isClosing || internship.status === 'CLOSED') {
      return
    }
    const confirmed = window.confirm(
      `Are you sure you want to close "${internship.title}"? Interns will no longer be able to apply.`,
    )
    if (!confirmed) {
      return
    }

    setIsClosing(true)
    setActionError(null)
    setActionMessage(null)
    try {
      const updated = await closeInternship(internshipId)
      setInternship(updated)
      setActionMessage('Internship closed.')
    } catch (error) {
      setActionError(error instanceof ApiError ? error.message : 'Something went wrong. Please try again.')
    } finally {
      setIsClosing(false)
    }
  }

  return (
    <div>
      <Link to="/internships" className="back-link">
        ← Back to internships
      </Link>

      {internship === null && !loadError && <LoadingView />}
      {loadError && <ErrorView message={loadError} onRetry={load} />}

      {internship && (
        <div className="card">
          <div className="detail-header">
            <h1>{internship.title}</h1>
            <span className={`badge ${internship.status === 'OPEN' ? 'badge-approved' : 'badge-suspended'}`}>
              {internship.status}
            </span>
          </div>
          <p className="text-secondary">
            <Link to={`/companies/${internship.companyProfileId}`}>
              {internship.companyName ?? 'Unknown company'}
            </Link>
          </p>

          {internship.pastDeadlineStillOpen && (
            <div className="banner banner-warning mt-4">
              This internship is still OPEN even though its application deadline has passed.
            </div>
          )}

          <div className="detail-sections">
            <div className="detail-section">
              <h2>Listing</h2>
              <div className="detail-grid">
                <Field label="Location" value={internship.location} />
                <Field label="Work mode" value={internship.workMode} />
                <Field label="Application deadline" value={formatDisplayDate(internship.applicationDeadline)} />
                <Field label="Start date" value={internship.startDate ? formatDisplayDate(internship.startDate) : null} />
                <Field label="Duration (months)" value={internship.durationMonths} />
                <Field label="Minimum academic year" value={internship.minimumAcademicYear} />
              </div>
              <div className="detail-field mt-4">
                <label>Description</label>
                <p>{internship.description}</p>
              </div>
            </div>

            <div className="detail-section">
              <h2>Application method</h2>
              <div className="detail-grid">
                <Field label="Method" value={internship.applicationMethod} />
                <Field label="External URL" value={internship.externalApplicationUrl} />
                <Field label="Total applications" value={internship.applicationCount} />
              </div>
            </div>

            {internship.skills.length > 0 && (
              <div className="detail-section">
                <h2>Required skills</h2>
                <p>{internship.skills.map((skill) => skill.name).join(', ')}</p>
              </div>
            )}

            {internship.targetMajors.length > 0 && (
              <div className="detail-section">
                <h2>Target majors</h2>
                <p>{internship.targetMajors.join(', ')}</p>
              </div>
            )}

            <div className="detail-section">
              <h2>Status</h2>
              <div className="detail-grid">
                <Field label="Posted" value={formatDisplayDate(internship.createdAt)} />
                <Field label="Last updated" value={formatDisplayDate(internship.updatedAt)} />
              </div>
            </div>
          </div>

          {actionMessage && <div className="banner banner-success mt-6">{actionMessage}</div>}
          {actionError && <div className="banner banner-warning mt-6">{actionError}</div>}

          {internship.status === 'OPEN' && (
            <div className="detail-actions">
              <button type="button" className="btn btn-danger" disabled={isClosing} onClick={handleClose}>
                {isClosing ? 'Please wait…' : 'Close internship'}
              </button>
            </div>
          )}

          <p className="mt-6">
            <Link to={`/applications?internshipId=${internship.id}`} className="back-link" style={{ marginBottom: 0 }}>
              View all applications for this internship →
            </Link>
          </p>
        </div>
      )}
    </div>
  )
}
