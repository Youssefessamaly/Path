import { useEffect, useState } from 'react'
import { decideModerationReport, getModerationReports, type ModerationDecision, type ModerationReport, type ModerationStatus } from '../lib/api'

export function ContentModerationPage() {
  const [status, setStatus] = useState<ModerationStatus>('PENDING')
  const [offset, setOffset] = useState(0)
  const [revision, setRevision] = useState(0)
  const [reports, setReports] = useState<ModerationReport[]>([])
  const [loading, setLoading] = useState(true)
  const [busy, setBusy] = useState(false)
  const [error, setError] = useState('')
  useEffect(() => {
    let active = true
    getModerationReports(status, offset).then(data => { if (active) { setReports(data); setError('') } })
      .catch(() => { if (active) { setError('Unable to load reports.'); setReports([]) } })
      .finally(() => { if (active) setLoading(false) })
    return () => { active = false }
  }, [status, offset, revision])
  const refresh = () => { setLoading(true); setRevision(n => n + 1) }
  const decide = async (report: ModerationReport, decision: ModerationDecision) => {
    const message = decision === 'DISMISS' ? 'Dismiss this report without action?' : decision === 'REMOVE_LISTING'
      ? 'Close this internship for all users? Existing applications will be retained.'
      : report.targetType === 'APPLICANT' ? 'Disable this intern account? Existing applications will be retained.'
        : 'Revoke company approval and close all its internships? Existing applications will be retained.'
    if (!window.confirm(message)) return
    setBusy(true); setError('')
    try { await decideModerationReport(report.id, decision); refresh() }
    catch { setError('Unable to complete the decision. Refresh to check whether it was already reviewed.') }
    finally { setBusy(false) }
  }
  return <section>
    <h1>Content moderation</h1>
    <p>Review reports and take appropriate action. Reports are confidential and must not be used as automatic grounds for penalties.</p>
    <div style={{ display: 'flex', gap: 12, flexWrap: 'wrap', marginBottom: 20 }}>
      {(['PENDING', 'DISMISSED', 'ACTIONED'] as const).map(value => <button key={value} className="btn btn-secondary" disabled={busy} aria-pressed={status === value} onClick={() => { if (status !== value || offset !== 0) { setLoading(true); setStatus(value); setOffset(0) } }}>{value}</button>)}
      <button className="btn btn-secondary" disabled={busy} onClick={refresh}>Refresh</button>
    </div>
    {error && <p role="alert">{error}</p>}
    {loading ? <p>Loading reports…</p> : reports.length === 0 ? <p>No reports in this page.</p> : reports.map(report => <article key={report.id} style={{ border: '1px solid #d5dedb', borderRadius: 12, padding: 20, marginBottom: 16, overflowWrap: 'anywhere' }}>
      <h2>{report.targetName || 'Unavailable target'} — {report.targetType}</h2>
      <p><strong>{report.reason}</strong> · {new Date(report.createdAt).toLocaleString()}</p>
      <p>Target ID: {report.targetId}</p>
      {report.internshipId && <p>Internship ID: {report.internshipId}</p>}
      <p style={{ whiteSpace: 'pre-wrap' }}>{report.details || 'No additional details provided.'}</p>
      {report.listingDescription && <details><summary>Reported content at submission (up to 10,000 characters)</summary><p style={{ whiteSpace: 'pre-wrap' }}>{report.listingDescription}</p></details>}
      {report.status === 'PENDING' ? <div style={{ display: 'flex', gap: 12, flexWrap: 'wrap', marginTop: 16 }}>
        <button className="btn btn-secondary" disabled={busy} onClick={() => void decide(report, 'DISMISS')}>Dismiss report</button>
        {report.targetType === 'INTERNSHIP' && <button className="btn btn-secondary" disabled={busy} onClick={() => void decide(report, 'REMOVE_LISTING')}>Remove listing</button>}
        <button className="btn btn-secondary" disabled={busy} onClick={() => void decide(report, 'SUSPEND_TARGET')}>{report.targetType === 'APPLICANT' ? 'Suspend applicant' : 'Suspend company'}</button>
      </div> : <p>Decision: {report.resolution} · {report.reviewedAt ? new Date(report.reviewedAt).toLocaleString() : ''}</p>}
    </article>)}
    <div style={{ display: 'flex', gap: 12 }}><button className="btn btn-secondary" disabled={busy || loading || offset === 0} onClick={() => { setLoading(true); setOffset(n => Math.max(0, n - 50)) }}>Previous</button><button className="btn btn-secondary" disabled={busy || loading || reports.length < 50} onClick={() => { setLoading(true); setOffset(n => n + 50) }}>Next</button></div>
  </section>
}
