import { useCallback, useEffect, useState, type FormEvent } from 'react'
import { useNavigate, useSearchParams } from 'react-router-dom'
import { Pagination } from '../components/Pagination'
import { EmptyView, ErrorView, LoadingView } from '../components/StateViews'
import { ApiError, listInternships, type AdminInternshipListItem, type Page } from '../lib/api'
import { formatDisplayDate } from '../lib/date'

function isStatus(value: string | null): value is 'OPEN' | 'CLOSED' {
  return value === 'OPEN' || value === 'CLOSED'
}

/** Every internship on the platform — search by title, filter by status, backend-paginated. */
export function InternshipsPage() {
  const navigate = useNavigate()
  const [searchParams, setSearchParams] = useSearchParams()

  const statusParam = searchParams.get('status')
  const status = isStatus(statusParam) ? statusParam : undefined
  const search = searchParams.get('search') ?? ''
  const page = Number(searchParams.get('page') ?? '0') || 0

  const [searchInput, setSearchInput] = useState(search)
  const [result, setResult] = useState<Page<AdminInternshipListItem> | null>(null)
  const [error, setError] = useState<string | null>(null)

  const load = useCallback(() => {
    setResult(null)
    setError(null)
    listInternships({ status, search: search || undefined, page, size: 20 })
      .then(setResult)
      .catch((loadError: unknown) => {
        setError(loadError instanceof ApiError ? loadError.message : 'Unable to load internships.')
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
        <h1>Internships</h1>
      </div>

      <form className="toolbar" onSubmit={handleSearchSubmit}>
        <div className="toolbar-search">
          <input
            type="search"
            placeholder="Search by title…"
            value={searchInput}
            onChange={(event) => setSearchInput(event.target.value)}
          />
        </div>
        <select
          value={status ?? ''}
          onChange={(event) => updateParams({ status: event.target.value || undefined })}
        >
          <option value="">All statuses</option>
          <option value="OPEN">Open</option>
          <option value="CLOSED">Closed</option>
        </select>
        <button type="submit" className="btn btn-secondary">
          Search
        </button>
      </form>

      {result === null && !error && <LoadingView />}
      {error && <ErrorView message={error} onRetry={load} />}
      {result && result.content.length === 0 && <EmptyView title="No internships match these filters." />}

      {result && result.content.length > 0 && (
        <>
          <div className="table-wrap">
            <table className="data-table">
              <thead>
                <tr>
                  <th>Title</th>
                  <th>Company</th>
                  <th>Status</th>
                  <th>Deadline</th>
                  <th>Applications</th>
                </tr>
              </thead>
              <tbody>
                {result.content.map((internship) => (
                  <tr
                    key={internship.id}
                    className="clickable"
                    onClick={() => navigate(`/internships/${internship.id}`)}
                  >
                    <td>{internship.title}</td>
                    <td className="cell-secondary">{internship.companyName ?? 'Unknown company'}</td>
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
