import { useCallback, useMemo, useState } from 'react';
import {
  createPurchaseFlow,
  deepLinkToSubscriptions,
  describePurchaseFlowStatus,
  getUserFriendlyErrorMessage,
  isUserCancelledError,
  toPurchaseConfirmationRequest,
  useIAP,
  type ProductSubscription,
  type PurchaseConfirmation,
  type PurchaseFlowGuidance,
} from 'expo-iap';

import { useAuth } from '@/context/auth-context';
import { confirmApplePurchase, type ApplePurchaseConfirmationResponse } from '@/lib/api';

/**
 * Must exactly match the auto-renewable subscription product id created in App Store Connect
 * for PATH Plus (monthly). This is a placeholder until that product exists — see the IAP setup
 * steps communicated separately. Changing this value never requires a code change elsewhere;
 * every price/term shown to the student always comes from the store via fetchProducts, never
 * hardcoded here.
 */
export const PATH_PLUS_PRODUCT_ID = 'com.path.plus.monthly';

/** getUserFriendlyErrorMessage expects a string or {code?, message?} — narrows an unknown
 *  catch-clause error into that shape without an unsound `as` cast. */
function describeUnknownError(error: unknown): string {
  if (typeof error === 'string') {
    return getUserFriendlyErrorMessage(error);
  }
  if (error && typeof error === 'object' && ('code' in error || 'message' in error)) {
    return getUserFriendlyErrorMessage(error as { code?: string; message?: string });
  }
  return 'Something went wrong. Please try again.';
}

/** Maps our backend's ApplePurchaseConfirmationResponse onto expo-iap's own PurchaseConfirmation
 *  union, which createPurchaseFlow uses to decide whether to grant + finish the transaction.
 *  Exported for direct unit testing — this is the one piece of client logic where a mistake
 *  would mean granting (or denying) PATH Plus access incorrectly. */
export function mapBackendResponse(response: ApplePurchaseConfirmationResponse): PurchaseConfirmation {
  if (response.outcome === 'OWNERSHIP_CONFLICT') {
    // alreadyGranted: true tells the flow this purchase is real (so it's safe to finish and
    // stop StoreKit from redelivering it forever) even though access was not granted to this
    // account — our backend never reassigns a transaction's ownership automatically.
    return { status: 'ownership_conflict', alreadyGranted: true };
  }
  if (response.entitlement?.active) {
    return { status: 'entitled', alreadyGranted: false };
  }
  // Verified and unambiguously this account's own, but not currently active (e.g. a replay of
  // an already-revoked transaction) — nothing to grant, and nothing to offer re-buying either.
  return { status: 'invalid', reason: response.message ?? undefined };
}

export type PathPlusPurchaseState = {
  /** False only while the store connection is still being established. */
  connected: boolean;
  /** Null until fetchProducts resolves — never show a price before this. */
  product: ProductSubscription | null;
  isLoadingProduct: boolean;
  isPurchasing: boolean;
  isRestoring: boolean;
  /** Set after every purchase/restore attempt (success or failure) — see
   *  describePurchaseFlowStatus. Null means nothing to show. */
  guidance: PurchaseFlowGuidance | null;
  /** A plain-language error from a request that failed before even reaching the purchase flow
   *  (e.g. the user cancelled, or the store connection itself failed). */
  error: string | null;
  loadProduct: () => Promise<void>;
  purchase: () => Promise<void>;
  restore: () => Promise<void>;
  manageSubscription: () => Promise<void>;
  clearGuidance: () => void;
};

/**
 * Wires PATH Plus's real Apple purchase flow: expo-iap's `useIAP` + `createPurchaseFlow`,
 * confirming every purchase against our own backend (ApplePurchaseConfirmationService) which
 * remains the sole source of truth for entitlement — this hook never grants access itself, it
 * only reports what the backend decided.
 *
 * MUST NOT be called from any component that can render inside Expo Go — the native module
 * this hook depends on does not exist there. Callers choose between this hook's component and
 * an Expo-Go-safe placeholder at the parent level (see paywall.tsx), never by conditionally
 * calling this hook itself.
 */
export function usePathPlusPurchase(): PathPlusPurchaseState {
  const { user, token } = useAuth();
  const [guidance, setGuidance] = useState<PurchaseFlowGuidance | null>(null);
  const [error, setError] = useState<string | null>(null);
  const [isPurchasing, setIsPurchasing] = useState(false);
  const [isRestoring, setIsRestoring] = useState(false);
  const [isLoadingProduct, setIsLoadingProduct] = useState(false);

  const purchaseFlow = useMemo(
    () =>
      createPurchaseFlow({
        confirmWithBackend: async (purchase) => {
          if (!token) {
            return { status: 'invalid', reason: 'Signed out' };
          }
          const request = toPurchaseConfirmationRequest(purchase);
          const response = await confirmApplePurchase(token, request.purchaseToken);
          return mapBackendResponse(response);
        },
        // PATH Plus is an auto-renewable subscription, never a consumable.
        isConsumable: () => false,
      }),
    [token],
  );

  const iap = useIAP({
    purchaseFlow,
    onPurchaseFlowOutcome: (outcome) => {
      setGuidance(describePurchaseFlowStatus(outcome.status));
    },
    onPurchaseError: (purchaseError) => {
      if (isUserCancelledError(purchaseError)) {
        // Silently dismiss — the student simply closed the purchase sheet, not a failure.
        return;
      }
      setError(getUserFriendlyErrorMessage(purchaseError));
    },
  });

  const loadProduct = useCallback(async () => {
    setIsLoadingProduct(true);
    setError(null);
    try {
      await iap.fetchProducts({ skus: [PATH_PLUS_PRODUCT_ID], type: 'subs' });
    } catch (fetchError) {
      setError(describeUnknownError(fetchError));
    } finally {
      setIsLoadingProduct(false);
    }
  }, [iap]);

  const purchase = useCallback(async () => {
    if (!user || isPurchasing) {
      return;
    }
    setError(null);
    setGuidance(null);
    setIsPurchasing(true);
    try {
      await iap.requestPurchase({
        type: 'subs',
        request: {
          apple: {
            sku: PATH_PLUS_PRODUCT_ID,
            // Carries our own user id through StoreKit so the signed transaction this purchase
            // produces can be attributed back to this exact account server-side — see
            // ApplePurchaseConfirmationService. Never trust this token's presence alone without
            // the server-side verification that already happens there.
            appAccountToken: user.userId,
          },
        },
      });
    } catch (purchaseError) {
      if (!isUserCancelledError(purchaseError)) {
        setError(describeUnknownError(purchaseError));
      }
    } finally {
      setIsPurchasing(false);
    }
  }, [iap, isPurchasing, user]);

  const restore = useCallback(async () => {
    if (isRestoring) {
      return;
    }
    setError(null);
    setGuidance(null);
    setIsRestoring(true);
    try {
      const outcomes = await purchaseFlow.recoverPurchases({ includeFinished: true });
      const latest = outcomes.at(-1);
      if (latest) {
        setGuidance(describePurchaseFlowStatus(latest.status));
      } else {
        setGuidance({ key: 'try_again_later', offerPurchase: false });
      }
    } catch (restoreError) {
      setError(describeUnknownError(restoreError));
    } finally {
      setIsRestoring(false);
    }
  }, [isRestoring, purchaseFlow]);

  const manageSubscription = useCallback(async () => {
    try {
      await deepLinkToSubscriptions({});
    } catch {
      // Nothing sensible to show the student if the OS can't open its own subscription
      // management screen — this is Apple's own UI, outside anything we control.
    }
  }, []);

  const clearGuidance = useCallback(() => {
    setGuidance(null);
    setError(null);
  }, []);

  const product = iap.subscriptions.find((subscription) => subscription.id === PATH_PLUS_PRODUCT_ID) ?? null;

  return {
    connected: iap.connected,
    product,
    isLoadingProduct,
    isPurchasing,
    isRestoring,
    guidance,
    error,
    loadProduct,
    purchase,
    restore,
    manageSubscription,
    clearGuidance,
  };
}
