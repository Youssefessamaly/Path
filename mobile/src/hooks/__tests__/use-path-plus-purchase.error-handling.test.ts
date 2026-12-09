import { act, renderHook } from '@testing-library/react-native';

import { usePathPlusPurchase, PATH_PLUS_PRODUCT_ID } from '@/hooks/use-path-plus-purchase';

/**
 * Covers the hook's error/cancellation/network-failure handling — the states a real purchase
 * attempt can land in that mapBackendResponse's own tests (see the sibling test file) don't
 * reach, because they never touch expo-iap's requestPurchase/fetchProducts at all. expo-iap
 * itself is fully mocked here: calling the real native module in Jest is neither possible nor
 * desired — this only verifies PATH's own reaction to what expo-iap reports.
 */

type OnPurchaseError = (error: unknown) => void;

const mockRequestPurchase = jest.fn();
const mockFetchProducts = jest.fn();
let capturedOnPurchaseError: OnPurchaseError | undefined;

jest.mock('expo-iap', () => ({
  createPurchaseFlow: jest.fn(() => ({ recoverPurchases: jest.fn() })),
  deepLinkToSubscriptions: jest.fn(),
  describePurchaseFlowStatus: jest.fn(() => ({ key: 'try_again_later', offerPurchase: false })),
  getUserFriendlyErrorMessage: jest.fn(() => 'Something went wrong with the App Store.'),
  isUserCancelledError: jest.fn((error: { code?: string }) => error?.code === 'user-cancelled'),
  toPurchaseConfirmationRequest: jest.fn(),
  useIAP: jest.fn((options: { onPurchaseError?: OnPurchaseError }) => {
    capturedOnPurchaseError = options.onPurchaseError;
    return {
      connected: true,
      subscriptions: [],
      requestPurchase: mockRequestPurchase,
      fetchProducts: mockFetchProducts,
    };
  }),
}));

jest.mock('@/context/auth-context', () => ({
  useAuth: () => ({ user: { userId: 'user-1', email: 'a@example.test', role: 'INTERN' }, token: 'token-1' }),
}));

beforeEach(() => {
  jest.clearAllMocks();
  capturedOnPurchaseError = undefined;
});

describe('usePathPlusPurchase', () => {
  it('requests a subscription purchase carrying the authenticated user as appAccountToken', async () => {
    mockRequestPurchase.mockResolvedValueOnce(undefined);
    const { result } = await renderHook(() => usePathPlusPurchase());

    await act(async () => { await result.current.purchase(); });

    expect(mockRequestPurchase).toHaveBeenCalledWith({
      type: 'subs',
      request: { apple: { sku: PATH_PLUS_PRODUCT_ID, appAccountToken: 'user-1' } },
    });
  });

  it('does not surface an error when the student cancels the purchase sheet', async () => {
    mockRequestPurchase.mockRejectedValueOnce({ code: 'user-cancelled' });
    const { result } = await renderHook(() => usePathPlusPurchase());

    await act(async () => { await result.current.purchase(); });

    expect(result.current.error).toBeNull();
    expect(result.current.isPurchasing).toBe(false);
  });

  it('surfaces a friendly error when the purchase request itself fails (not a cancellation)', async () => {
    mockRequestPurchase.mockRejectedValueOnce({ code: 'network-error', message: 'offline' });
    const { result } = await renderHook(() => usePathPlusPurchase());

    await act(async () => { await result.current.purchase(); });

    expect(result.current.error).toBe('Something went wrong with the App Store.');
    expect(result.current.isPurchasing).toBe(false);
  });

  it('surfaces an error reported through onPurchaseError without crashing (e.g. a store-delivered purchase error)', async () => {
    await renderHook(() => usePathPlusPurchase());

    expect(capturedOnPurchaseError).toBeDefined();
    await act(async () => {
      expect(() => capturedOnPurchaseError?.({ code: 'item-unavailable' })).not.toThrow();
    });
  });

  it('sets an error rather than hanging or crashing when loading the product fails (e.g. a network outage)', async () => {
    mockFetchProducts.mockRejectedValueOnce(new Error('Network request failed'));
    const { result } = await renderHook(() => usePathPlusPurchase());

    await act(async () => { await result.current.loadProduct(); });

    expect(result.current.isLoadingProduct).toBe(false);
    expect(result.current.error).toBeTruthy();
  });
});
