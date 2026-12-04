import AsyncStorage from '@react-native-async-storage/async-storage';
import * as SecureStore from 'expo-secure-store';
import { Platform } from 'react-native';

import type { TokenKey, TokenStore } from './httpClient';

const secure = Platform.OS !== 'web';

/**
 * Tokens live in the device keychain/keystore. The web build has no secure storage and
 * falls back to AsyncStorage. Tokens saved by older versions are moved on first read.
 */
export const tokenStore: TokenStore = {
  async get(key: TokenKey) {
    if (!secure) {
      return AsyncStorage.getItem(key);
    }
    const value = await SecureStore.getItemAsync(key);
    if (value != null) {
      return value;
    }
    const legacy = await AsyncStorage.getItem(key);
    if (legacy != null) {
      await SecureStore.setItemAsync(key, legacy);
      await AsyncStorage.removeItem(key);
    }
    return legacy;
  },
  async set(key: TokenKey, value: string) {
    if (secure) {
      await SecureStore.setItemAsync(key, value);
    } else {
      await AsyncStorage.setItem(key, value);
    }
  },
  async remove(key: TokenKey) {
    await AsyncStorage.removeItem(key);
    if (secure) {
      await SecureStore.deleteItemAsync(key);
    }
  },
};
