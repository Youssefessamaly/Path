import Constants from 'expo-constants';

/**
 * Running inside Expo Go SPECIFICALLY — not just "not a store build" — is what callers like
 * the PATH Plus paywall need to detect: native modules such as expo-iap's StoreKit binding
 * genuinely do not exist in Expo Go, so any code path that touches them must never run there.
 * A dev-client build (what native IAP actually needs to be tested on) must NOT be caught by
 * this check.
 *
 * Constants.appOwnership is deprecated in favor of Constants.executionEnvironment, but
 * executionEnvironment's StoreClient value covers BOTH Expo Go and a dev-client build — too
 * coarse for this specific distinction. appOwnership === 'expo' remains the only reliable
 * Expo-Go-only signal (a dev-client build reports appOwnership as null), so it is deliberately
 * still used here.
 */
export function isRunningInExpoGo(): boolean {
  return Constants.appOwnership === 'expo';
}
