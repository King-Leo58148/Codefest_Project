import axios from 'axios';
import BASE_URL from './config';

const api = axios.create({
  baseURL: BASE_URL,
});

api.interceptors.request.use((config) => {
  const token = localStorage.getItem('token');
  if (token) {
    config.headers.Authorization = `Bearer ${token}`;
  }
  return config;
});

let refreshing = null;

/** Renews an expired access token once, however many requests failed together. */
function refreshToken() {
  if (!refreshing) {
    const refreshToken = localStorage.getItem('refreshToken');
    refreshing = (refreshToken
      ? axios.post(`${BASE_URL}/auth/refresh`, { refreshToken }).then(({ data }) => {
          localStorage.setItem('token', data.accessToken || data.token);
          if (data.refreshToken) localStorage.setItem('refreshToken', data.refreshToken);
          return true;
        })
      : Promise.resolve(false)
    )
      .catch(() => false)
      .finally(() => {
        refreshing = null;
      });
  }
  return refreshing;
}

api.interceptors.response.use(
  (response) => response,
  async (error) => {
    const original = error.config;
    const isAuthCall = original?.url?.startsWith('/auth/login') || original?.url?.startsWith('/auth/refresh');
    // 403 means "not allowed", not "logged out": only 401 ends the session.
    if (error.response?.status === 401 && original && !original._retried && !isAuthCall) {
      original._retried = true;
      if (await refreshToken()) {
        return api(original);
      }
      for (const key of ['token', 'refreshToken', 'user']) localStorage.removeItem(key);
      if (window.location.pathname !== '/') {
        window.location.href = '/';
      }
    }
    return Promise.reject(error);
  }
);

export default api;
