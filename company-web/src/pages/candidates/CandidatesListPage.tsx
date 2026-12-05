import { useCallback, useEffect, useState } from 'react'
import { useNavigate, useParams } from 'react-router-dom'
import { EmptyView, ErrorView, LoadingView } from '../../components/StateViews'
import { ApiError, listCandidates, type CandidateListItem } from '../../lib/api'
import { formatDisplayDate } from '../../lib/date'

function describeError(err: unknown, fallback: string): string {
  return err instanceof ApiError ? err.message : fallback
}

function statusBadgeClass(status: CandidateListItem['status']): string {
  switch (status) {
    case 'ACCEPTED':
      return 'badge badge-approved'
    case 'APPLIED':
      return 'badge badge-pending'
    case 'REJECTED':
      return 'badge badge-rejected'
  }
}

/**
 * A deliberately minimal applicant list — only what Interview Feedback needs (name, status,
 * when they applied, academic background). This is new ground for company-web (there was no
 * candidate list/detail page here before); the full applicant-management experience stays
 * mobile-first, matching the rest of this portal's existing scope decisions.
 */
export function CandidatesListPage() {
  const { internshipId } = useParams<{ internshipId: string }>()
  const navigate = useNavigate()

  const [candidates, setCandidates] = useState<CandidateListItem[] | null>(null)
  const [error, setError] = useState<string | null>(null)

  const load = useCallback(() => {
    if (!internshipId) return
    setCandidates(null)
    setError(null)
    listCandidates(internshipId)
      .then(setCandidates)
      .catch((err: unknown) => setError(describeError(err, 'Unable to load candidates.')))
  }, [internshipId])

  useEffect(() => {
    load()
  }, [load])

  if (!internshipId) {
    return <ErrorView message="No internship selected." onRetry={() => navigate('/internships')} />
  }

  return (
    <div>
      <button type="button" className="back-link" onClick={() => navigate(`/internships/${internshipId}`)}>
        ← Back to internship
      </button>

      <div className="page-header">
        <h1>Candidates</h1>
      </div>

      {candidates === null && !error && <LoadingView />}
      {error && <ErrorView message={error} onRetry={load} />}
      {candidates && candidates.length === 0 && (
        <EmptyView title="No candidates yet." body="Applicants will appear here once someone applies." />
      )}

      {candidates && candidates.length > 0 && (
        <div className="table-wrap">
          <table className="data-table">
            <thead>
              <tr>
                <th>Candidate</th>
                <th>Institution</th>
                <th>Applied</th>
                <th>Status</th>
                <th></th>
              </tr>
            </thead>
            <tbody>
              {candidates.map((candidate) => (
                <tr key={candidate.applicationId}>
                  <td>{candidate.applicantName ?? 'Unnamed applicant'}</td>
                  <td>
                    {candidate.institutionName ?? <span className="cell-secondary">—</span>}
                    {candidate.major && <span className="cell-secondary"> · {candidate.major}</span>}
                  </td>
                  <td className="cell-secondary">{formatDisplayDate(candidate.appliedAt)}</td>
                  <td>
                    <span className={statusBadgeClass(candidate.status)}>{candidate.status}</span>
                  </td>
                  <td>
                    <button
                      type="button"
                      className="btn btn-secondary"
                      onClick={() => navigate(`/internships/${internshipId}/candidates/${candidate.applicationId}`)}
                    >
                      Open
                    </button>
                  </td>
                </tr>
              ))}
            </tbody>
          </table>
        </div>
      )}
    </div>
  )
}
