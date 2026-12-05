import { useCallback, useEffect, useState } from 'react'
import { useSearchParams } from 'react-router-dom'
import { Pagination } from '../components/Pagination'
import { EmptyView, ErrorView, LoadingView } from '../components/StateViews'
import {
  ApiError,
  listPathConnectReports,
  reviewPathConnectReport,
  type Page,
  type PathConnectReport,
  type PathConnectReportStatus,
} from '../lib/api'
import { formatDisplayDate } from '../lib/date'

function isReportStatus(value: string | null): value is PathConnectReportStatus {
  return value === 'OPEN' || value === 'REVIEWED' || value === 'DISMISSED'
}

/**
 * Real end-user reports (a student reporting a PATH Connect representative) — distinct from
 * ModerationPage's admin-raised flags. Structurally a copy of that page's Page<T>/Pagination/
 * StateViews conventions; see lib/api.ts's PathConnectReport section for why this reads its own
 * table rather than admin_moderation_flags.
 */
export function PathConnectReportsPage() {
  const [searchParams, setSearchParams] = useSearchParams()
  const statusParam = searchParams.get('status')
  const status = isReportStatus(statusParam) ? statusParam : 'OPEN'
  const page = Number(searchParams.get('page') ?? '0') || 0

  const [result, setResult] = useState<Page<PathConnectReport> | null>(null)
  const [error, setError] = useState<string | null>(null)

  const [actingId, setActingId] = useState<string | null>(null)
  const [actionError, setActionError] = useState<string | null>(null)

  const load = useCallback(() => {
    setResult(null)
    setError(null)
    listPathConnectReports({ status, page, size: 20 })
      .then(setResult)
      .catch((loadError: unknown) => {
        setError(loadError instanceof ApiError ? loadError.message : 'Unable to load PATH Connect reports.')
      })
  }, [status, page])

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

  async function handleDismiss(report: PathConnectReport) {
    const resolutionNote = window.prompt('Resolution note (optional):') ?? undefined
    setActingId(report.id)
    setActionError(null)
    try {
      await reviewPathConnectReport(report.id, { status: 'DISMISSED', resolutionNote, revokeRepresentative: false })
      load()
    } catch (reviewError) {
      setActionError(reviewError instanceof ApiError ? reviewError.message : 'Unable to dismiss this report.')
    } finally {
      setActingId(null)
    }
  }

  async function handleReviewAndRevoke(report: PathConnectReport) {
    const confirmed = window.confirm(
      `Mark this report reviewed and revoke ${report.representativeDisplayName ?? 'this representative'}'s PATH Connect access?`,
    )
    if (!confirmed) {
      return
    }
    const resolutionNote = window.prompt('Resolution note (optional):') ?? undefined
    setActingId(report.id)
    setActionError(null)
    try {
      await reviewPathConnectReport(report.id, { status: 'REVIEWED', resolutionNote, revokeRepresentative: true })
      load()
    } catch (reviewError) {
      setActionError(reviewError instanceof ApiError ? reviewError.message : 'Unable to review this report.')
    } finally {
      setActingId(null)
    }
  }

  return (
    <div>
      <div className="page-header">
        <h1>PATH Connect Reports</h1>
      </div>

      <div className="filter-tabs">
        <button
          type="button"
          className={`filter-tab${status === 'OPEN' ? ' active' : ''}`}
          onClick={() => updateParams({ status: undefined })}
        >
          Open
        </button>
        <button
          type="button"
          className={`filter-tab${status === 'REVIEWED' ? ' active' : ''}`}
          onClick={() => updateParams({ status: 'REVIEWED' })}
        >
          Reviewed
        </button>
        <button
          type="button"
          className={`filter-tab${status === 'DISMISSED' ? ' active' : ''}`}
          onClick={() => updateParams({ status: 'DISMISSED' })}
        >
          Dismissed
        </button>
      </div>

      {actionError && <div className="banner banner-warning mt-4">{actionError}</div>}

      {result === null && !error && <LoadingView />}
      {error && <ErrorView message={error} onRetry={load} />}
      {result && result.content.length === 0 && (
        <EmptyView
          title={
            status === 'OPEN'
              ? 'No open reports.'
              : status === 'REVIEWED'
                ? 'No reviewed reports yet.'
                : 'No dismissed reports yet.'
          }
        />
      )}

      {result && result.content.length > 0 && (
        <>
          <div className="table-wrap">
            <table className="data-table">
              <thead>
                <tr>
                  <th>Representative</th>
                  <th>Reason</th>
                  <th>Details</th>
                  <th>Reported by</th>
                  <th>Reported</th>
                  <th>Status</th>
                  <th></th>
                </tr>
              </thead>
              <tbody>
                {result.content.map((report) => (
                  <tr key={report.id}>
                    <td>
                      {report.representativeDisplayName ?? 'Unknown representative'}
                      <br />
                      <span className="cell-secondary">{report.companyName}</span>
                    </td>
                    <td>{report.reason.replace(/_/g, ' ')}</td>
                    <td>{report.details ?? <span className="cell-secondary">—</span>}</td>
                    <td className="cell-secondary">{report.reporterEmail}</td>
                    <td className="cell-secondary">{formatDisplayDate(report.createdAt)}</td>
                    <td>
                      <span
                        className={`badge ${
                          report.status === 'OPEN'
                            ? 'badge-pending'
                            : report.status === 'REVIEWED'
                              ? 'badge-approved'
                              : 'badge-rejected'
                        }`}
                      >
                        {report.status}
                      </span>
                    </td>
                    <td>
                      {report.status === 'OPEN' && (
                        <div style={{ display: 'flex', gap: 8 }}>
                          <button
                            type="button"
                            className="btn btn-secondary"
                            disabled={actingId === report.id}
                            onClick={() => handleDismiss(report)}
                          >
                            Dismiss
                          </button>
                          <button
                            type="button"
                            className="btn btn-danger"
                            disabled={actingId === report.id}
                            onClick={() => handleReviewAndRevoke(report)}
                          >
                            {actingId === report.id ? 'Please wait…' : 'Review & revoke'}
                          </button>
                        </div>
                      )}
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
            onPageChange={(nextPage) => updateParams({ page: String(nextPage) })}
          />
        </>
      )}
    </div>
  )
}
