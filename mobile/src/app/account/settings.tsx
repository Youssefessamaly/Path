import Constants from 'expo-constants';
import { useRouter } from 'expo-router';
import { SymbolView, type SymbolViewProps } from 'expo-symbols';
import * as Updates from 'expo-updates';
import { useRef, useState } from 'react';
import { ActivityIndicator, Linking, Pressable, ScrollView, StyleSheet, Text, View } from 'react-native';

import { AccountManagementActions } from '@/components/account-management-actions';
import { openLegalDocument } from '@/components/legal-agreement';
import { PathoraDetailHeader } from '@/components/pathora-detail-header';
import { PathoraSplitSafeArea } from '@/components/pathora-split-safe-area';
import { PathoraColors as C, PathoraFonts as F } from '@/constants/pathora-theme';
import { useAuth } from '@/context/auth-context';

const SUPPORT_EMAIL = 'path.app.support@gmail.com';

/**
 * Support/QA-facing build identity — never anything sensitive, just what support needs to
 * triage "which build/update is this user actually on": the installed native build's version,
 * and (when running on an OTA update rather than fresh off the App Store/TestFlight binary)
 * which channel and update it got. See mobile/docs/ota-updates.md for how this is verified
 * after a publish.
 */
function buildIdentityLabel(): string {
  const appVersion = Constants.expoConfig?.version ?? '1.0.1';
  if (Updates.isEmbeddedLaunch || !Updates.updateId) {
    return `PATH v${appVersion} · build`;
  }
  return `PATH v${appVersion} · ${Updates.channel ?? 'update'} · ${Updates.updateId.slice(0, 8)}`;
}

type RowProps = {
  title: string;
  subtitle?: string;
  icon: SymbolViewProps['name'];
  onPress: () => void;
};

function SettingsRow({ title, subtitle, icon, onPress }: RowProps) {
  return (
    <Pressable accessibilityRole="button" accessibilityLabel={title}
      onPress={onPress} style={({ pressed }) => [styles.row, pressed && styles.pressed]}>
      <View style={styles.iconTile}><SymbolView name={icon} size={19} tintColor={C.teal700} /></View>
      <View style={styles.rowCopy}>
        <Text style={styles.rowTitle}>{title}</Text>
        {subtitle ? <Text style={styles.secondary}>{subtitle}</Text> : null}
      </View>
      <SymbolView name={{ ios: 'chevron.right', android: 'chevron_right', web: 'chevron_right' }}
        size={16} tintColor={C.textSecondary} />
    </Pressable>
  );
}

/** Account management is shared by both roles, including unapproved companies. */
export default function AccountSettingsScreen() {
  const router = useRouter();
  const { user, signOut } = useAuth();
  const [signingOut, setSigningOut] = useState(false);
  const [supportError, setSupportError] = useState(false);
  const signingOutRef = useRef(false);
  const isCompany = user?.role === 'COMPANY';
  const canManageAccount = user?.role === 'INTERN' || isCompany;

  const goBack = () => {
    if (router.canGoBack()) router.back();
    else router.replace('/'); // Reuse existing role/approval-aware routing.
  };

  const logOut = async () => {
    if (signingOutRef.current) return;
    signingOutRef.current = true;
    setSigningOut(true);
    try {
      await signOut();
    } catch {
      // AuthProvider clears in-memory auth in its finally block even if storage fails.
      // Root protected routes will remove this screen when the session is cleared.
    }
  };

  const contactSupport = async () => {
    setSupportError(false);
    try {
      await Linking.openURL(`mailto:${SUPPORT_EMAIL}`);
    } catch {
      setSupportError(true);
    }
  };

  return (
    <PathoraSplitSafeArea>
      <PathoraDetailHeader standalone eyebrow="ACCOUNT SETTINGS" title="Settings"
        subtitle="Manage your PATH account" onBack={goBack} />
      <ScrollView style={styles.scroll} contentContainerStyle={styles.content}
        showsVerticalScrollIndicator={false}>
        <View style={styles.section}>
          <Text style={styles.sectionLabel}>ACCOUNT</Text>
          <View style={[styles.card, styles.accountCard]}>
            <View style={styles.iconTile}>
              <SymbolView name={{ ios: 'person.crop.circle', android: 'account_circle', web: 'account_circle' }}
                size={22} tintColor={C.teal700} />
            </View>
            <View style={styles.rowCopy}>
              <Text style={styles.rowTitle}>{isCompany ? 'Company account' : user?.role === 'INTERN' ? 'Student account' : 'Account'}</Text>
              <Text style={styles.secondary} selectable>{user?.email ?? 'Signed-in account'}</Text>
            </View>
          </View>
        </View>
        <View style={styles.section}>
          <Text style={styles.sectionLabel}>SUPPORT & LEGAL</Text>
          <View style={styles.card}>
            <SettingsRow title="Help & support" subtitle={SUPPORT_EMAIL}
              icon={{ ios: 'questionmark.circle', android: 'help_outline', web: 'help_outline' }}
              onPress={() => void contactSupport()} />
            {supportError ? <Text style={styles.supportNotice} selectable accessibilityRole="alert">
              No email app could be opened. Contact us at {SUPPORT_EMAIL}.
            </Text> : null}
            <View style={styles.divider} />
            <SettingsRow title="Blocked accounts and hidden content"
              icon={{ ios: 'hand.raised', android: 'block', web: 'block' }}
              onPress={() => router.push('/account/blocked')} />
            <View style={styles.divider} />
            <SettingsRow title="Privacy policy"
              icon={{ ios: 'shield', android: 'shield', web: 'shield' }}
              onPress={() => void openLegalDocument('privacy')} />
            <View style={styles.divider} />
            <SettingsRow title="Terms of service"
              icon={{ ios: 'doc.text', android: 'description', web: 'description' }}
              onPress={() => void openLegalDocument('terms')} />
          </View>
        </View>
        {canManageAccount ? (
          <View style={styles.section}>
            <Text style={styles.sectionLabel}>ACCOUNT MANAGEMENT</Text>
            <View style={styles.card}>
              {signingOut ? (
                <View style={styles.signingOut}><ActivityIndicator color={C.teal700} />
                  <Text style={styles.secondary}>Signing out…</Text></View>
              ) : (
                <AccountManagementActions accountType={isCompany ? 'company' : 'student'}
                  onLogOut={() => void logOut()}
                  onDelete={() => router.push('/account/delete')} />
              )}
            </View>
          </View>
        ) : null}
        <Text style={styles.footer} selectable>{buildIdentityLabel()}</Text>
      </ScrollView>
    </PathoraSplitSafeArea>
  );
}

const styles = StyleSheet.create({
  scroll: { flex: 1, backgroundColor: C.paper },
  content: { flexGrow: 1, paddingHorizontal: 24, paddingTop: 24, paddingBottom: 32, gap: 24 },
  section: { gap: 10 },
  sectionLabel: { fontFamily: F.en.bold, fontSize: 11, letterSpacing: 1, color: C.textSecondary },
  card: { backgroundColor: C.surface, borderColor: C.border, borderWidth: 1,
    borderRadius: 20, paddingHorizontal: 16, paddingVertical: 8 },
  accountCard: { flexDirection: 'row', alignItems: 'center', gap: 12, paddingVertical: 16 },
  row: { flexDirection: 'row', alignItems: 'center', gap: 12, minHeight: 58, paddingVertical: 9 },
  rowCopy: { flex: 1, minWidth: 0, gap: 4 },
  rowTitle: { fontFamily: F.en.bold, color: C.ink900, fontSize: 14 },
  secondary: { fontFamily: F.en.medium, color: C.textSecondary, fontSize: 12, lineHeight: 18 },
  iconTile: { width: 40, height: 40, borderRadius: 12, backgroundColor: C.teal100,
    alignItems: 'center', justifyContent: 'center' },
  divider: { height: 1, backgroundColor: C.border, marginLeft: 52, marginVertical: 3 },
  pressed: { opacity: 0.72 },
  supportNotice: { fontFamily: F.en.medium, color: C.textSecondary, fontSize: 12, lineHeight: 18, paddingBottom: 10 },
  signingOut: { flexDirection: 'row', alignItems: 'center', justifyContent: 'center', gap: 10, minHeight: 58 },
  footer: { fontFamily: F.en.bold, fontSize: 12, letterSpacing: 2, color: C.textTertiary, textAlign: 'center' },
});
