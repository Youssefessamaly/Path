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
import {
  isPaymentRequiredError,
  listRoadmapItems,
  updateRoadmapItemStatus,
  type RoadmapItem,
  type RoadmapItemStatus,
  type RoadmapSourceType,
} from '@/lib/api';
import { describeOnboardingError } from '@/lib/onboarding';

const SOURCE_LABELS: Record<RoadmapSourceType, string> = {
  CV_GAP: 'From your CV',
  INTERVIEW_FEEDBACK: 'From interview feedback',
  INTERNSHIP_FIT: 'From an internship fit check',
};

const STATUS_LABELS: Record<RoadmapItemStatus, string> = {
  TODO: 'To do',
  IN_PROGRESS: 'In progress',
  DONE: 'Done',
  DISMISSED: 'Dismissed',
};

function RoadmapCard({ item, updating, onUpdate }: {
  item: RoadmapItem;
  updating: boolean;
  onUpdate: (status: RoadmapItemStatus) => void;
}) {
  return (
    <View style={styles.card}>
      <View style={styles.cardTop}>
        <Text style={styles.source}>{SOURCE_LABELS[item.sourceType]}</Text>
        <View style={[styles.statusBadge, styles[`status${item.status}` as const]]}>
          <Text style={styles.statusText}>{STATUS_LABELS[item.status]}</Text>
        </View>
      </View>
      <Text style={styles.title}>{item.title}</Text>
      {item.description ? <Text style={styles.description}>{item.description}</Text> : null}
      {item.status !== 'DONE' && item.status !== 'DISMISSED' ? (
        <View style={styles.actions}>
          {item.status === 'TODO' ? (
            <PathoraButton
              label={updating ? '…' : 'Start'}
              variant="secondary"
              disabled={updating}
              onPress={() => onUpdate('IN_PROGRESS')}
              style={styles.actionButton}
            />
          ) : null}
          <PathoraButton
            label={updating ? '…' : 'Mark done'}
            disabled={updating}
            onPress={() => onUpdate('DONE')}
            style={styles.actionButton}
          />
          <PathoraButton
            label="Dismiss"
            variant="secondary"
            disabled={updating}
            onPress={() => onUpdate('DISMISSED')}
            style={styles.actionButton}
          />
        </View>
      ) : null}
    </View>
  );
}

function RoadmapScreen() {
  const router = useRouter();
  const { token } = useAuth();
  const [items, setItems] = useState<RoadmapItem[] | null>(null);
  const [error, setError] = useState<string | null>(null);
  const [paymentRequired, setPaymentRequired] = useState(false);
  const [updatingId, setUpdatingId] = useState<string | null>(null);

  const load = useCallback(async () => {
    if (!token) return;
    setError(null);
    setPaymentRequired(false);
    try {
      const data = await listRoadmapItems(token);
      setItems(data);
    } catch (err) {
      if (isPaymentRequiredError(err)) {
        setPaymentRequired(true);
      } else {
        setError(describeOnboardingError(err));
      }
    }
  }, [token]);

  useFocusEffect(useCallback(() => { void load(); }, [load]));

  const handleUpdate = async (itemId: string, status: RoadmapItemStatus) => {
    if (!token) return;
    setUpdatingId(itemId);
    try {
      const updated = await updateRoadmapItemStatus(token, itemId, status);
      setItems((current) => current?.map((item) => (item.id === itemId ? updated : item)) ?? null);
    } catch (err) {
      setError(describeOnboardingError(err));
    } finally {
      setUpdatingId(null);
    }
  };

  const activeItems = items?.filter((item) => item.status !== 'DISMISSED') ?? [];

  return (
    <SafeAreaView style={styles.safeArea} edges={['top']}>
      <ScrollView style={{ backgroundColor: PathoraColors.paper }} contentContainerStyle={styles.content} showsVerticalScrollIndicator={false}>
        <PathoraDetailHeader
          horizontalInset={24}
          onBack={() => router.back()}
          eyebrow="PATH PLUS"
          title="Skill-Gap Roadmap"
          subtitle="Pulled from your CV, internship fit checks, and published interview feedback."
        />

        {paymentRequired ? <PathoraPlusPaywall feature="Your Skill-Gap Roadmap" /> : null}
        {error ? <PathoraInlineNotice message={error} /> : null}
        {!error && !paymentRequired && !items ? (
          <View style={styles.loading}><ActivityIndicator color={PathoraColors.teal600} /></View>
        ) : null}

        {items && activeItems.length === 0 ? (
          <View style={styles.empty}>
            <Text style={styles.emptyTitle}>Nothing here yet</Text>
            <Text style={styles.emptyBody}>
              Upload a CV, check your fit for an internship, or wait for published interview
              feedback to see personalized next steps.
            </Text>
          </View>
        ) : null}

        {activeItems.length > 0 ? (
          <View style={styles.list}>
            {activeItems.map((item) => (
              <RoadmapCard
                key={item.id}
                item={item}
                updating={updatingId === item.id}
                onUpdate={(status) => void handleUpdate(item.id, status)}
              />
            ))}
          </View>
        ) : null}
      </ScrollView>
    </SafeAreaView>
  );
}

export default function RoadmapRoute() {
  return (
    <OnboardingGuard>
      <RoadmapScreen />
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
  source: { fontFamily: PathoraFonts.en.bold, fontSize: 11, letterSpacing: 0.4, color: PathoraColors.teal600, textTransform: 'uppercase' },
  title: { fontFamily: PathoraFonts.en.extraBold, fontSize: 14.5, color: PathoraColors.ink900 },
  description: { fontFamily: PathoraFonts.en.regular, fontSize: 12.5, lineHeight: 19, color: PathoraColors.textSecondary },
  actions: { flexDirection: 'row', gap: 8, marginTop: 4 },
  actionButton: { flex: 1 },
  statusBadge: { borderRadius: 999, paddingHorizontal: 9, paddingVertical: 3, backgroundColor: PathoraColors.border },
  statusTODO: { backgroundColor: PathoraColors.border },
  statusIN_PROGRESS: { backgroundColor: PathoraColors.amber100 },
  statusDONE: { backgroundColor: PathoraColors.teal100 },
  statusDISMISSED: { backgroundColor: PathoraColors.border },
  statusText: { fontFamily: PathoraFonts.en.bold, fontSize: 10.5, color: PathoraColors.ink700 },
});
