import { useCallback, useEffect, useState } from 'react'
import { useNavigate, useSearchParams } from 'react-router-dom'
import { Pagination } from '../components/Pagination'
import { EmptyView, ErrorView, LoadingView } from '../components/StateViews'
import { ApiError, listApplications, type AdminApplicationListItem, type Page } from '../lib/api'
import { formatDisplayDate } from '../lib/date'

function isStatus(value: string | null): value is 'APPLIED' | 'ACCEPTED' | 'REJECTED' {
  return value === 'APPLIED' || value === 'ACCEPTED' || value === 'REJECTED'
}

/** Platform-wide, read-only application visibility. Filterable by internship (e.g. navigated
 *  here from an internship's detail page) and by status — never a place to change a status;
 *  the company-driven workflow is the only place that happens. */
export function ApplicationsPage() {
  const navigate = useNavigate()
  const [searchParams, setSearchParams] = useSearchParams()

  const internshipId = searchParams.get('internshipId') ?? undefined
  const statusParam = searchParams.get('status')
  const status = isStatus(statusParam) ? statusParam : undefined
  const page = Number(searchParams.get('page') ?? '0') || 0

  const [result, setResult] = useState<Page<AdminApplicationListItem> | null>(null)
  const [error, setError] = useState<string | null>(null)

  const load = useCallback(() => {
    setResult(null)
    setError(null)
    listApplications({ internshipId, status, page, size: 20 })
      .then(setResult)
      .catch((loadError: unknown) => {
        setError(loadError instanceof ApiError ? loadError.message : 'Unable to load applications.')
      })
  }, [internshipId, status, page])

  useEffect(() => {
    load()
  }, [load])

  function updateParams(next: Record<string, string | undefined>) {
    const merged = new URLSearchParams(searchParams)
    for (const [key, value] of Object.entries(next)) {
      if (value) {
        merged.set(key, value)
      } else {
        merged.delete(key)
      }
    }
    if (!('page' in next)) {
      merged.delete('page')
    }
    setSearchParams(merged)
  }

  const statusBadgeClass = (s: string) =>
    s === 'ACCEPTED' ? 'badge-approved' : s === 'REJECTED' ? 'badge-rejected' : 'badge-pending'

  return (
    <div>
      <div className="page-header">
        <h1>Applications</h1>
      </div>

      <div className="toolbar">
        {internshipId && (
          <span className="banner banner-warning">
            Filtered to one internship.{' '}
            <button
              type="button"
              className="btn btn-secondary"
              style={{ marginLeft: 8 }}
              onClick={() => updateParams({ internshipId: undefined })}
            >
              Clear
            </button>
          </span>
        )}
        <select
          value={status ?? ''}
          onChange={(event) => updateParams({ status: event.target.value || undefined })}
        >
          <option value="">All statuses</option>
          <option value="APPLIED">Applied</option>
          <option value="ACCEPTED">Accepted</option>
          <option value="REJECTED">Rejected</option>
        </select>
      </div>

      {result === null && !error && <LoadingView />}
      {error && <ErrorView message={error} onRetry={load} />}
      {result && result.content.length === 0 && <EmptyView title="No applications match these filters." />}

      {result && result.content.length > 0 && (
        <>
          <div className="table-wrap">
            <table className="data-table">
              <thead>
                <tr>
                  <th>Internship</th>
                  <th>Company</th>
                  <th>Applicant</th>
                  <th>Status</th>
                  <th>Applied</th>
                </tr>
              </thead>
              <tbody>
                {result.content.map((application) => (
                  <tr
                    key={application.id}
                    className="clickable"
                    onClick={() => navigate(`/applications/${application.id}`)}
                  >
                    <td>{application.internshipTitle ?? 'Unknown internship'}</td>
                    <td className="cell-secondary">{application.companyName ?? '—'}</td>
                    <td>
                      {application.applicantName ?? 'Unknown applicant'}
                      <br />
                      <span className="cell-secondary">{application.applicantEmail}</span>
                    </td>
                    <td>
                      <span className={`badge ${statusBadgeClass(application.status)}`}>{application.status}</span>
                    </td>
                    <td className="cell-secondary">{formatDisplayDate(application.appliedAt)}</td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>

          <Pagination
            page={result.number}
            totalPages={result.totalPages}
            totalElements={result.totalElements}
            onPageChange={(nextPage) => updateParams({ page: String(nextPage) })}
          />
        </>
      )}
    </div>
  )
}
