import { useCallback, useEffect, useState } from 'react'
import { useSearchParams } from 'react-router-dom'
import { Pagination } from '../components/Pagination'
import { EmptyView, ErrorView, LoadingView } from '../components/StateViews'
import { ApiError, listAuditLog, type AdminAuditLogEntry, type Page } from '../lib/api'
import { formatDisplayDate } from '../lib/date'

function formatAction(action: string): string {
  return action
    .toLowerCase()
    .split('_')
    .map((word) => word.charAt(0).toUpperCase() + word.slice(1))
    .join(' ')
}

/** Read-only trail of every sensitive admin action (user suspend/reactivate, company suspend/
 *  reactivate/approve/reject, …) — see AdminAuditLogger, the single write path that produced
 *  every row here. Access to this page is itself gated the same way as the rest of the admin
 *  portal (ADMIN role only). */
export function AuditLogPage() {
  const [searchParams, setSearchParams] = useSearchParams()
  const page = Number(searchParams.get('page') ?? '0') || 0

  const [result, setResult] = useState<Page<AdminAuditLogEntry> | null>(null)
  const [error, setError] = useState<string | null>(null)

  const load = useCallback(() => {
    setResult(null)
    setError(null)
    listAuditLog({ page, size: 30 })
      .then(setResult)
      .catch((loadError: unknown) => {
        setError(loadError instanceof ApiError ? loadError.message : 'Unable to load the audit log.')
      })
  }, [page])

  useEffect(() => {
    load()
  }, [load])

  return (
    <div>
      <div className="page-header">
        <h1>Audit Log</h1>
      </div>

      {result === null && !error && <LoadingView />}
      {error && <ErrorView message={error} onRetry={load} />}

      {result && result.content.length === 0 && (
        <EmptyView title="No administrative actions recorded yet." />
      )}

      {result && result.content.length > 0 && (
        <>
          <div className="table-wrap">
            <table className="data-table">
              <thead>
                <tr>
                  <th>When</th>
                  <th>Admin</th>
                  <th>Action</th>
                  <th>Target</th>
                  <th>Outcome</th>
                </tr>
              </thead>
              <tbody>
                {result.content.map((entry) => (
                  <tr key={entry.id}>
                    <td className="cell-secondary">{formatDisplayDate(entry.createdAt)}</td>
                    <td>{entry.adminEmail ?? '—'}</td>
                    <td>{formatAction(entry.action)}</td>
                    <td className="cell-secondary">
                      {entry.targetType ? `${entry.targetType} · ${entry.targetId ?? '—'}` : '—'}
                    </td>
                    <td>
                      <span className={`badge ${entry.outcome === 'SUCCESS' ? 'badge-approved' : 'badge-rejected'}`}>
                        {entry.outcome}
                      </span>
                    </td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>

          <Pagination
            page={result.number}
            totalPages={result.totalPages}
            totalElements={result.totalElements}
            onPageChange={(nextPage) => setSearchParams({ page: String(nextPage) })}
          />
        </>
      )}
    </div>
  )
}
