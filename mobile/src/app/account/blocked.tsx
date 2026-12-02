import { useRouter, useFocusEffect } from 'expo-router';
import { useCallback, useState } from 'react';
import { Alert, Pressable, ScrollView, StyleSheet, Text, View } from 'react-native';
import { PathoraDetailHeader } from '@/components/pathora-detail-header';
import { PathoraSplitSafeArea } from '@/components/pathora-split-safe-area';
import { PathoraColors as C } from '@/constants/pathora-theme';
import { useAuth } from '@/context/auth-context';
import { apiDelete, apiGet } from '@/lib/api';

type Block = { id: string; name: string; kind: 'COMPANY' | 'APPLICANT' | 'INTERNSHIP'; createdAt: string };
export default function BlockedScreen() {
  const { user, token } = useAuth();
  const router = useRouter();
  const role = user?.role === 'COMPANY' ? 'company' : 'intern';
  const [items, setItems] = useState<Block[]>([]);
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState('');
  const load = useCallback(async () => {
    if (!token) return;
    setBusy(true); setError('');
    try { setItems(await apiGet<Block[]>(`/${role}/moderation/blocks`, { token })); }
    catch { setError('Unable to load blocked content. For companies, this feature is available to approved owners.'); }
    finally { setBusy(false); }
  }, [token, role]);
  useFocusEffect(useCallback(() => { void load(); }, [load]));
  const undo = (item: Block) => Alert.alert(item.kind === 'INTERNSHIP' ? 'Show internship again?' : 'Unblock account?', 'This removes your restriction only. Other restrictions may still apply.', [{ text: 'Cancel', style: 'cancel' }, { text: 'Confirm', onPress: () => {
    if (!token) return; setBusy(true);
    void apiDelete(`/${role}/moderation/blocks/${item.id}`, { token }).then(() => load()).catch(() => { setError('Could not remove the restriction.'); setBusy(false); });
  } }]);
  return <PathoraSplitSafeArea>
    <PathoraDetailHeader standalone eyebrow="ACCOUNT SETTINGS" title="Blocked content" subtitle="Manage your safety preferences" onBack={() => router.back()} />
    <ScrollView contentContainerStyle={styles.content}>
      <Text style={styles.copy}>Blocking prevents relevant future interactions. Hiding removes an internship from discovery. Your application history is retained.</Text>
      {error ? <Text accessibilityRole="alert" style={styles.copy}>{error}</Text> : null}
      {busy ? <Text style={styles.copy}>Loading…</Text> : !error && items.length === 0 ? <Text style={styles.copy}>No blocked accounts or hidden internships.</Text> : null}
      {items.map(item => <View key={item.id} style={styles.card}><Text style={styles.name}>{item.name}</Text><Text style={styles.copy}>{item.kind === 'INTERNSHIP' ? 'Hidden internship' : 'Blocked ' + item.kind.toLowerCase()}</Text><Pressable accessibilityRole="button" disabled={busy} onPress={() => undo(item)}><Text style={styles.link}>{item.kind === 'INTERNSHIP' ? 'Show again' : 'Unblock'}</Text></Pressable></View>)}
      <Pressable accessibilityRole="button" disabled={busy} onPress={() => void load()}><Text style={styles.link}>Refresh</Text></Pressable>
    </ScrollView>
  </PathoraSplitSafeArea>;
}
const styles = StyleSheet.create({ content: { padding: 24, gap: 16 }, card: { backgroundColor: C.surface, borderColor: C.border, borderWidth: 1, borderRadius: 16, padding: 16, gap: 8 }, name: { color: C.teal700, fontSize: 16, fontWeight: '700' }, copy: { color: C.textSecondary, fontSize: 14 }, link: { color: C.teal700, fontWeight: '700', paddingVertical: 8 } });
