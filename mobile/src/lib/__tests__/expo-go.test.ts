import Constants from 'expo-constants';

import { isRunningInExpoGo } from '@/lib/expo-go';

/**
 * Covers the one check the PATH Plus paywall relies on to never call the native-IAP-dependent
 * hook inside Expo Go (see paywall.tsx) — a false negative here would mean a real crash on a
 * real device; a false positive would mean native IAP silently never runs on a dev-client
 * build either. Mocks expo-constants directly rather than relying on the real Jest/Expo Go
 * environment, so this test is explicit about exactly which Constants.appOwnership values mean
 * what.
 */
jest.mock('expo-constants', () => ({
  default: { appOwnership: null },
}));

describe('isRunningInExpoGo', () => {
  afterEach(() => {
    (Constants as { appOwnership: string | null }).appOwnership = null;
  });

  it('returns true when appOwnership is "expo" (Expo Go)', () => {
    (Constants as { appOwnership: string | null }).appOwnership = 'expo';
    expect(isRunningInExpoGo()).toBe(true);
  });

  it('returns false when appOwnership is null (a dev-client build — must still run native IAP)', () => {
    (Constants as { appOwnership: string | null }).appOwnership = null;
    expect(isRunningInExpoGo()).toBe(false);
  });

  it('returns false for any other appOwnership value (e.g. a standalone/production build)', () => {
    (Constants as { appOwnership: string | null }).appOwnership = 'standalone';
    expect(isRunningInExpoGo()).toBe(false);
  });
});
