import { useCallback, useEffect, useState, type FormEvent } from 'react'
import { useNavigate, useSearchParams } from 'react-router-dom'
import { Pagination } from '../components/Pagination'
import { EmptyView, ErrorView, LoadingView } from '../components/StateViews'
import { ApiError, listUsers, type AdminUserListItem, type Page, type Role } from '../lib/api'
import { formatDisplayDate } from '../lib/date'

function isRole(value: string | null): value is Role {
  return value === 'INTERN' || value === 'COMPANY' || value === 'ADMIN'
}

/** Admin's user roster: search by email, filter by role/status, backend-paginated. The active
 *  filters live in the URL so they survive a refresh and are shareable — same pattern as
 *  CompanyRequestsPage's ?status=. */
export function UsersPage() {
  const navigate = useNavigate()
  const [searchParams, setSearchParams] = useSearchParams()

  const roleParam = searchParams.get('role')
  const role = isRole(roleParam) ? roleParam : undefined
  const statusParam = searchParams.get('status')
  const enabled = statusParam === 'active' ? true : statusParam === 'suspended' ? false : undefined
  const search = searchParams.get('search') ?? ''
  const page = Number(searchParams.get('page') ?? '0') || 0

  const [searchInput, setSearchInput] = useState(search)
  const [result, setResult] = useState<Page<AdminUserListItem> | null>(null)
  const [error, setError] = useState<string | null>(null)

  const load = useCallback(() => {
    setResult(null)
    setError(null)
    listUsers({ role, enabled, search: search || undefined, page, size: 20 })
      .then(setResult)
      .catch((loadError: unknown) => {
        setError(loadError instanceof ApiError ? loadError.message : 'Unable to load users.')
      })
  }, [role, enabled, search, page])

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
    // Any filter change restarts pagination at page 0, unless the caller is the page control
    // itself (which sets "page" explicitly and nothing else).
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
        <h1>Users</h1>
      </div>

      <form className="toolbar" onSubmit={handleSearchSubmit}>
        <div className="toolbar-search">
          <input
            type="search"
            placeholder="Search by email…"
            value={searchInput}
            onChange={(event) => setSearchInput(event.target.value)}
          />
        </div>
        <select value={role ?? ''} onChange={(event) => updateParams({ role: event.target.value || undefined })}>
          <option value="">All roles</option>
          <option value="INTERN">Intern</option>
          <option value="COMPANY">Company</option>
          <option value="ADMIN">Admin</option>
        </select>
        <select
          value={statusParam ?? ''}
          onChange={(event) => updateParams({ status: event.target.value || undefined })}
        >
          <option value="">All statuses</option>
          <option value="active">Active</option>
          <option value="suspended">Suspended</option>
        </select>
        <button type="submit" className="btn btn-secondary">
          Search
        </button>
      </form>

      {result === null && !error && <LoadingView />}
      {error && <ErrorView message={error} onRetry={load} />}

      {result && result.content.length === 0 && (
        <EmptyView title="No users match these filters." />
      )}

      {result && result.content.length > 0 && (
        <>
          <div className="table-wrap">
            <table className="data-table">
              <thead>
                <tr>
                  <th>Email</th>
                  <th>Role</th>
                  <th>Status</th>
                  <th>Registered</th>
                </tr>
              </thead>
              <tbody>
                {result.content.map((user) => (
                  <tr key={user.id} className="clickable" onClick={() => navigate(`/users/${user.id}`)}>
                    <td>{user.email}</td>
                    <td className="cell-secondary">{user.role}</td>
                    <td>
                      <span className={`badge ${user.enabled ? 'badge-approved' : 'badge-rejected'}`}>
                        {user.enabled ? 'Active' : 'Suspended'}
                      </span>
                    </td>
                    <td className="cell-secondary">{formatDisplayDate(user.createdAt)}</td>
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
