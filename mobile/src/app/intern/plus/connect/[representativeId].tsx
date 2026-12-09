import { useFocusEffect, useLocalSearchParams, useRouter } from 'expo-router';
import { useCallback, useState } from 'react';
import { ActivityIndicator, Alert, ScrollView, StyleSheet, Text, View } from 'react-native';
import { SafeAreaView } from 'react-native-safe-area-context';

import { OnboardingGuard } from '@/components/onboarding/onboarding-guard';
import { pathoraCardSurface } from '@/components/pathora-card-styles';
import { PathoraButton } from '@/components/pathora-button';
import { PathoraDetailHeader } from '@/components/pathora-detail-header';
import { PathoraFilterChip } from '@/components/pathora-filter-chip';
import { PathoraInlineNotice } from '@/components/pathora-inline-notice';
import { PathoraInput } from '@/components/pathora-input';
import { PathoraPlusPaywall } from '@/components/pathora-plus-paywall';
import { PathoraColors, PathoraFonts } from '@/constants/pathora-theme';
import { useAuth } from '@/context/auth-context';
import {
  blockRepresentative,
  createConnectRequest,
  getConnectDirectoryEntry,
  isPaymentRequiredError,
  reportRepresentative,
  type ReportReason,
  type RepresentativeDirectoryEntry,
} from '@/lib/api';
import { describeOnboardingError } from '@/lib/onboarding';

const REPORT_REASONS: { value: ReportReason; label: string }[] = [
  { value: 'INAPPROPRIATE_CONTENT', label: 'Inappropriate content' },
  { value: 'HARASSMENT', label: 'Harassment' },
  { value: 'SPAM', label: 'Spam' },
  { value: 'OTHER', label: 'Other' },
];

function RepresentativeDetailScreen({ representativeId }: { representativeId: string }) {
  const router = useRouter();
  const { token } = useAuth();

  const [entry, setEntry] = useState<RepresentativeDirectoryEntry | null>(null);
  const [error, setError] = useState<string | null>(null);
  const [directoryPaymentRequired, setDirectoryPaymentRequired] = useState(false);

  const [message, setMessage] = useState('');
  const [sendError, setSendError] = useState<string | null>(null);
  const [paymentRequired, setPaymentRequired] = useState(false);
  const [sending, setSending] = useState(false);
  const [sent, setSent] = useState(false);

  const [reportOpen, setReportOpen] = useState(false);
  const [reportReason, setReportReason] = useState<ReportReason | null>(null);
  const [reportDetails, setReportDetails] = useState('');
  const [reportSubmitting, setReportSubmitting] = useState(false);
  const [reportDone, setReportDone] = useState(false);

  const load = useCallback(async () => {
    if (!token) return;
    setError(null);
    setDirectoryPaymentRequired(false);
    try {
      const data = await getConnectDirectoryEntry(token, representativeId);
      setEntry(data);
    } catch (err) {
      if (isPaymentRequiredError(err)) {
        setDirectoryPaymentRequired(true);
      } else {
        setError(describeOnboardingError(err));
      }
    }
  }, [token, representativeId]);

  useFocusEffect(useCallback(() => { void load(); }, [load]));

  const handleSend = async () => {
    if (!token || sending || !message.trim()) return;
    setSending(true);
    setSendError(null);
    setPaymentRequired(false);
    try {
      await createConnectRequest(token, { representativeId, message: message.trim() });
      setSent(true);
      setMessage('');
    } catch (err) {
      if (isPaymentRequiredError(err)) {
        setPaymentRequired(true);
      } else {
        setSendError(describeOnboardingError(err));
      }
    } finally {
      setSending(false);
    }
  };

  const handleBlock = () => {
    if (!token || !entry) return;
    Alert.alert(
      'Block this representative?',
      `You won't see ${entry.displayName} in the directory anymore, and any pending requests between you will be withdrawn.`,
      [
        { text: 'Cancel', style: 'cancel' },
        {
          text: 'Block',
          style: 'destructive',
          onPress: async () => {
            try {
              await blockRepresentative(token, representativeId);
              router.back();
            } catch (err) {
              Alert.alert('Unable to block', describeOnboardingError(err));
            }
          },
        },
      ],
    );
  };

  const handleSubmitReport = async () => {
    if (!token || !reportReason || reportSubmitting) return;
    setReportSubmitting(true);
    try {
      await reportRepresentative(token, { representativeId, reason: reportReason, details: reportDetails.trim() || undefined });
      setReportDone(true);
      setReportOpen(false);
    } catch (err) {
      Alert.alert('Unable to submit report', describeOnboardingError(err));
    } finally {
      setReportSubmitting(false);
    }
  };

  if (directoryPaymentRequired) {
    return (
      <SafeAreaView style={styles.safeArea} edges={['top']}>
        <ScrollView style={{ backgroundColor: PathoraColors.paper }} contentContainerStyle={styles.content} showsVerticalScrollIndicator={false}>
          <PathoraDetailHeader horizontalInset={24} onBack={() => router.back()} eyebrow="PATH CONNECT" title="PATH Connect" />
          <PathoraPlusPaywall feature="PATH Connect" />
        </ScrollView>
      </SafeAreaView>
    );
  }

  if (error || !entry) {
    return (
      <SafeAreaView style={styles.safeArea} edges={['top']}>
        <View style={styles.center}>
          {error ? (
            <>
              <Text style={styles.stateTitle}>Unable to load this representative</Text>
              <Text style={styles.stateBody}>{error}</Text>
              <PathoraButton label="Try again" variant="secondary" onPress={() => void load()} style={styles.retry} />
            </>
          ) : <ActivityIndicator size="large" color={PathoraColors.teal600} />}
        </View>
      </SafeAreaView>
    );
  }

  return (
    <SafeAreaView style={styles.safeArea} edges={['top']}>
      <ScrollView style={{ backgroundColor: PathoraColors.paper }} contentContainerStyle={styles.content} showsVerticalScrollIndicator={false}>
        <PathoraDetailHeader
          horizontalInset={24}
          onBack={() => router.back()}
          eyebrow="PATH CONNECT"
          title={entry.displayName}
          subtitle={entry.title ? `${entry.title} · ${entry.companyName}` : entry.companyName}
        />

        {entry.bio ? (
          <View style={styles.bioCard}>
            <Text style={styles.bioText}>{entry.bio}</Text>
          </View>
        ) : null}

        {paymentRequired ? (
          <PathoraPlusPaywall feature="Sending a PATH Connect request" />
        ) : sent ? (
          <PathoraInlineNotice
            tone="success"
            message={`Your request was sent to ${entry.displayName}. Check "My requests" for their response.`}
          />
        ) : (
          <View style={styles.composeCard}>
            <Text style={styles.composeTitle}>Send a request</Text>
            <PathoraInput
              label=""
              value={message}
              onChangeText={setMessage}
              placeholder="What would you like to ask or discuss?"
              multiline
              numberOfLines={4}
            />
            {sendError ? <PathoraInlineNotice message={sendError} /> : null}
            <PathoraButton
              label={sending ? 'Sending…' : 'Send request'}
              onPress={() => void handleSend()}
              disabled={sending || !message.trim()}
            />
          </View>
        )}

        <View style={styles.safetyCard}>
          <Text style={styles.safetyTitle}>Not a good experience?</Text>
          {reportDone ? (
            <Text style={styles.safetyDone}>Thanks — our team will review this report.</Text>
          ) : reportOpen ? (
            <View style={styles.reportForm}>
              <View style={styles.reasonRow}>
                {REPORT_REASONS.map((reason) => (
                  <PathoraFilterChip
                    key={reason.value}
                    label={reason.label}
                    selected={reportReason === reason.value}
                    onPress={() => setReportReason(reason.value)}
                  />
                ))}
              </View>
              <PathoraInput
                label=""
                value={reportDetails}
                onChangeText={setReportDetails}
                placeholder="Add details (optional)"
                multiline
                numberOfLines={3}
              />
              <View style={styles.reportActions}>
                <PathoraButton label="Cancel" variant="secondary" onPress={() => setReportOpen(false)} style={styles.reportActionButton} />
                <PathoraButton
                  label={reportSubmitting ? 'Submitting…' : 'Submit report'}
                  onPress={() => void handleSubmitReport()}
                  disabled={!reportReason || reportSubmitting}
                  style={styles.reportActionButton}
                />
              </View>
            </View>
          ) : (
            <View style={styles.safetyActions}>
              <PathoraButton label="Report" variant="secondary" onPress={() => setReportOpen(true)} style={styles.safetyActionButton} />
              <PathoraButton label="Block" variant="destructive" onPress={handleBlock} style={styles.safetyActionButton} />
            </View>
          )}
        </View>
      </ScrollView>
    </SafeAreaView>
  );
}

export default function RepresentativeDetailRoute() {
  const { representativeId } = useLocalSearchParams<{ representativeId: string }>();
  return (
    <OnboardingGuard>
      {representativeId ? <RepresentativeDetailScreen representativeId={representativeId} /> : null}
    </OnboardingGuard>
  );
}

const styles = StyleSheet.create({
  safeArea: { flex: 1, backgroundColor: PathoraColors.teal700 },
  content: { flexGrow: 1, paddingHorizontal: 24, paddingTop: 12, paddingBottom: 158, gap: 16 },
  center: { flex: 1, justifyContent: 'center', alignItems: 'center', paddingHorizontal: 24, gap: 14 },
  stateTitle: { color: PathoraColors.ink900, fontFamily: PathoraFonts.en.extraBold, fontSize: 18, textAlign: 'center' },
  stateBody: { color: PathoraColors.textSecondary, fontFamily: PathoraFonts.en.medium, fontSize: 13, lineHeight: 21, textAlign: 'center' },
  retry: { minWidth: 160 },
  bioCard: { ...pathoraCardSurface, padding: 16 },
  bioText: { fontFamily: PathoraFonts.en.medium, fontSize: 13.5, lineHeight: 21, color: PathoraColors.textSecondary },
  composeCard: { ...pathoraCardSurface, padding: 18, gap: 12 },
  composeTitle: { fontFamily: PathoraFonts.en.extraBold, fontSize: 15, color: PathoraColors.ink900 },
  safetyCard: { ...pathoraCardSurface, padding: 16, gap: 10 },
  safetyTitle: { fontFamily: PathoraFonts.en.bold, fontSize: 13, color: PathoraColors.textSecondary },
  safetyDone: { fontFamily: PathoraFonts.en.medium, fontSize: 13, color: PathoraColors.success },
  safetyActions: { flexDirection: 'row', gap: 10 },
  safetyActionButton: { flex: 1 },
  reportForm: { gap: 12 },
  reasonRow: { flexDirection: 'row', flexWrap: 'wrap', gap: 8 },
  reportActions: { flexDirection: 'row', gap: 10 },
  reportActionButton: { flex: 1 },
});
