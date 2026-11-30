import { useCallback, useEffect, useState } from 'react'
import { BarList } from '../components/BarList'
import { ErrorView, LoadingView } from '../components/StateViews'
import { TrendChart } from '../components/TrendChart'
import { ApiError, downloadExportCsv, getAnalytics, type AdminAnalytics } from '../lib/api'

const TIME_RANGES: { label: string; days: number }[] = [
  { label: '30 days', days: 30 },
  { label: '90 days', days: 90 },
  { label: '365 days', days: 365 },
]

/** Every chart here is backed by a real aggregation query (see AdminAnalyticsService) — there
 *  is no daily-active-users/conversion/retention figure because no event data exists to
 *  support one, and "popular internship categories" is PATH's actual data: most-required
 *  skills (there is no category field on an internship). */
export function AnalyticsPage() {
  const [days, setDays] = useState(90)
  const [analytics, setAnalytics] = useState<AdminAnalytics | null>(null)
  const [error, setError] = useState<string | null>(null)
  const [exportError, setExportError] = useState<string | null>(null)

  const load = useCallback(() => {
    setAnalytics(null)
    setError(null)
    getAnalytics(days)
      .then(setAnalytics)
      .catch((loadError: unknown) => {
        setError(loadError instanceof ApiError ? loadError.message : 'Unable to load analytics.')
      })
  }, [days])

  useEffect(() => {
    load()
  }, [load])

  async function handleExport(kind: 'users' | 'companies' | 'internships' | 'applications') {
    setExportError(null)
    try {
      const blob = await downloadExportCsv(kind)
      const url = URL.createObjectURL(blob)
      const link = document.createElement('a')
      link.href = url
      link.download = `path-${kind}.csv`
      document.body.appendChild(link)
      link.click()
      document.body.removeChild(link)
      URL.revokeObjectURL(url)
    } catch (exportErr) {
      setExportError(exportErr instanceof ApiError ? exportErr.message : 'Unable to generate the export.')
    }
  }

  return (
    <div>
      <div className="page-header">
        <h1>Analytics</h1>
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
      </div>

      {analytics === null && !error && <LoadingView />}
      {error && <ErrorView message={error} onRetry={load} />}

      {analytics && (
        <>
          <div className="chart-card card">
            <h3>Registrations (interns vs. companies)</h3>
            <TrendChart
              points={analytics.registrationTrend.map((p) => ({ date: p.date, value: p.internCount + p.companyCount }))}
              seriesLabel="Registrations"
            />
          </div>

          <div className="analytics-grid">
            <div className="chart-card card">
              <h3>Internship postings</h3>
              <TrendChart
                points={analytics.internshipPostingTrend.map((p) => ({ date: p.date, value: p.count }))}
                seriesLabel="Internship postings"
              />
            </div>
            <div className="chart-card card">
              <h3>Applications</h3>
              <TrendChart
                points={analytics.applicationTrend.map((p) => ({ date: p.date, value: p.count }))}
                seriesLabel="Applications"
                color="var(--pathora-amber-500)"
              />
            </div>
          </div>

          <h2 className="section-heading">Application status distribution</h2>
          <div className="card">
            <BarList
              items={[
                { label: 'Applied (pending)', value: analytics.applicationStatusDistribution.applied },
                { label: 'Accepted', value: analytics.applicationStatusDistribution.accepted },
                { label: 'Rejected', value: analytics.applicationStatusDistribution.rejected },
              ]}
            />
          </div>

          <h2 className="section-heading">Most-required skills</h2>
          <p className="text-secondary mt-4">
            PATH has no "category" field on internships — this is the closest real signal: which
            skills internships most commonly require.
          </p>
          <div className="card mt-4">
            <BarList
              items={analytics.mostRequiredSkills.map((s) => ({ label: s.name, value: s.internshipCount }))}
            />
          </div>

          <div className="analytics-grid mt-6">
            <div>
              <h2 className="section-heading">Most active companies (by internships posted)</h2>
              <div className="card">
                <BarList
                  items={analytics.topCompaniesByInternships.map((c) => ({
                    label: c.companyName ?? 'Unnamed company',
                    value: c.count,
                  }))}
                />
              </div>
            </div>
            <div>
              <h2 className="section-heading">Most active companies (by applications received)</h2>
              <div className="card">
                <BarList
                  items={analytics.topCompaniesByApplications.map((c) => ({
                    label: c.companyName ?? 'Unnamed company',
                    value: c.count,
                  }))}
                />
              </div>
            </div>
          </div>

          <h2 className="section-heading">Export data (CSV)</h2>
          {exportError && <div className="banner banner-warning mt-4">{exportError}</div>}
          <div className="toolbar mt-4">
            <button type="button" className="btn btn-secondary" onClick={() => handleExport('users')}>
              Export users
            </button>
            <button type="button" className="btn btn-secondary" onClick={() => handleExport('companies')}>
              Export companies
            </button>
            <button type="button" className="btn btn-secondary" onClick={() => handleExport('internships')}>
              Export internships
            </button>
            <button type="button" className="btn btn-secondary" onClick={() => handleExport('applications')}>
              Export applications
            </button>
          </div>
        </>
      )}
    </div>
  )
}
