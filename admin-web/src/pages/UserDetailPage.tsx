import { useCallback, useEffect, useState } from 'react'
import { Link, useParams } from 'react-router-dom'
import { ErrorView, LoadingView } from '../components/StateViews'
import { ApiError, getUser, updateUserStatus, type AdminUserDetail } from '../lib/api'
import { formatDisplayDate } from '../lib/date'

function Field({ label, value }: { label: string; value: string | null | undefined }) {
  return (
    <div className="detail-field">
      <label>{label}</label>
      {value ? <p>{value}</p> : <p className="empty">Not provided</p>}
    </div>
  )
}

/** One user's account detail — profile fields come straight from the backend's
 *  AdminUserDetailResponse; nothing here is inferred or invented. Suspend/reactivate is
 *  disabled entirely for ADMIN accounts, matching the backend's own refusal (see
 *  AdminUserService.setEnabled). */
export function UserDetailPage() {
  const { userId } = useParams<{ userId: string }>()

  const [user, setUser] = useState<AdminUserDetail | null>(null)
  const [loadError, setLoadError] = useState<string | null>(null)
  const [actionError, setActionError] = useState<string | null>(null)
  const [actionMessage, setActionMessage] = useState<string | null>(null)
  const [isUpdating, setIsUpdating] = useState(false)

  const load = useCallback(() => {
    if (!userId) {
      return
    }
    setUser(null)
    setLoadError(null)
    getUser(userId)
      .then(setUser)
      .catch((error: unknown) => {
        setLoadError(error instanceof ApiError ? error.message : 'Unable to load this user.')
      })
  }, [userId])

  useEffect(() => {
    load()
  }, [load])

  async function handleToggleStatus() {
    if (!userId || !user || isUpdating) {
      return
    }

    const nextEnabled = !user.enabled
    const verb = nextEnabled ? 'reactivate' : 'suspend'
    const confirmed = window.confirm(
      `Are you sure you want to ${verb} ${user.email}?${
        nextEnabled ? '' : ' They will be signed out immediately and unable to log in.'
      }`,
    )
    if (!confirmed) {
      return
    }

    setIsUpdating(true)
    setActionError(null)
    setActionMessage(null)

    try {
      const updated = await updateUserStatus(userId, nextEnabled)
      setUser(updated)
      setActionMessage(nextEnabled ? 'User reactivated.' : 'User suspended.')
    } catch (error) {
      setActionError(error instanceof ApiError ? error.message : 'Something went wrong. Please try again.')
    } finally {
      setIsUpdating(false)
    }
  }

  return (
    <div>
      <Link to="/users" className="back-link">
        ← Back to users
      </Link>

      {user === null && !loadError && <LoadingView />}
      {loadError && <ErrorView message={loadError} onRetry={load} />}

      {user && (
        <div className="card">
          <div className="detail-header">
            <h1>{user.email}</h1>
            <span className={`badge ${user.enabled ? 'badge-approved' : 'badge-rejected'}`}>
              {user.enabled ? 'Active' : 'Suspended'}
            </span>
          </div>
          <p className="text-secondary">{user.role}</p>

          <div className="detail-sections">
            <div className="detail-section">
              <h2>Account</h2>
              <div className="detail-grid">
                <Field label="Registered" value={formatDisplayDate(user.createdAt)} />
                <Field label="Last updated" value={formatDisplayDate(user.updatedAt)} />
              </div>
            </div>

            {user.internProfile && (
              <div className="detail-section">
                <h2>Intern profile</h2>
                <div className="detail-grid">
                  <Field
                    label="Name"
                    value={[user.internProfile.firstName, user.internProfile.lastName].filter(Boolean).join(' ') || null}
                  />
                  <Field label="Phone" value={user.internProfile.phoneNumber} />
                  <Field label="Institution" value={user.internProfile.institutionName} />
                  <Field label="Academic level" value={user.internProfile.academicLevel} />
                  <Field label="Major" value={user.internProfile.major} />
                </div>
              </div>
            )}

            {user.companyProfile && (
              <div className="detail-section">
                <h2>Company profile</h2>
                <div className="detail-grid">
                  <Field label="Company name" value={user.companyProfile.companyName} />
                  <Field label="Industry" value={user.companyProfile.industry} />
                  <Field label="Approval status" value={user.companyProfile.approvalStatus} />
                  <Field label="Onboarding" value={user.companyProfile.onboardingCompleted ? 'Completed' : 'Incomplete'} />
                </div>
                <p className="mt-4">
                  <Link to={`/companies/${user.companyProfile.id}`} className="back-link" style={{ marginBottom: 0 }}>
                    View full company record →
                  </Link>
                </p>
              </div>
            )}
          </div>

          {actionMessage && <div className="banner banner-success mt-6">{actionMessage}</div>}
          {actionError && <div className="banner banner-warning mt-6">{actionError}</div>}

          {user.role !== 'ADMIN' && (
            <div className="detail-actions">
              <button
                type="button"
                className={user.enabled ? 'btn btn-danger' : 'btn btn-success'}
                disabled={isUpdating}
                onClick={handleToggleStatus}
              >
                {isUpdating ? 'Please wait…' : user.enabled ? 'Suspend user' : 'Reactivate user'}
              </button>
            </div>
          )}
        </div>
      )}
    </div>
  )
}
