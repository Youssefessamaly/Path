import { Navigate, Route, Routes } from 'react-router-dom'
import { AdminShell } from './components/AdminShell'
import { AuthProvider } from './auth/AuthContext'
import { ProtectedRoute } from './auth/ProtectedRoute'
import { AuditLogPage } from './pages/AuditLogPage'
import { CompaniesPage } from './pages/CompaniesPage'
import { CompanyDetailPage } from './pages/CompanyDetailPage'
import { CompanyRequestDetailPage } from './pages/CompanyRequestDetailPage'
import { CompanyRequestsPage } from './pages/CompanyRequestsPage'
import { LoginPage } from './pages/LoginPage'
import { OverviewPage } from './pages/OverviewPage'
import { UserDetailPage } from './pages/UserDetailPage'
import { UsersPage } from './pages/UsersPage'

/**
 * Route map:
 *   /login                     public
 *   /overview                  protected — platform dashboard
 *   /users, /users/:userId     protected — full user roster + detail
 *   /companies, /companies/:id protected — full company roster + detail (suspend/reactivate)
 *   /requests, /requests/:id   protected — the PENDING company-request review queue (unchanged)
 *   /audit-log                 protected — sensitive admin action history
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
          <Route path="/requests" element={<CompanyRequestsPage />} />
          <Route path="/requests/:companyId" element={<CompanyRequestDetailPage />} />
          <Route path="/audit-log" element={<AuditLogPage />} />
        </Route>

        <Route path="/" element={<Navigate to="/overview" replace />} />
        <Route path="*" element={<Navigate to="/overview" replace />} />
      </Routes>
    </AuthProvider>
  )
}

export default App
