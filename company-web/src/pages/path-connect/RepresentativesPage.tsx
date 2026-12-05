import { useCallback, useEffect, useState, type FormEvent } from 'react'
import { useAuth } from '../../auth/useAuth'
import { EmptyView, ErrorView, LoadingView } from '../../components/StateViews'
import {
  acceptRepresentativeInvite,
  ApiError,
  declineRepresentativeInvite,
  getMyRepresentativeStatus,
  inviteRepresentative,
  listRepresentatives,
  revokeRepresentative,
  type Representative,
} from '../../lib/api'

function describeError(err: unknown, fallback: string): string {
  return err instanceof ApiError ? err.message : fallback
}

function statusBadgeClass(status: Representative['status']): string {
  switch (status) {
    case 'ACTIVE':
      return 'badge badge-approved'
    case 'INVITED':
      return 'badge badge-pending'
    case 'DECLINED':
    case 'REVOKED':
      return 'badge badge-rejected'
  }
}

/** Owner-only invite/revoke; any COMPANY user can accept/decline their OWN invitation — see
 *  RepresentativeInviteService/RepresentativeSelfService on the backend. */
export function PathConnectRepresentativesPage() {
  const { membership } = useAuth()
  const isOwner = membership?.role === 'OWNER'

  const [representatives, setRepresentatives] = useState<Representative[] | null>(null)
  const [error, setError] = useState<string | null>(null)

  const [myStatus, setMyStatus] = useState<Representative | 'none' | null>(null)
  const [myStatusActionError, setMyStatusActionError] = useState<string | null>(null)
  const [myStatusActing, setMyStatusActing] = useState(false)

  const [email, setEmail] = useState('')
  const [displayName, setDisplayName] = useState('')
  const [title, setTitle] = useState('')
  const [bio, setBio] = useState('')
  const [inviteError, setInviteError] = useState<string | null>(null)
  const [isInviting, setIsInviting] = useState(false)

  const [revokingId, setRevokingId] = useState<string | null>(null)
  const [revokeError, setRevokeError] = useState<string | null>(null)

  const load = useCallback(() => {
    // Listing the full roster is OWNER-only on the backend (RepresentativeInviteService.
    // listForCompany) — a non-owner would just get a 403, so don't even attempt it; they only
    // ever see their own invitation banner below.
    if (!isOwner) {
      setRepresentatives([])
      setError(null)
      return
    }
    setRepresentatives(null)
    setError(null)
    listRepresentatives()
      .then(setRepresentatives)
      .catch((err: unknown) => setError(describeError(err, 'Unable to load representatives.')))
  }, [isOwner])

  const loadMyStatus = useCallback(() => {
    getMyRepresentativeStatus()
      .then(setMyStatus)
      .catch((err: unknown) => {
        if (err instanceof ApiError && err.status === 404) {
          setMyStatus('none')
        }
        // Any other error here is non-critical (the invite banner is a convenience) — the main
        // list above still loads and surfaces its own errors.
      })
  }, [])

  useEffect(() => {
    load()
    loadMyStatus()
  }, [load, loadMyStatus])

  async function handleInvite(event: FormEvent) {
    event.preventDefault()
    if (isInviting) return
    setInviteError(null)
    setIsInviting(true)
    try {
      await inviteRepresentative({ email: email.trim(), displayName: displayName.trim(), title: title.trim() || undefined, bio: bio.trim() || undefined })
      setEmail('')
      setDisplayName('')
      setTitle('')
      setBio('')
      load()
    } catch (err) {
      setInviteError(describeError(err, 'Unable to send this invitation.'))
    } finally {
      setIsInviting(false)
    }
  }

  async function handleRevoke(representative: Representative) {
    if (!window.confirm(`Revoke ${representative.displayName}'s PATH Connect access?`)) return
    setRevokingId(representative.id)
    setRevokeError(null)
    try {
      await revokeRepresentative(representative.id)
      load()
    } catch (err) {
      setRevokeError(describeError(err, 'Unable to revoke this representative.'))
    } finally {
      setRevokingId(null)
    }
  }

  async function handleAccept() {
    setMyStatusActing(true)
    setMyStatusActionError(null)
    try {
      const updated = await acceptRepresentativeInvite()
      setMyStatus(updated)
      load()
    } catch (err) {
      setMyStatusActionError(describeError(err, 'Unable to accept this invitation.'))
    } finally {
      setMyStatusActing(false)
    }
  }

  async function handleDecline() {
    setMyStatusActing(true)
    setMyStatusActionError(null)
    try {
      const updated = await declineRepresentativeInvite()
      setMyStatus(updated)
      load()
    } catch (err) {
      setMyStatusActionError(describeError(err, 'Unable to decline this invitation.'))
    } finally {
      setMyStatusActing(false)
    }
  }

  return (
    <div>
      <div className="page-header">
        <h1>PATH Connect representatives</h1>
      </div>

      {myStatus && myStatus !== 'none' && myStatus.status === 'INVITED' && (
        <div className="card mt-4" style={{ marginBottom: 24 }}>
          <h2 style={{ marginBottom: 8 }}>You've been invited to represent this company</h2>
          <p className="text-secondary" style={{ marginBottom: 12 }}>
            As a representative, you can offer career guidance to PATH Plus students who request it. You
            choose when to accept, decline, or respond.
          </p>
          {myStatusActionError && <div className="banner banner-warning mt-4">{myStatusActionError}</div>}
          <div style={{ display: 'flex', gap: 8, marginTop: 12 }}>
            <button type="button" className="btn btn-primary" disabled={myStatusActing} onClick={handleAccept}>
              Accept
            </button>
            <button type="button" className="btn btn-secondary" disabled={myStatusActing} onClick={handleDecline}>
              Decline
            </button>
          </div>
        </div>
      )}

      {!isOwner && myStatus && myStatus !== 'none' && myStatus.status === 'ACTIVE' && (
        <div className="card mt-4" style={{ marginBottom: 24 }}>
          <h2 style={{ marginBottom: 8 }}>You're an active PATH Connect representative</h2>
          <p className="text-secondary">
            Students can find you in the directory and send you requests — check{' '}
            <strong>PATH Connect requests</strong> in the sidebar.
          </p>
        </div>
      )}

      {isOwner && (
        <div className="card mt-4" style={{ marginBottom: 24 }}>
          <h2 style={{ marginBottom: 12 }}>Invite a representative</h2>
          <p className="text-secondary" style={{ marginBottom: 12 }}>
            The person must already have an active PATH company account on your team.
          </p>
          <form onSubmit={handleInvite}>
            <div className="detail-grid">
              <div className="field">
                <label htmlFor="rep-email">Email</label>
                <input
                  id="rep-email"
                  type="email"
                  value={email}
                  onChange={(event) => setEmail(event.target.value)}
                  placeholder="teammate@company.com"
                  required
                />
              </div>
              <div className="field">
                <label htmlFor="rep-name">Display name</label>
                <input
                  id="rep-name"
                  type="text"
                  value={displayName}
                  onChange={(event) => setDisplayName(event.target.value)}
                  placeholder="How students will see their name"
                  required
                />
              </div>
            </div>
            <div className="detail-grid mt-4">
              <div className="field">
                <label htmlFor="rep-title">Title (optional)</label>
                <input id="rep-title" type="text" value={title} onChange={(event) => setTitle(event.target.value)} />
              </div>
              <div className="field">
                <label htmlFor="rep-bio">Short bio (optional)</label>
                <input id="rep-bio" type="text" value={bio} onChange={(event) => setBio(event.target.value)} />
              </div>
            </div>
            {inviteError && <div className="banner banner-warning mt-4">{inviteError}</div>}
            <button type="submit" className="btn btn-primary mt-4" disabled={isInviting}>
              {isInviting ? 'Sending…' : 'Send invitation'}
            </button>
          </form>
        </div>
      )}

      {revokeError && <div className="banner banner-warning mt-4">{revokeError}</div>}

      {isOwner && representatives === null && !error && <LoadingView />}
      {isOwner && error && <ErrorView message={error} onRetry={load} />}
      {isOwner && representatives && representatives.length === 0 && (
        <EmptyView title="No representatives yet." body="Invite someone above to get started." />
      )}

      {isOwner && representatives && representatives.length > 0 && (
        <div className="table-wrap">
          <table className="data-table">
            <thead>
              <tr>
                <th>Representative</th>
                <th>Title</th>
                <th>Status</th>
                <th></th>
              </tr>
            </thead>
            <tbody>
              {representatives.map((representative) => (
                <tr key={representative.id}>
                  <td>
                    {representative.displayName}
                    <br />
                    <span className="cell-secondary">{representative.email}</span>
                  </td>
                  <td>{representative.title ?? <span className="cell-secondary">—</span>}</td>
                  <td>
                    <span className={statusBadgeClass(representative.status)}>{representative.status}</span>
                  </td>
                  <td>
                    {isOwner && (representative.status === 'ACTIVE' || representative.status === 'INVITED') && (
                      <button
                        type="button"
                        className="btn btn-secondary"
                        disabled={revokingId === representative.id}
                        onClick={() => handleRevoke(representative)}
                      >
                        {revokingId === representative.id ? 'Please wait…' : 'Revoke'}
                      </button>
                    )}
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
