import { useCallback, useEffect, useState, type FormEvent } from 'react'
import { useAuth } from '../../auth/useAuth'
import { ErrorView, LoadingView } from '../../components/StateViews'
import { ApiError, getPathConnectSettings, updatePathConnectSettings, type PathConnectCompanySettings } from '../../lib/api'

function describeError(err: unknown, fallback: string): string {
  return err instanceof ApiError ? err.message : fallback
}

/** OWNER-only to change (the backend enforces this too — see
 *  CompanyPathConnectSettingsService.updateSettings) — any member can view, matching the
 *  read-vs-write split used elsewhere in this portal. */
export function PathConnectSettingsPage() {
  const { membership } = useAuth()
  const isOwner = membership?.role === 'OWNER'

  const [settings, setSettings] = useState<PathConnectCompanySettings | null>(null)
  const [error, setError] = useState<string | null>(null)

  const [enabled, setEnabled] = useState(false)
  const [capacity, setCapacity] = useState(50)
  const [isSaving, setIsSaving] = useState(false)
  const [saveError, setSaveError] = useState<string | null>(null)
  const [savedAt, setSavedAt] = useState<number | null>(null)

  const load = useCallback(() => {
    setSettings(null)
    setError(null)
    getPathConnectSettings()
      .then((result) => {
        setSettings(result)
        setEnabled(result.enabled)
        setCapacity(result.monthlyRequestCapacity)
      })
      .catch((err: unknown) => setError(describeError(err, 'Unable to load PATH Connect settings.')))
  }, [])

  useEffect(() => {
    load()
  }, [load])

  async function handleSave(event: FormEvent) {
    event.preventDefault()
    if (isSaving) return
    setSaveError(null)
    setIsSaving(true)
    try {
      const result = await updatePathConnectSettings({ enabled, monthlyRequestCapacity: capacity })
      setSettings(result)
      setSavedAt(Date.now())
    } catch (err) {
      setSaveError(describeError(err, 'Unable to save these settings.'))
    } finally {
      setIsSaving(false)
    }
  }

  return (
    <div>
      <div className="page-header">
        <h1>PATH Connect settings</h1>
      </div>

      {settings === null && !error && <LoadingView />}
      {error && <ErrorView message={error} onRetry={load} />}

      {settings && (
        <div className="card" style={{ maxWidth: 560 }}>
          <p className="text-secondary" style={{ marginBottom: 16 }}>
            PATH Connect lets your approved representatives offer career guidance to PATH Plus students who
            request it. Subscription status never affects hiring or application ranking — this is
            completely separate from your applicant pipeline.
          </p>

          <form onSubmit={handleSave}>
            <div className="field" style={{ display: 'flex', alignItems: 'center', gap: 10 }}>
              <input
                id="enabled"
                type="checkbox"
                checked={enabled}
                disabled={!isOwner}
                onChange={(event) => setEnabled(event.target.checked)}
              />
              <label htmlFor="enabled" style={{ margin: 0 }}>
                Enable PATH Connect for this company
              </label>
            </div>

            <div className="field mt-4">
              <label htmlFor="capacity">Monthly request capacity</label>
              <input
                id="capacity"
                type="number"
                min={1}
                max={1000}
                value={capacity}
                disabled={!isOwner}
                onChange={(event) => setCapacity(Number(event.target.value))}
              />
              <span className="text-secondary" style={{ fontSize: 13 }}>
                The maximum PATH Connect requests your representatives can receive across all of them, per
                calendar month.
              </span>
            </div>

            {!isOwner && (
              <div className="banner banner-warning mt-4">Only the company owner can change these settings.</div>
            )}
            {saveError && <div className="banner banner-warning mt-4">{saveError}</div>}
            {savedAt && !saveError && <div className="banner banner-success mt-4">Settings saved.</div>}

            {isOwner && (
              <button type="submit" className="btn btn-primary mt-4" disabled={isSaving}>
                {isSaving ? 'Saving…' : 'Save settings'}
              </button>
            )}
          </form>
        </div>
      )}
    </div>
  )
}
