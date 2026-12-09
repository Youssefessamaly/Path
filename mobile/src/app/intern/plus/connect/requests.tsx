import { useFocusEffect, useRouter } from 'expo-router';
import { useCallback, useState } from 'react';
import { ActivityIndicator, ScrollView, StyleSheet, Text, View } from 'react-native';
import { SafeAreaView } from 'react-native-safe-area-context';

import { OnboardingGuard } from '@/components/onboarding/onboarding-guard';
import { pathoraCardSurface } from '@/components/pathora-card-styles';
import { PathoraButton } from '@/components/pathora-button';
import { PathoraDetailHeader } from '@/components/pathora-detail-header';
import { PathoraInlineNotice } from '@/components/pathora-inline-notice';
import { PathoraPlusPaywall } from '@/components/pathora-plus-paywall';
import { PathoraColors, PathoraFonts } from '@/constants/pathora-theme';
import { useAuth } from '@/context/auth-context';
import { isPaymentRequiredError, listMyConnectRequests, withdrawConnectRequest, type ConnectRequest } from '@/lib/api';
import { formatDisplayDate } from '@/lib/date';
import { describeOnboardingError } from '@/lib/onboarding';

const STATUS_LABELS: Record<ConnectRequest['status'], string> = {
  PENDING: 'Pending',
  ACCEPTED: 'Accepted',
  DECLINED: 'Declined',
  EXPIRED: 'Expired',
  WITHDRAWN: 'Withdrawn',
};

function RequestCard({ request, onWithdraw, withdrawing }: {
  request: ConnectRequest;
  onWithdraw: () => void;
  withdrawing: boolean;
}) {
  return (
    <View style={styles.card}>
      <View style={styles.cardTop}>
        <Text style={styles.name} numberOfLines={1}>{request.representativeDisplayName}</Text>
        <View style={[styles.badge, styles[`badge${request.status}` as const]]}>
          <Text style={styles.badgeText}>{STATUS_LABELS[request.status]}</Text>
        </View>
      </View>
      <Text style={styles.company} numberOfLines={1}>{request.companyName}</Text>
      <Text style={styles.message}>{request.message}</Text>
      {request.responseMessage ? (
        <View style={styles.responseBox}>
          <Text style={styles.responseLabel}>Their response</Text>
          <Text style={styles.responseText}>{request.responseMessage}</Text>
        </View>
      ) : null}
      <Text style={styles.date}>Sent {formatDisplayDate(request.createdAt)}</Text>
      {request.status === 'PENDING' ? (
        <PathoraButton
          label={withdrawing ? 'Withdrawing…' : 'Withdraw'}
          variant="secondary"
          onPress={onWithdraw}
          disabled={withdrawing}
          style={styles.withdrawButton}
        />
      ) : null}
    </View>
  );
}

function ConnectRequestsScreen() {
  const router = useRouter();
  const { token } = useAuth();
  const [requests, setRequests] = useState<ConnectRequest[] | null>(null);
  const [error, setError] = useState<string | null>(null);
  const [paymentRequired, setPaymentRequired] = useState(false);
  const [withdrawingId, setWithdrawingId] = useState<string | null>(null);

  const load = useCallback(async () => {
    if (!token) return;
    setError(null);
    setPaymentRequired(false);
    try {
      const data = await listMyConnectRequests(token);
      setRequests(data);
    } catch (err) {
      if (isPaymentRequiredError(err)) {
        setPaymentRequired(true);
      } else {
        setError(describeOnboardingError(err));
      }
    }
  }, [token]);

  useFocusEffect(useCallback(() => { void load(); }, [load]));

  const handleWithdraw = async (requestId: string) => {
    if (!token) return;
    setWithdrawingId(requestId);
    try {
      const updated = await withdrawConnectRequest(token, requestId);
      setRequests((current) => current?.map((item) => (item.id === requestId ? updated : item)) ?? null);
    } catch (err) {
      setError(describeOnboardingError(err));
    } finally {
      setWithdrawingId(null);
    }
  };

  return (
    <SafeAreaView style={styles.safeArea} edges={['top']}>
      <ScrollView style={{ backgroundColor: PathoraColors.paper }} contentContainerStyle={styles.content} showsVerticalScrollIndicator={false}>
        <PathoraDetailHeader
          horizontalInset={24}
          onBack={() => router.back()}
          eyebrow="PATH CONNECT"
          title="My requests"
          subtitle="Everything you've sent to company representatives."
        />

        {paymentRequired ? <PathoraPlusPaywall feature="PATH Connect" /> : null}
        {!paymentRequired && error ? <PathoraInlineNotice message={error} /> : null}
        {!paymentRequired && !error && requests === null ? (
          <View style={styles.loading}><ActivityIndicator color={PathoraColors.teal600} /></View>
        ) : null}

        {!paymentRequired && requests && requests.length === 0 ? (
          <View style={styles.empty}>
            <Text style={styles.emptyTitle}>No requests yet</Text>
            <Text style={styles.emptyBody}>Browse the directory and send a request to get started.</Text>
          </View>
        ) : null}

        {!paymentRequired && requests && requests.length > 0 ? (
          <View style={styles.list}>
            {requests.map((request) => (
              <RequestCard
                key={request.id}
                request={request}
                onWithdraw={() => void handleWithdraw(request.id)}
                withdrawing={withdrawingId === request.id}
              />
            ))}
          </View>
        ) : null}
      </ScrollView>
    </SafeAreaView>
  );
}

export default function ConnectRequestsRoute() {
  return (
    <OnboardingGuard>
      <ConnectRequestsScreen />
    </OnboardingGuard>
  );
}

const styles = StyleSheet.create({
  safeArea: { flex: 1, backgroundColor: PathoraColors.teal700 },
  content: { flexGrow: 1, paddingHorizontal: 24, paddingTop: 12, paddingBottom: 158, gap: 16 },
  loading: { paddingVertical: 24, alignItems: 'center' },
  empty: {
    borderRadius: 14, backgroundColor: PathoraColors.surface, borderWidth: 1, borderColor: PathoraColors.border,
    paddingVertical: 24, paddingHorizontal: 20, alignItems: 'center', gap: 6,
  },
  emptyTitle: { fontFamily: PathoraFonts.en.extraBold, fontSize: 15, color: PathoraColors.ink900, textAlign: 'center' },
  emptyBody: { fontFamily: PathoraFonts.en.regular, fontSize: 13, lineHeight: 19, color: PathoraColors.textSecondary, textAlign: 'center' },
  list: { gap: 12 },
  card: { ...pathoraCardSurface, padding: 16, gap: 8 },
  cardTop: { flexDirection: 'row', alignItems: 'center', justifyContent: 'space-between', gap: 8 },
  name: { fontFamily: PathoraFonts.en.extraBold, fontSize: 14.5, color: PathoraColors.ink900, flex: 1 },
  company: { fontFamily: PathoraFonts.en.semiBold, fontSize: 12, color: PathoraColors.teal700 },
  message: { fontFamily: PathoraFonts.en.regular, fontSize: 13, lineHeight: 19, color: PathoraColors.ink900 },
  responseBox: { backgroundColor: PathoraColors.teal100, borderRadius: 10, padding: 10, gap: 3 },
  responseLabel: { fontFamily: PathoraFonts.en.bold, fontSize: 10.5, letterSpacing: 0.6, color: PathoraColors.teal700, textTransform: 'uppercase' },
  responseText: { fontFamily: PathoraFonts.en.medium, fontSize: 12.5, lineHeight: 19, color: PathoraColors.ink900 },
  date: { fontFamily: PathoraFonts.en.medium, fontSize: 11, color: PathoraColors.textTertiary },
  withdrawButton: { marginTop: 4 },
  badge: { borderRadius: 999, paddingHorizontal: 9, paddingVertical: 3, backgroundColor: PathoraColors.border },
  badgePENDING: { backgroundColor: PathoraColors.amber100 },
  badgeACCEPTED: { backgroundColor: PathoraColors.teal100 },
  badgeDECLINED: { backgroundColor: '#FCF0EE' },
  badgeEXPIRED: { backgroundColor: PathoraColors.border },
  badgeWITHDRAWN: { backgroundColor: PathoraColors.border },
  badgeText: { fontFamily: PathoraFonts.en.bold, fontSize: 10.5, color: PathoraColors.ink700 },
});
