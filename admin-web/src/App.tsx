import { Navigate, Route, Routes } from 'react-router-dom'
import { AdminShell } from './components/AdminShell'
import { AuthProvider } from './auth/AuthContext'
import { ProtectedRoute } from './auth/ProtectedRoute'
import { AnalyticsPage } from './pages/AnalyticsPage'
import { ApplicationDetailPage } from './pages/ApplicationDetailPage'
import { ApplicationsPage } from './pages/ApplicationsPage'
import { AuditLogPage } from './pages/AuditLogPage'
import { CompaniesPage } from './pages/CompaniesPage'
import { CompanyDetailPage } from './pages/CompanyDetailPage'
import { CompanyRequestDetailPage } from './pages/CompanyRequestDetailPage'
import { CompanyRequestsPage } from './pages/CompanyRequestsPage'
import { InternshipDetailPage } from './pages/InternshipDetailPage'
import { InternshipsPage } from './pages/InternshipsPage'
import { LoginPage } from './pages/LoginPage'
import { ContentModerationPage } from './pages/ContentModerationPage'
import { ModerationPage } from './pages/ModerationPage'
import { OverviewPage } from './pages/OverviewPage'
import { PathConnectReportsPage } from './pages/PathConnectReportsPage'
import { SettingsPage } from './pages/SettingsPage'
import { UserDetailPage } from './pages/UserDetailPage'
import { UsersPage } from './pages/UsersPage'

/**
 * Route map:
 *   /login                         public
 *   /overview                      protected — platform dashboard
 *   /users, /users/:id             protected — full user roster + detail
 *   /companies, /companies/:id     protected — full company roster + detail (suspend/reactivate)
 *   /internships, /internships/:id protected — full internship roster + detail (close)
 *   /applications, /applications/:id protected — read-only application visibility
 *   /requests, /requests/:id       protected — the PENDING company-request review queue (unchanged)
 *   /analytics                     protected — platform analytics + CSV export
 *   /moderation                    protected — admin-raised moderation flags
 *   /content-moderation            protected — end-user-submitted reports on listings/accounts
 *   /path-connect-reports          protected — real end-user reports on PATH Connect representatives
 *   /audit-log                     protected — sensitive admin action history
 *   /settings                      protected — admin profile, logout, read-only platform config
 * Anything else redirects to /overview, which itself redirects an unauthenticated visitor to
 * /login (see ProtectedRoute). There is no admin registration route — see PART 7/20.
 */
function App() {
  return (
    <AuthProvider>
      <Routes>
        <Route path="/login" element={<LoginPage />} />

        <Route
          element={
            <ProtectedRoute>
              <AdminShell />
            </ProtectedRoute>
          }
        >
          <Route path="/overview" element={<OverviewPage />} />
          <Route path="/users" element={<UsersPage />} />
          <Route path="/users/:userId" element={<UserDetailPage />} />
          <Route path="/companies" element={<CompaniesPage />} />
          <Route path="/companies/:companyId" element={<CompanyDetailPage />} />
          <Route path="/internships" element={<InternshipsPage />} />
          <Route path="/internships/:internshipId" element={<InternshipDetailPage />} />
          <Route path="/applications" element={<ApplicationsPage />} />
          <Route path="/applications/:applicationId" element={<ApplicationDetailPage />} />
          <Route path="/requests" element={<CompanyRequestsPage />} />
          <Route path="/moderation" element={<ModerationPage />} />
          <Route path="/content-moderation" element={<ContentModerationPage />} />
          <Route path="/requests/:companyId" element={<CompanyRequestDetailPage />} />
          <Route path="/analytics" element={<AnalyticsPage />} />
          <Route path="/path-connect-reports" element={<PathConnectReportsPage />} />
          <Route path="/audit-log" element={<AuditLogPage />} />
          <Route path="/settings" element={<SettingsPage />} />
        </Route>

        <Route path="/" element={<Navigate to="/overview" replace />} />
        <Route path="*" element={<Navigate to="/overview" replace />} />
      </Routes>
    </AuthProvider>
  )
}

export default App
