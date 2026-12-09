import { userEvent } from '@testing-library/react-native';
import { Slot } from 'expo-router';
import { renderRouter, screen, waitFor } from 'expo-router/testing-library';

import InternTabsLayout from '../_layout';
import InternHomeRoute from '../index';
import InternPlusStackLayout from '../plus/_layout';
import PlusHubRoute from '../plus/index';
import { useAuth } from '@/context/auth-context';
import { getInternApplications, getInternInternships, getInternProfileOrNull, getSubscriptionStatus } from '@/lib/api';

jest.mock('@/context/auth-context', () => ({
  useAuth: jest.fn(),
}));

// The real animated tab bar pulls in react-native-reanimated's native worklets, which have no
// jest mock wired up in this project (an unrelated, pre-existing gap) — stub it out so this
// test can exercise the real <Tabs>/<Tabs.Screen> registration (the thing actually under test)
// without needing reanimated to run in the test environment at all.
jest.mock('@/components/intern-liquid-tab-bar', () => ({
  InternLiquidTabBar: () => null,
}));

jest.mock('@/lib/api', () => {
  const actual = jest.requireActual('@/lib/api');
  return {
    ...actual,
    getInternInternships: jest.fn(),
    getInternApplications: jest.fn(),
    getInternProfileOrNull: jest.fn(),
    favoriteInternship: jest.fn(),
    unfavoriteInternship: jest.fn(),
    getSubscriptionStatus: jest.fn(),
  };
});

const mockUseAuth = useAuth as jest.Mock;
const mockGetInternInternships = getInternInternships as jest.Mock;
const mockGetInternApplications = getInternApplications as jest.Mock;
const mockGetInternProfileOrNull = getInternProfileOrNull as jest.Mock;
const mockGetSubscriptionStatus = getSubscriptionStatus as jest.Mock;

beforeEach(() => {
  jest.clearAllMocks();
  mockUseAuth.mockReturnValue({
    user: { userId: 'intern-1', email: 'intern@example.com', role: 'INTERN' },
    token: 'test-token',
    isAuthenticated: true,
    isInitializing: false,
    sessionExpired: false,
    signIn: jest.fn(),
    restoreSession: jest.fn(),
    signOut: jest.fn(),
    clearSessionExpired: jest.fn(),
  });
  mockGetInternInternships.mockResolvedValue([]);
  mockGetInternApplications.mockResolvedValue([]);
  mockGetInternProfileOrNull.mockResolvedValue(null);
  mockGetSubscriptionStatus.mockResolvedValue({ active: false, status: null, currentPeriodEnd: null, gracePeriodEnd: null });
});

/**
 * Regression test for the "PATH Plus card presses but never navigates" bug. Confirmed (via a
 * set of isolated probes, not just reasoning) that an undeclared screen under <Tabs> — one
 * with no matching <Tabs.Screen> at all — is not reliably reachable via router.push: no
 * crash, no error, the action just silently no-ops. Also confirmed options={{ href: null }}
 * is NOT the fix either — it suppresses <Link>'s href but ALSO blocks router.push/navigate
 * the same way. The actual fix is a plain, bare <Tabs.Screen name="plus" /> declaration.
 * Renders the REAL intern/_layout (so a regression in its Tabs.Screen declarations is caught
 * here), the real Home screen (the real card + onPress), and the real Plus hub screen (the
 * real destination) — stitched together as a self-contained router tree rooted where intern/
 * normally sits, so unrelated screens (company/, onboarding/, login/) never need to be pulled
 * in or mocked.
 */
test('tapping the PATH Plus card on Home navigates to the PATH Plus overview', async () => {
  const router = await renderRouter(
    {
      _layout: () => <Slot />,
      'intern/_layout': InternTabsLayout,
      'intern/index': InternHomeRoute,
      'intern/internships': () => null,
      'intern/favorites': () => null,
      'intern/applications': () => null,
      'intern/profile': () => null,
      'intern/plus/_layout': InternPlusStackLayout,
      'intern/plus/index': PlusHubRoute,
    },
    { initialUrl: '/intern' },
  );

  const user = userEvent.setup();
  const plusCard = await screen.findByLabelText('Open PATH Plus');
  await user.press(plusCard);

  await waitFor(() => expect(screen.getByText('Your career toolkit')).toBeOnTheScreen());
  expect(router.getPathname()).toBe('/intern/plus');
});
