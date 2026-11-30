import { useCallback, useEffect, useState } from 'react'
import { Link } from 'react-router-dom'
import { ErrorView, LoadingView } from '../components/StateViews'
import { useAuth } from '../auth/useAuth'
import { ApiError, getSettings, type AdminSettings } from '../lib/api'

function Field({ label, value }: { label: string; value: string }) {
  return (
    <div className="detail-field">
      <label>{label}</label>
      <p>{value}</p>
    </div>
  )
}

/**
 * Read-only platform configuration, the admin's own profile, and logout. There is no
 * change-password control here — PATH's only password-change mechanism is the existing
 * Forgot Password flow on the login screen, which works for any account including an admin's.
 * Nothing on this page can change production configuration (see AdminSettingsResponse on the
 * backend for exactly why each field is safe to display).
 */
export function SettingsPage() {
  const { admin, logout } = useAuth()
  const [settings, setSettings] = useState<AdminSettings | null>(null)
  const [error, setError] = useState<string | null>(null)

  const load = useCallback(() => {
    setSettings(null)
    setError(null)
    getSettings()
      .then(setSettings)
      .catch((loadError: unknown) => {
        setError(loadError instanceof ApiError ? loadError.message : 'Unable to load settings.')
      })
  }, [])

  useEffect(() => {
    load()
  }, [load])

  return (
    <div>
      <div className="page-header">
        <h1>Settings</h1>
      </div>

      <div className="card" style={{ marginBottom: 24 }}>
        <h2 style={{ marginBottom: 12 }}>Administrator profile</h2>
        <div className="detail-grid">
          <Field label="Email" value={admin?.email ?? '—'} />
          <Field label="Role" value={admin?.role ?? '—'} />
        </div>
        <p className="text-secondary mt-4">
          To change your password, log out and use <strong>Forgot password</strong> on the login screen.
        </p>
        <div className="detail-actions">
          <button type="button" className="btn btn-danger" onClick={logout}>
            Log out
          </button>
        </div>
      </div>

      <div className="card" style={{ marginBottom: 24 }}>
        <h2 style={{ marginBottom: 12 }}>Audit log</h2>
        <p className="text-secondary">Review every sensitive administrative action taken on PATH.</p>
        <p className="mt-4">
          <Link to="/audit-log" className="back-link" style={{ marginBottom: 0 }}>
            View audit log →
          </Link>
        </p>
      </div>

      <div className="card">
        <h2 style={{ marginBottom: 12 }}>Platform configuration (read-only)</h2>
        {settings === null && !error && <LoadingView />}
        {error && <ErrorView message={error} onRetry={load} />}
        {settings && (
          <div className="detail-grid">
            <Field label="AI evidence analysis" value={settings.aiEvidenceAnalysisMode} />
            <Field
              label="AI privacy review passed"
              value={settings.aiEvidenceAnalysisPrivacyReviewPassed ? 'Yes' : 'No'}
            />
            <Field label="AI rubric drafting" value={settings.aiRubricDraftMode} />
            <Field label="Support inbox" value={settings.supportNotificationEmail} />
          </div>
        )}
      </div>
    </div>
  )
}
