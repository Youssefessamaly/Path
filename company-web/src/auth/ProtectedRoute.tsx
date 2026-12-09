import type { ReactNode } from 'react'
import { Navigate, useLocation } from 'react-router-dom'
import { useAuth } from './useAuth'

export function ProtectedRoute({ children }: { children: ReactNode }) {
  const { isAuthenticated, isInitializing } = useAuth()
  const location = useLocation()

  if (isInitializing) {
    return null
  }

  if (!isAuthenticated) {
    // Hand LoginPage the URL that was actually requested (a deep link, a bookmark, a
    // stale tab) so a successful sign-in can land there instead of unconditionally on
    // /dashboard.
    return <Navigate to="/login" state={{ from: location }} replace />
  }

  return <>{children}</>
}
