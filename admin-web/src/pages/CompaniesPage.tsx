import { useCallback, useEffect, useState, type FormEvent } from 'react'
import { useNavigate, useSearchParams } from 'react-router-dom'
import { Pagination } from '../components/Pagination'
import { EmptyView, ErrorView, LoadingView } from '../components/StateViews'
import { StatusBadge } from '../components/StatusBadge'
import { ApiError, listCompanies, type AdminCompanyListItem, type ApprovalStatus, type Page } from '../lib/api'
import { formatDisplayDate } from '../lib/date'

function isApprovalStatus(value: string | null): value is ApprovalStatus {
  return value === 'PENDING' || value === 'APPROVED' || value === 'REJECTED' || value === 'SUSPENDED'
}

/** The full company roster — distinct from the PENDING-only review queue at /requests. Search
 *  by name, filter by any approval status, backend-paginated. */
export function CompaniesPage() {
  const navigate = useNavigate()
  const [searchParams, setSearchParams] = useSearchParams()

  const statusParam = searchParams.get('status')
  const status = isApprovalStatus(statusParam) ? statusParam : undefined
  const search = searchParams.get('search') ?? ''
  const page = Number(searchParams.get('page') ?? '0') || 0

  const [searchInput, setSearchInput] = useState(search)
  const [result, setResult] = useState<Page<AdminCompanyListItem> | null>(null)
  const [error, setError] = useState<string | null>(null)

  const load = useCallback(() => {
    setResult(null)
    setError(null)
    listCompanies({ status, search: search || undefined, page, size: 20 })
      .then(setResult)
      .catch((loadError: unknown) => {
        setError(loadError instanceof ApiError ? loadError.message : 'Unable to load companies.')
      })
  }, [status, search, page])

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

  function handleSearchSubmit(event: FormEvent) {
    event.preventDefault()
    updateParams({ search: searchInput.trim() || undefined })
  }

  return (
    <div>
      <div className="page-header">
        <h1>Companies</h1>
      </div>

      <form className="toolbar" onSubmit={handleSearchSubmit}>
        <div className="toolbar-search">
          <input
            type="search"
            placeholder="Search by company name…"
            value={searchInput}
            onChange={(event) => setSearchInput(event.target.value)}
          />
        </div>
        <select
          value={status ?? ''}
          onChange={(event) => updateParams({ status: event.target.value || undefined })}
        >
          <option value="">All statuses</option>
          <option value="PENDING">Pending</option>
          <option value="APPROVED">Approved</option>
          <option value="SUSPENDED">Suspended</option>
          <option value="REJECTED">Rejected</option>
        </select>
        <button type="submit" className="btn btn-secondary">
          Search
        </button>
      </form>

      {result === null && !error && <LoadingView />}
      {error && <ErrorView message={error} onRetry={load} />}

      {result && result.content.length === 0 && <EmptyView title="No companies match these filters." />}

      {result && result.content.length > 0 && (
        <>
          <div className="table-wrap">
            <table className="data-table">
              <thead>
                <tr>
                  <th>Company</th>
                  <th>Email</th>
                  <th>Industry</th>
                  <th>Status</th>
                  <th>Registered</th>
                </tr>
              </thead>
              <tbody>
                {result.content.map((company) => (
                  <tr
                    key={company.companyProfileId}
                    className="clickable"
                    onClick={() => navigate(`/companies/${company.companyProfileId}`)}
                  >
                    <td>{company.companyName ?? 'Unnamed company'}</td>
                    <td className="cell-secondary">{company.email ?? '—'}</td>
                    <td className="cell-secondary">{company.industry ?? '—'}</td>
                    <td>
                      <StatusBadge status={company.approvalStatus} />
                    </td>
                    <td className="cell-secondary">{formatDisplayDate(company.createdAt)}</td>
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
