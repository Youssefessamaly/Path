import { useCallback, useEffect, useState } from 'react'
import { EmptyView, ErrorView, LoadingView } from '../../components/StateViews'
import { ApiError, listMyConnectInbox, respondToConnectRequest, type RepresentativeInboxRequest } from '../../lib/api'
import { formatDisplayDate } from '../../lib/date'

function describeError(err: unknown, fallback: string): string {
  return err instanceof ApiError ? err.message : fallback
}

function statusBadgeClass(status: RepresentativeInboxRequest['status']): string {
  switch (status) {
    case 'ACCEPTED':
      return 'badge badge-approved'
    case 'PENDING':
      return 'badge badge-pending'
    case 'DECLINED':
    case 'EXPIRED':
    case 'WITHDRAWN':
      return 'badge badge-rejected'
  }
}

/** A representative's own inbox — scoped server-side to their own representative_id, so this
 *  page can only ever show requests sent to the signed-in person, never a teammate's. */
export function PathConnectRequestsInboxPage() {
  const [requests, setRequests] = useState<RepresentativeInboxRequest[] | null>(null)
  const [error, setError] = useState<string | null>(null)

  const [respondingId, setRespondingId] = useState<string | null>(null)
  const [respondError, setRespondError] = useState<string | null>(null)
  const [draftMessages, setDraftMessages] = useState<Record<string, string>>({})

  const load = useCallback(() => {
    setRequests(null)
    setError(null)
    listMyConnectInbox()
      .then(setRequests)
      .catch((err: unknown) => setError(describeError(err, 'Unable to load your PATH Connect inbox.')))
  }, [])

  useEffect(() => {
    load()
  }, [load])

  async function handleRespond(request: RepresentativeInboxRequest, status: 'ACCEPTED' | 'DECLINED') {
    setRespondingId(request.id)
    setRespondError(null)
    try {
      await respondToConnectRequest(request.id, { status, responseMessage: draftMessages[request.id]?.trim() || undefined })
      load()
    } catch (err) {
      setRespondError(describeError(err, 'Unable to respond to this request.'))
    } finally {
      setRespondingId(null)
    }
  }

  return (
    <div>
      <div className="page-header">
        <h1>PATH Connect requests</h1>
      </div>

      {respondError && <div className="banner banner-warning mt-4">{respondError}</div>}

      {requests === null && !error && <LoadingView />}
      {error && <ErrorView message={error} onRetry={load} />}
      {requests && requests.length === 0 && (
        <EmptyView title="No requests yet." body="Requests from PATH Plus students will show up here." />
      )}

      {requests && requests.length > 0 && (
        <div style={{ display: 'flex', flexDirection: 'column', gap: 16 }}>
          {requests.map((request) => (
            <div className="card" key={request.id}>
              <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'flex-start' }}>
                <div>
                  <strong>{request.internDisplayName ?? 'A PATH Plus student'}</strong>
                  <div className="cell-secondary">{formatDisplayDate(request.createdAt)}</div>
                </div>
                <span className={statusBadgeClass(request.status)}>{request.status}</span>
              </div>
              <p style={{ marginTop: 12 }}>{request.message}</p>

              {request.status !== 'PENDING' && request.responseMessage && (
                <div className="banner banner-success mt-4">Your response: {request.responseMessage}</div>
              )}

              {request.status === 'PENDING' && (
                <div className="mt-4">
                  <div className="field">
                    <label htmlFor={`response-${request.id}`}>Response (optional)</label>
                    <input
                      id={`response-${request.id}`}
                      type="text"
                      value={draftMessages[request.id] ?? ''}
                      onChange={(event) => setDraftMessages((prev) => ({ ...prev, [request.id]: event.target.value }))}
                      placeholder="A short note back to the student"
                    />
                  </div>
                  <div style={{ display: 'flex', gap: 8, marginTop: 12 }}>
                    <button
                      type="button"
                      className="btn btn-primary"
                      disabled={respondingId === request.id}
                      onClick={() => handleRespond(request, 'ACCEPTED')}
                    >
                      Accept
                    </button>
                    <button
                      type="button"
                      className="btn btn-secondary"
                      disabled={respondingId === request.id}
                      onClick={() => handleRespond(request, 'DECLINED')}
                    >
                      Decline
                    </button>
                  </div>
                </div>
              )}
            </div>
          ))}
        </div>
      )}
    </div>
  )
}
