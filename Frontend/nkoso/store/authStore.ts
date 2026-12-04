import { create } from 'zustand';
import AsyncStorage from '@react-native-async-storage/async-storage';
import { User } from '@/types';
import { tokenStore } from '@/services/tokenStore';

interface AuthState {
  user: User | null;
  token: string | null;
  isLoading: boolean;
  setUser: (user: User | null) => void;
  setToken: (token: string | null) => void;
  logout: () => Promise<void>;
  loadStoredAuth: () => Promise<void>;
}

export const useAuthStore = create<AuthState>((set) => ({
  user: null,
  token: null,
  isLoading: true,

  setUser: (user) => {
    set({ user });
    if (user) {
      AsyncStorage.setItem('user', JSON.stringify(user));
    } else {
      AsyncStorage.removeItem('user');
    }
  },

  setToken: (token) => {
    set({ token });
    if (token) {
      tokenStore.set('token', token);
    } else {
      tokenStore.remove('token');
    }
  },

  logout: async () => {
    await Promise.all([
      AsyncStorage.removeItem('user'),
      tokenStore.remove('token'),
      tokenStore.remove('refreshToken'),
      tokenStore.remove('tokenExpiresIn'),
    ]);
    set({ user: null, token: null });
  },

  loadStoredAuth: async () => {
    try {
      const [userStr, token] = await Promise.all([
        AsyncStorage.getItem('user'),
        tokenStore.get('token'),
      ]);
      const user = userStr ? JSON.parse(userStr) : null;
      set({ user, token: token ?? null, isLoading: false });
    } catch {
      set({ isLoading: false });
    }
  },
}));
