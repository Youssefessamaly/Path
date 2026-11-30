import { useCallback, useEffect, useState } from 'react'
import { Link, useParams } from 'react-router-dom'
import { ErrorView, LoadingView } from '../components/StateViews'
import { StatusBadge } from '../components/StatusBadge'
import {
  ApiError,
  getCompany,
  getCompanyInternships,
  updateCompanyStatus,
  type AdminCompanyDetail,
  type AdminInternshipListItem,
} from '../lib/api'
import { formatDisplayDate } from '../lib/date'

function Field({ label, value }: { label: string; value: string | null | undefined }) {
  return (
    <div className="detail-field">
      <label>{label}</label>
      {value ? <p>{value}</p> : <p className="empty">Not provided</p>}
    </div>
  )
}

/**
 * The full company record — distinct from CompanyRequestDetailPage (/requests/:id), which owns
 * only the initial PENDING approve/reject decision. This page only ever moves an already-
 * APPROVED company to SUSPENDED or back (see AdminCompanyService.setApprovalStatus) — a
 * still-PENDING or REJECTED company is routed to the request-review page instead.
 */
export function CompanyDetailPage() {
  const { companyId } = useParams<{ companyId: string }>()

  const [company, setCompany] = useState<AdminCompanyDetail | null>(null)
  const [internships, setInternships] = useState<AdminInternshipListItem[] | null>(null)
  const [loadError, setLoadError] = useState<string | null>(null)
  const [actionError, setActionError] = useState<string | null>(null)
  const [actionMessage, setActionMessage] = useState<string | null>(null)
  const [isUpdating, setIsUpdating] = useState(false)

  const load = useCallback(() => {
    if (!companyId) {
      return
    }
    setCompany(null)
    setInternships(null)
    setLoadError(null)
    getCompany(companyId)
      .then(setCompany)
      .catch((error: unknown) => {
        setLoadError(error instanceof ApiError ? error.message : 'Unable to load this company.')
      })
    getCompanyInternships(companyId, { size: 10 })
      .then((page) => setInternships(page.content))
      .catch(() => setInternships([]))
  }, [companyId])

  useEffect(() => {
    load()
  }, [load])

  async function handleToggleStatus() {
    if (!companyId || !company || isUpdating) {
      return
    }
    if (company.approvalStatus !== 'APPROVED' && company.approvalStatus !== 'SUSPENDED') {
      return
    }

    const nextStatus = company.approvalStatus === 'APPROVED' ? 'SUSPENDED' : 'APPROVED'
    const verb = nextStatus === 'SUSPENDED' ? 'suspend' : 'reactivate'
    const confirmed = window.confirm(
      `Are you sure you want to ${verb} ${company.companyName ?? 'this company'}?${
        nextStatus === 'SUSPENDED' ? ' They will immediately lose access to all marketplace features.' : ''
      }`,
    )
    if (!confirmed) {
      return
    }

    setIsUpdating(true)
    setActionError(null)
    setActionMessage(null)

    try {
      const updated = await updateCompanyStatus(companyId, nextStatus)
      setCompany(updated)
      setActionMessage(nextStatus === 'SUSPENDED' ? 'Company suspended.' : 'Company reactivated.')
    } catch (error) {
      setActionError(error instanceof ApiError ? error.message : 'Something went wrong. Please try again.')
    } finally {
      setIsUpdating(false)
    }
  }

  return (
    <div>
      <Link to="/companies" className="back-link">
        ← Back to companies
      </Link>

      {company === null && !loadError && <LoadingView />}
      {loadError && <ErrorView message={loadError} onRetry={load} />}

      {company && (
        <div className="card">
          <div className="detail-header">
            <h1>{company.companyName ?? 'Unnamed company'}</h1>
            <StatusBadge status={company.approvalStatus} />
          </div>
          <p className="text-secondary">{company.email ?? 'No email on file'}</p>

          <div className="detail-sections">
            <div className="detail-section">
              <h2>Company</h2>
              <div className="detail-grid">
                <Field label="Industry" value={company.industry} />
                <Field label="Company size" value={company.companySize} />
                <Field label="Location" value={company.location} />
                <Field label="Website" value={company.website} />
              </div>
              <div className="detail-field mt-4">
                <label>Description</label>
                {company.description ? <p>{company.description}</p> : <p className="empty">Not provided</p>}
              </div>
            </div>

            <div className="detail-section">
              <h2>Contact</h2>
              <div className="detail-grid">
                <Field label="Contact name" value={company.contactName} />
                <Field label="Contact phone" value={company.contactPhone} />
              </div>
            </div>

            <div className="detail-section">
              <h2>Status</h2>
              <div className="detail-grid">
                <Field label="Onboarding" value={company.onboardingCompleted ? 'Completed' : 'Incomplete'} />
                <Field label="Internships posted" value={String(company.internshipCount)} />
                <Field label="Registered" value={formatDisplayDate(company.createdAt)} />
                <Field
                  label="Last reviewed"
                  value={company.approvalReviewedAt ? formatDisplayDate(company.approvalReviewedAt) : null}
                />
              </div>
            </div>
          </div>

          {actionMessage && <div className="banner banner-success mt-6">{actionMessage}</div>}
          {actionError && <div className="banner banner-warning mt-6">{actionError}</div>}

          {(company.approvalStatus === 'APPROVED' || company.approvalStatus === 'SUSPENDED') && (
            <div className="detail-actions">
              <button
                type="button"
                className={company.approvalStatus === 'APPROVED' ? 'btn btn-danger' : 'btn btn-success'}
                disabled={isUpdating}
                onClick={handleToggleStatus}
              >
                {isUpdating
                  ? 'Please wait…'
                  : company.approvalStatus === 'APPROVED'
                    ? 'Suspend company'
                    : 'Reactivate company'}
              </button>
            </div>
          )}

          {(company.approvalStatus === 'PENDING' || company.approvalStatus === 'REJECTED') && (
            <p className="mt-6">
              <Link to={`/requests/${company.companyProfileId}`} className="back-link" style={{ marginBottom: 0 }}>
                Review this company's initial approval request →
              </Link>
            </p>
          )}

          <h2 className="section-heading">Internships posted</h2>
          {internships === null && <p className="text-secondary">Loading…</p>}
          {internships && internships.length === 0 && <p className="text-secondary">No internships posted yet.</p>}
          {internships && internships.length > 0 && (
            <div className="table-wrap">
              <table className="data-table">
                <thead>
                  <tr>
                    <th>Title</th>
                    <th>Status</th>
                    <th>Deadline</th>
                    <th>Applications</th>
                  </tr>
                </thead>
                <tbody>
                  {internships.map((internship) => (
                    <tr key={internship.id}>
                      <td>{internship.title}</td>
                      <td>
                        <span className={`badge ${internship.status === 'OPEN' ? 'badge-approved' : 'badge-suspended'}`}>
                          {internship.status}
                        </span>
                      </td>
                      <td className="cell-secondary">{formatDisplayDate(internship.applicationDeadline)}</td>
                      <td className="cell-secondary">{internship.applicationCount}</td>
                    </tr>
                  ))}
                </tbody>
              </table>
            </div>
          )}
        </div>
      )}
    </div>
  )
}
