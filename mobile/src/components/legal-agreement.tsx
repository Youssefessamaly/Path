import { Alert, Linking, StyleSheet, Text, View } from 'react-native';
import * as WebBrowser from 'expo-web-browser';

import { PathoraCheckbox } from '@/components/pathora-checkbox';
import { PathoraColors, PathoraFonts, PathoraSpacing } from '@/constants/pathora-theme';

type LegalAgreementProps = {
  checked: boolean;
  onToggle: () => void;
};

type LegalDocumentId = 'terms' | 'privacy';

const documentFiles: Record<LegalDocumentId, string> = {
  terms: 'terms.html',
  privacy: 'privacy.html',
};

// Keep the published website as the source of truth for legal documents.
// Expo builds can override this default through EXPO_PUBLIC_LEGAL_BASE_URL.
const DEFAULT_LEGAL_BASE_URL = 'https://path-legal.pages.dev';
const configuredLegalUrl = process.env.EXPO_PUBLIC_LEGAL_BASE_URL?.trim();
const legalBaseUrl = (configuredLegalUrl || DEFAULT_LEGAL_BASE_URL).replace(/\/+$/, '');

function getDocumentUrl(id: LegalDocumentId): string | null {
  // A simple HTTPS base URL is sufficient here. Avoid reading optional URL
  // properties that may behave differently across native JavaScript runtimes.
  if (!/^https:\/\/[a-z0-9]+(?:[.-][a-z0-9]+)*(?::[0-9]+)?(?:\/[a-z0-9._~%/-]*)?$/i.test(legalBaseUrl)) {
    return null;
  }
  return `${legalBaseUrl}/${documentFiles[id]}`;
}

export async function openLegalDocument(id: LegalDocumentId): Promise<void> {
  const url = getDocumentUrl(id);

  if (!url) {
    Alert.alert(
      'Legal document unavailable',
      'The legal website is not configured correctly. Please contact path.app.support@gmail.com for assistance.',
    );
    return;
  }

  try {
    await WebBrowser.openBrowserAsync(url, { dismissButtonStyle: 'done' });
    return;
  } catch {
    // If the in-app browser cannot launch, try the device's default browser.
  }

  try {
    await Linking.openURL(url);
  } catch {
    Alert.alert(
      'Unable to open legal document',
      'Please check your internet connection or visit the legal website in your browser. Contact path.app.support@gmail.com if the problem persists.',
    );
  }
}

export function LegalAgreement({ checked, onToggle }: LegalAgreementProps) {
  return (
    <View style={styles.row}>
      <PathoraCheckbox checked={checked} onToggle={onToggle} />
      <View style={styles.rowContent}>
        <Text style={styles.agreementText}>
          {"I agree to PATH's "}
          <Text
            style={styles.link}
            onPress={() => void openLegalDocument('terms')}
            accessibilityRole="link"
            accessibilityLabel="Read PATH Terms of Service">
            Terms of Service
          </Text>
          {' and acknowledge its '}
          <Text
            style={styles.link}
            onPress={() => void openLegalDocument('privacy')}
            accessibilityRole="link"
            accessibilityLabel="Read PATH Privacy Policy">
            Privacy Policy
          </Text>
          {'.'}
        </Text>
      </View>
    </View>
  );
}

const styles = StyleSheet.create({
  row: { flexDirection: 'row', alignItems: 'flex-start', gap: 12, marginBottom: PathoraSpacing[24] },
  rowContent: { flex: 1 },
  agreementText: { fontFamily: PathoraFonts.en.regular, fontSize: 13, lineHeight: 20, color: PathoraColors.textSecondary },
  link: { fontFamily: PathoraFonts.en.bold, fontSize: 13, color: PathoraColors.teal600, textDecorationLine: 'underline' },
});
