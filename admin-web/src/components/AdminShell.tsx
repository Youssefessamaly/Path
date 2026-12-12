import { useState } from 'react'
import { NavLink, Outlet, useNavigate } from 'react-router-dom'
import { useAuth } from '../auth/useAuth'

const NAV_SECTIONS: { label: string; to: string }[][] = [
  [{ label: 'Overview', to: '/overview' }],
  [
    { label: 'Users', to: '/users' },
    { label: 'Companies', to: '/companies' },
    { label: 'Internships', to: '/internships' },
    { label: 'Applications', to: '/applications' },
    { label: 'Pending Requests', to: '/requests' },
  ],
  [
    { label: 'Reports & Moderation', to: '/moderation' },
    { label: 'Content Moderation', to: '/content-moderation' },
    { label: 'PATH Connect Reports', to: '/path-connect-reports' },
    { label: 'Analytics', to: '/analytics' },
    { label: 'Audit Log', to: '/audit-log' },
  ],
  [{ label: 'Settings', to: '/settings' }],
]

const SIDEBAR_COLLAPSED_KEY = 'pathora_admin_sidebar_collapsed'

/** The internal admin chrome: a collapsible sidebar (grouped nav, PATH branding, admin email +
 *  logout) plus a slim top bar. Grown past the original single-page MVP (PART 13/20) to cover
 *  the full admin portal build-out — see each page under src/pages for what each link leads
 *  to. The collapsed/expanded preference is a per-browser convenience (localStorage), not
 *  state that needs to sync anywhere. */
export function AdminShell() {
  const { admin, logout } = useAuth()
  const navigate = useNavigate()

  const [collapsed, setCollapsed] = useState(() => {
    try {
      return localStorage.getItem(SIDEBAR_COLLAPSED_KEY) === 'true'
    } catch {
      return false
    }
  })

  const toggleCollapsed = () => {
    setCollapsed((prev) => {
      const next = !prev
      try {
        localStorage.setItem(SIDEBAR_COLLAPSED_KEY, String(next))
      } catch {
        // Per-browser convenience only — never block on storage being unavailable.
      }
      return next
    })
  }

  const handleLogout = () => {
    logout()
    navigate('/login', { replace: true })
  }

  return (
    <div className={`admin-shell${collapsed ? ' sidebar-collapsed' : ''}`}>
      <aside className="admin-sidebar">
        <div className="admin-sidebar-top">
          <button
            type="button"
            className="admin-sidebar-brand"
            onClick={toggleCollapsed}
            aria-label={collapsed ? 'Expand sidebar' : 'Collapse sidebar'}
            title={collapsed ? 'Expand sidebar' : 'Collapse sidebar'}
          >
            <span className="admin-sidebar-mark">P</span>
            <span className="admin-sidebar-brand-text">
              <strong>PATH</strong>
              <span>Admin Portal</span>
            </span>
          </button>
        </div>

        <nav className="admin-sidebar-nav">
          {NAV_SECTIONS.map((section, index) => (
            <div className="admin-sidebar-section" key={index}>
              {section.map((item) => (
                <NavLink
                  key={item.to}
                  to={item.to}
                  className={({ isActive }) => `admin-sidebar-link${isActive ? ' active' : ''}`}
                  title={item.label}
                >
                  {item.label}
                </NavLink>
              ))}
            </div>
          ))}
        </nav>

        <div className="admin-sidebar-account">
          {admin && <span className="admin-sidebar-email" title={admin.email}>{admin.email}</span>}
          <button
            type="button"
            className="btn btn-secondary btn-block"
            onClick={handleLogout}
            title="Log out"
          >
            {collapsed ? '⏻' : 'Log out'}
          </button>
        </div>
      </aside>

      <div className="admin-content">
        <main className="admin-main">
          <Outlet />
        </main>
      </div>
    </div>
  )
}
