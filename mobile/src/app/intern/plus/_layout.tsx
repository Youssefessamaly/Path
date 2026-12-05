import { Stack } from 'expo-router';

/**
 * Groups every PATH Plus screen (hub, paywall, PATH Connect, CV intelligence, internship fit,
 * roadmap) into one nested stack pushed from outside the main tab bar — same "stack inside a
 * tab" pattern as internships/_layout.tsx and applications/_layout.tsx. Not declared in
 * intern/_layout.tsx's <Tabs.Screen> list, so it never gets its own bottom-tab button (see
 * InternLiquidTabBar's TAB_DEFINITIONS filter, which also hides the tab bar entirely while a
 * screen in here is focused — the same treatment cv-preview.tsx already gets).
 */
export default function InternPlusStackLayout() {
  return <Stack screenOptions={{ headerShown: false }} />;
}
