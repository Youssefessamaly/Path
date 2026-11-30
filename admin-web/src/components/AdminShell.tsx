import { NavLink, Outlet, useNavigate } from 'react-router-dom'
import { useAuth } from '../auth/useAuth'

/**
 * The internal admin chrome: dark teal header with branding, navigation, the current admin's
 * email, and logout. Grown past the original single-page MVP (PART 13/20) to cover the broader
 * admin portal build-out — see each page under src/pages for what each link leads to.
 */
export function AdminShell() {
  const { admin, logout } = useAuth()
  const navigate = useNavigate()

  const handleLogout = () => {
    logout()
    navigate('/login', { replace: true })
  }

  return (
    <div className="admin-shell">
      <header className="admin-header">
        <div className="admin-header-brand">
          <strong>PATHORA</strong>
          <span>Admin Portal</span>
        </div>

        <nav className="admin-nav">
          <NavLink to="/overview" className={({ isActive }) => `admin-nav-link${isActive ? ' active' : ''}`}>
            Overview
          </NavLink>
          <NavLink to="/users" className={({ isActive }) => `admin-nav-link${isActive ? ' active' : ''}`}>
            Users
          </NavLink>
          <NavLink to="/companies" className={({ isActive }) => `admin-nav-link${isActive ? ' active' : ''}`}>
            Companies
          </NavLink>
          <NavLink
            to="/requests"
            className={({ isActive }) => `admin-nav-link${isActive ? ' active' : ''}`}
          >
            Pending Requests
          </NavLink>
          <NavLink to="/audit-log" className={({ isActive }) => `admin-nav-link${isActive ? ' active' : ''}`}>
            Audit Log
          </NavLink>
        </nav>

        <div className="admin-header-account">
          {admin && <span className="admin-header-email">{admin.email}</span>}
          <button type="button" className="btn btn-secondary" onClick={handleLogout}>
            Log out
          </button>
        </div>
      </header>

      <main className="admin-main">
        <Outlet />
      </main>
    </div>
  )
}
