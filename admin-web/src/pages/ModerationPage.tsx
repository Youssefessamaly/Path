import { useCallback, useEffect, useState, type FormEvent } from 'react'
import { useSearchParams } from 'react-router-dom'
import { Pagination } from '../components/Pagination'
import { EmptyView, ErrorView, LoadingView } from '../components/StateViews'
import {
  ApiError,
  createModerationFlag,
  listModerationFlags,
  resolveModerationFlag,
  type ModerationFlag,
  type ModerationFlagStatus,
  type ModerationTargetType,
  type Page,
} from '../lib/api'
import { formatDisplayDate } from '../lib/date'

function isFlagStatus(value: string | null): value is ModerationFlagStatus {
  return value === 'OPEN' || value === 'RESOLVED'
}

/**
 * Admin-raised moderation flags. PATH has no end-user "report" feature anywhere today (mobile
 * or company-web) — this is deliberately an admin noting something for follow-up, never
 * presented as if it came from a user report that doesn't exist.
 */
export function ModerationPage() {
  const [searchParams, setSearchParams] = useSearchParams()
  const statusParam = searchParams.get('status')
  const status = isFlagStatus(statusParam) ? statusParam : 'OPEN'
  const page = Number(searchParams.get('page') ?? '0') || 0

  const [result, setResult] = useState<Page<ModerationFlag> | null>(null)
  const [error, setError] = useState<string | null>(null)

  const [targetType, setTargetType] = useState<ModerationTargetType>('USER')
  const [targetId, setTargetId] = useState('')
  const [note, setNote] = useState('')
  const [formError, setFormError] = useState<string | null>(null)
  const [isSubmitting, setIsSubmitting] = useState(false)

  const [resolvingId, setResolvingId] = useState<string | null>(null)
  const [resolveError, setResolveError] = useState<string | null>(null)

  const load = useCallback(() => {
    setResult(null)
    setError(null)
    listModerationFlags({ status, page, size: 20 })
      .then(setResult)
      .catch((loadError: unknown) => {
        setError(loadError instanceof ApiError ? loadError.message : 'Unable to load moderation flags.')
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

  async function handleRaiseFlag(event: FormEvent) {
    event.preventDefault()
    if (isSubmitting) {
      return
    }
    setFormError(null)
    setIsSubmitting(true)
    try {
      await createModerationFlag({ targetType, targetId: targetId.trim(), note: note.trim() })
      setTargetId('')
      setNote('')
      load()
    } catch (createError) {
      setFormError(
        createError instanceof ApiError
          ? createError.message
          : 'Something went wrong. Please check the target ID and try again.',
      )
    } finally {
      setIsSubmitting(false)
    }
  }

  async function handleResolve(flag: ModerationFlag) {
    const resolutionNote = window.prompt('Resolution note (required):')
    if (!resolutionNote || !resolutionNote.trim()) {
      return
    }
    setResolvingId(flag.id)
    setResolveError(null)
    try {
      await resolveModerationFlag(flag.id, resolutionNote.trim())
      load()
    } catch (resolveErr) {
      setResolveError(resolveErr instanceof ApiError ? resolveErr.message : 'Unable to resolve this flag.')
    } finally {
      setResolvingId(null)
    }
  }

  return (
    <div>
      <div className="page-header">
        <h1>Reports &amp; Moderation</h1>
      </div>

      <div className="card mt-4" style={{ marginBottom: 24 }}>
        <h2 style={{ marginBottom: 12 }}>Raise a flag</h2>
        <form onSubmit={handleRaiseFlag}>
          <div className="detail-grid">
            <div className="field">
              <label htmlFor="targetType">Target type</label>
              <select
                id="targetType"
                value={targetType}
                onChange={(event) => setTargetType(event.target.value as ModerationTargetType)}
              >
                <option value="USER">User</option>
                <option value="COMPANY_PROFILE">Company</option>
                <option value="INTERNSHIP">Internship</option>
              </select>
            </div>
            <div className="field">
              <label htmlFor="targetId">Target ID</label>
              <input
                id="targetId"
                type="text"
                value={targetId}
                onChange={(event) => setTargetId(event.target.value)}
                placeholder="UUID — from the detail page's URL"
                required
              />
            </div>
          </div>
          <div className="field mt-4">
            <label htmlFor="note">Note</label>
            <input
              id="note"
              type="text"
              value={note}
              onChange={(event) => setNote(event.target.value)}
              placeholder="Why does this need review?"
              required
            />
          </div>
          {formError && <div className="banner banner-warning mt-4">{formError}</div>}
          <button type="submit" className="btn btn-primary mt-4" disabled={isSubmitting}>
            {isSubmitting ? 'Raising…' : 'Raise flag'}
          </button>
        </form>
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
          className={`filter-tab${status === 'RESOLVED' ? ' active' : ''}`}
          onClick={() => updateParams({ status: 'RESOLVED' })}
        >
          Resolved
        </button>
      </div>

      {resolveError && <div className="banner banner-warning mt-4">{resolveError}</div>}

      {result === null && !error && <LoadingView />}
      {error && <ErrorView message={error} onRetry={load} />}
      {result && result.content.length === 0 && (
        <EmptyView title={status === 'OPEN' ? 'No open flags.' : 'No resolved flags yet.'} />
      )}

      {result && result.content.length > 0 && (
        <>
          <div className="table-wrap">
            <table className="data-table">
              <thead>
                <tr>
                  <th>Target</th>
                  <th>Note</th>
                  <th>Raised by</th>
                  <th>Raised</th>
                  <th>Status</th>
                  <th></th>
                </tr>
              </thead>
              <tbody>
                {result.content.map((flag) => (
                  <tr key={flag.id}>
                    <td>
                      {flag.targetType}
                      <br />
                      <span className="cell-secondary">{flag.targetLabel ?? flag.targetId}</span>
                    </td>
                    <td>{flag.note}</td>
                    <td className="cell-secondary">{flag.raisedByAdminEmail}</td>
                    <td className="cell-secondary">{formatDisplayDate(flag.createdAt)}</td>
                    <td>
                      <span className={`badge ${flag.status === 'OPEN' ? 'badge-pending' : 'badge-approved'}`}>
                        {flag.status}
                      </span>
                    </td>
                    <td>
                      {flag.status === 'OPEN' && (
                        <button
                          type="button"
                          className="btn btn-secondary"
                          disabled={resolvingId === flag.id}
                          onClick={() => handleResolve(flag)}
                        >
                          {resolvingId === flag.id ? 'Please wait…' : 'Resolve'}
                        </button>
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
