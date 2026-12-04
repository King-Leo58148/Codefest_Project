import api from '../api'

const USER_KEY = 'user'

/** Saves the tokens from /auth/login, then loads who the user is from /auth/me. */
export async function startSession(loginData) {
  const token = loginData?.accessToken || loginData?.token
  if (!token) throw new Error('Login failed: the server returned no token')
  localStorage.setItem('token', token)
  if (loginData.refreshToken) localStorage.setItem('refreshToken', loginData.refreshToken)
  return refreshUser()
}

export async function refreshUser() {
  const { data } = await api.get('/auth/me')
  const user = {
    id: data.id,
    name: data.name,
    email: data.email,
    role: data.role,
    ghanaCardVerified: !!data.ghanaCardVerified,
    ghanaCardStatus: data.ghanaCardStatus || null,
    momoVerified: !!data.momoVerified,
    momoNumber: data.momoNumber || '',
    ghanaCardNumber: data.ghanaCardNumber || '',
  }
  localStorage.setItem(USER_KEY, JSON.stringify(user))
  return user
}

export function currentUser() {
  try {
    return JSON.parse(localStorage.getItem(USER_KEY) || 'null')
  } catch {
    return null
  }
}

export function endSession() {
  for (const key of ['token', 'refreshToken', USER_KEY, 'userRole', 'userName', 'userEmail']) {
    localStorage.removeItem(key)
  }
}

export const isAdmin = (role) => role === 'ADMIN'
export const isOwner = (role) => role === 'OWNER' || role === 'BOTH'
export const isInvestor = (role) => role === 'INVESTOR' || role === 'BOTH'

/** The message the backend sent, or a fallback. */
export function errorMessage(err, fallback) {
  return err?.response?.data?.error || err?.response?.data?.message || fallback
}
