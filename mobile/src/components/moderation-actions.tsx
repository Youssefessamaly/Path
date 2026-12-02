import { useState } from 'react';
import { Alert, Pressable, StyleSheet, Text, TextInput, View } from 'react-native';
import { apiPost } from '@/lib/api';
import { PathoraColors as C } from '@/constants/pathora-theme';

const reasons = [ ['FRAUD','Fraud or misleading information'], ['HARASSMENT','Harassment or abuse'],
  ['INAPPROPRIATE','Inappropriate content'], ['DISCRIMINATION','Discrimination'], ['SPAM','Spam'], ['OTHER','Other'] ] as const;
type Reason = typeof reasons[number][0];
type Target = 'INTERNSHIP' | 'COMPANY' | 'APPLICANT';

export function ModerationActions({ token, role, contextId, onHidden }: {
  token: string; role: 'intern' | 'company'; contextId: string; onHidden: () => void;
}) {
  const [expanded, setExpanded] = useState(false);
  const [target, setTarget] = useState<Target | null>(null);
  const [reason, setReason] = useState<Reason | null>(null);
  const [details, setDetails] = useState('');
  const [busy, setBusy] = useState(false);
  const [notice, setNotice] = useState('');
  const open = (value: Target) => { setTarget(value); setReason(null); setDetails(''); setNotice(''); };
  const submit = async () => {
    if (!target || !reason || busy) return;
    setBusy(true); setNotice('');
    try {
      await apiPost<void>(`/${role}/moderation/reports`, { targetType: target, contextId, reason, details: details.trim() }, { token });
      setTarget(null); setNotice('Report received. PATH will review it.');
    } catch { setNotice('Unable to send the report. Please try again.'); }
    finally { setBusy(false); }
  };
  const hide = (listing: boolean) => {
    const label = listing ? 'Hide internship' : role === 'intern' ? 'Block company' : 'Block applicant';
    const message = listing ? 'This internship will no longer appear in your feed.' : 'New interactions between this company and applicant will be prevented, and applicant access and relevant listings will be hidden. Existing application records are retained. You can undo your block in Settings.';
    Alert.alert(label, message, [{ text: 'Cancel', style: 'cancel' }, { text: label, style: 'destructive', onPress: () => {
      setBusy(true); setNotice('');
      void apiPost<void>(`/${role}/moderation/${listing ? 'hidden-listings' : 'blocks'}`, { contextId }, { token })
        .then(() => { Alert.alert(listing ? 'Internship hidden' : 'Blocked'); onHidden(); })
        .catch(() => setNotice('Unable to complete this action. Company blocking is available to approved company owners. Please try again or contact support.'))
        .finally(() => setBusy(false));
    } }]);
  };
  return <View style={styles.card}>
    <Pressable accessibilityRole="button" accessibilityState={{ expanded }} onPress={() => setExpanded(value => !value)} disabled={busy}>
      <Text style={styles.title}>Safety and reporting {expanded ? '−' : '+'}</Text>
      <Text style={styles.copy}>Report or block unwanted content and accounts.</Text>
    </Pressable>
    {expanded && <>
    {role === 'intern' ? <>
      <Action label="Report internship" disabled={busy} onPress={() => open('INTERNSHIP')} />
      <Action label="Report company" disabled={busy} onPress={() => open('COMPANY')} />
      <Action label="Hide internship" disabled={busy} onPress={() => hide(true)} />
      <Action label="Block company" disabled={busy} onPress={() => hide(false)} />
    </> : <>
      <Action label="Report applicant" disabled={busy} onPress={() => open('APPLICANT')} />
      <Action label="Block applicant" disabled={busy} onPress={() => hide(false)} />
    </>}
    {target && <View style={styles.form}>
      <Text style={styles.title}>Report {target.toLowerCase()}</Text>
      {reasons.map(([value,label]) => <Pressable key={value} accessibilityRole="radio" accessibilityState={{ checked: reason === value, disabled: busy }} disabled={busy} onPress={() => setReason(value)} style={[styles.reason, reason === value && styles.selected]}><Text style={styles.copy}>{reason === value ? '● ' : '○ '}{label}</Text></Pressable>)}
      <TextInput style={styles.input} accessibilityLabel="Additional details" placeholder="Optional details (do not include sensitive personal data)" placeholderTextColor={C.textSecondary} value={details} onChangeText={setDetails} maxLength={1000} multiline editable={!busy} />
      <Action label={busy ? 'Submitting…' : 'Submit report'} disabled={!reason || busy} onPress={() => void submit()} />
      <Action label="Cancel" disabled={busy} onPress={() => setTarget(null)} />
    </View>}
    {notice ? <Text accessibilityRole="alert" style={styles.copy}>{notice}</Text> : null}
    </>}
  </View>;
}
function Action({ label, disabled, onPress }: { label: string; disabled: boolean; onPress: () => void }) {
  return <Pressable accessibilityRole="button" accessibilityState={{ disabled }} disabled={disabled} onPress={onPress} style={[styles.action, disabled && { opacity: 0.45 }]}><Text style={styles.actionText}>{label}</Text></Pressable>;
}
const styles = StyleSheet.create({
  card: { backgroundColor: C.surface, borderWidth: 1, borderColor: C.border, borderRadius: 20, padding: 16, gap: 10 },
  title: { fontSize: 16, fontWeight: '700', color: C.teal700 },
  copy: { fontSize: 14, color: C.textSecondary },
  action: { borderWidth: 1, borderColor: C.border, borderRadius: 12, padding: 12 },
  actionText: { fontSize: 14, fontWeight: '600', color: C.teal700 },
  form: { gap: 8, paddingTop: 8 }, reason: { padding: 10, borderRadius: 8, borderWidth: 1, borderColor: C.border },
  selected: { borderColor: C.teal700 }, input: { borderWidth: 1, borderColor: C.border, borderRadius: 12, padding: 12, minHeight: 80, color: C.teal700, textAlignVertical: 'top' },
});
