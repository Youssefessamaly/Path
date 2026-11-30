import { useCallback, useEffect, useState } from 'react'
import { Link } from 'react-router-dom'
import { ErrorView, LoadingView } from '../components/StateViews'
import { ApiError, getOverview, type AdminOverview } from '../lib/api'
import { formatDisplayDate } from '../lib/date'

const TIME_RANGES: { label: string; days: number }[] = [
  { label: '7 days', days: 7 },
  { label: '30 days', days: 30 },
  { label: '90 days', days: 90 },
]

function StatCard({
  label,
  value,
  sub,
  attention = false,
}: {
  label: string
  value: number
  sub?: string
  attention?: boolean
}) {
  return (
    <div className={`stat-card${attention ? ' stat-card-attention' : ''}`}>
      <span className="stat-label">{label}</span>
      <span className="stat-value">{value.toLocaleString('en-US')}</span>
      {sub && <span className="stat-sub">{sub}</span>}
    </div>
  )
}

/**
 * Real, database-backed platform statistics (see AdminOverviewService) — every number here
 * comes directly from the backend response, nothing is estimated or hardcoded on this page.
 */
export function OverviewPage() {
  const [days, setDays] = useState(30)
  const [overview, setOverview] = useState<AdminOverview | null>(null)
  const [error, setError] = useState<string | null>(null)

  const load = useCallback(() => {
    setOverview(null)
    setError(null)
    getOverview(days)
      .then(setOverview)
      .catch((loadError: unknown) => {
        setError(loadError instanceof ApiError ? loadError.message : 'Unable to load platform statistics.')
      })
  }, [days])

  useEffect(() => {
    load()
  }, [load])

  return (
    <div>
      <div className="page-header">
        <h1>Overview</h1>
      </div>

      <div className="filter-tabs">
        {TIME_RANGES.map((range) => (
          <button
            key={range.days}
            type="button"
            className={`filter-tab${range.days === days ? ' active' : ''}`}
            onClick={() => setDays(range.days)}
          >
            {range.label}
          </button>
        ))}
        <button type="button" className="btn btn-secondary" onClick={load}>
          Refresh
        </button>
      </div>

      {overview === null && !error && <LoadingView />}
      {error && <ErrorView message={error} onRetry={load} />}

      {overview && (
        <>
          <div className="stat-grid">
            <StatCard label="Total users" value={overview.totalUsers} />
            <StatCard label="Interns" value={overview.totalInterns} />
            <StatCard label="Companies" value={overview.totalCompanies} />
            <StatCard
              label={`New registrations (${overview.timeRangeDays}d)`}
              value={overview.recentRegistrations}
            />
          </div>

          <div className="stat-grid">
            <StatCard label="Total internships" value={overview.totalInternships} />
            <StatCard label="Active internships" value={overview.activeInternships} />
            <StatCard label="Closed internships" value={overview.closedInternships} />
            <StatCard
              label={`New postings (${overview.timeRangeDays}d)`}
              value={overview.recentInternshipPostings}
            />
          </div>

          <div className="stat-grid">
            <StatCard label="Total applications" value={overview.totalApplications} />
            <StatCard label="Pending (applied)" value={overview.pendingApplications} />
            <StatCard label="Accepted" value={overview.acceptedApplications} />
            <StatCard label="Rejected" value={overview.rejectedApplications} />
          </div>

          <div className="stat-grid">
            <StatCard
              label="Pending company approvals"
              value={overview.pendingCompanyApprovals}
              sub="Needs admin review"
              attention={overview.pendingCompanyApprovals > 0}
            />
            <StatCard
              label="Open past deadline"
              value={overview.internshipsPastDeadlineStillOpen}
              sub="Still OPEN though the deadline passed"
              attention={overview.internshipsPastDeadlineStillOpen > 0}
            />
          </div>

          <h2 className="section-heading">Recent registrations</h2>
          <div className="card">
            {overview.recentUserList.length === 0 && <p className="text-secondary">No registrations yet.</p>}
            <div className="recent-list">
              {overview.recentUserList.map((user) => (
                <div className="recent-row" key={user.id}>
                  <div className="recent-row-main">
                    <strong>{user.email}</strong>
                    <span className="text-secondary">{user.role}</span>
                  </div>
                  <span className="text-tertiary">{formatDisplayDate(user.createdAt)}</span>
                </div>
              ))}
            </div>
          </div>

          <h2 className="section-heading">Recent internship postings</h2>
          <div className="card">
            {overview.recentInternshipList.length === 0 && <p className="text-secondary">No internships posted yet.</p>}
            <div className="recent-list">
              {overview.recentInternshipList.map((internship) => (
                <div className="recent-row" key={internship.id}>
                  <div className="recent-row-main">
                    <strong>{internship.title}</strong>
                    <span className="text-secondary">{internship.companyName ?? 'Unknown company'}</span>
                  </div>
                  <span className="text-tertiary">{formatDisplayDate(internship.createdAt)}</span>
                </div>
              ))}
            </div>
          </div>

          <h2 className="section-heading">Recent applications</h2>
          <div className="card">
            {overview.recentApplicationList.length === 0 && <p className="text-secondary">No applications yet.</p>}
            <div className="recent-list">
              {overview.recentApplicationList.map((application) => (
                <div className="recent-row" key={application.id}>
                  <div className="recent-row-main">
                    <strong>{application.internshipTitle ?? 'Unknown internship'}</strong>
                    <span className="text-secondary">{application.companyName ?? 'Unknown company'}</span>
                  </div>
                  <span className="text-tertiary">{formatDisplayDate(application.appliedAt)}</span>
                </div>
              ))}
            </div>
          </div>

          {overview.pendingCompanyApprovals > 0 && (
            <p className="mt-6">
              <Link to="/requests" className="back-link">
                Review pending company requests →
              </Link>
            </p>
          )}
        </>
      )}
    </div>
  )
}
