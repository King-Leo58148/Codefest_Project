import { Navigate, Outlet } from 'react-router-dom'
import { currentUser } from '../lib/session'

/** Signed-in users only; with roles, only those roles (BOTH counts as OWNER and INVESTOR). */
function ProtectedRoute({ children, roles }) {
  const user = currentUser()
  if (!localStorage.getItem('token') || !user) {
    return <Navigate to="/" replace />
  }
  if (roles) {
    const effective = user.role === 'BOTH' ? ['OWNER', 'INVESTOR', 'BOTH'] : [user.role]
    if (!roles.some((r) => effective.includes(r))) {
      return <Navigate to="/dashboard" replace />
    }
  }
  return children || <Outlet />
}

export default ProtectedRoute
