import { useAuthStore } from '@/store/authStore';

import { createRequest } from './httpClient';
import { tokenStore } from './tokenStore';

export const BASE_URL = process.env.EXPO_PUBLIC_API_URL || "https://codefest-backend-production.up.railway.app";

export const request = createRequest({
  fetch: (input, init) => fetch(input, init),
  store: tokenStore,
  baseUrl: BASE_URL,
  onSessionExpired: () => useAuthStore.getState().logout(),
});
