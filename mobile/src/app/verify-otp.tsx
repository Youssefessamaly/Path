import { PathoraKeyboardScrollView, PathoraKeyboardTextInput } from '@/components/pathora-keyboard-form';
import { useFocusEffect, useLocalSearchParams, useRouter } from 'expo-router';
import { SymbolView } from 'expo-symbols';
import { useCallback, useEffect, useRef, useState, type ComponentRef } from 'react';
import {
  AppState,
  KeyboardAvoidingView,
  Platform,
  Pressable,
  StyleSheet,
  Text,
  TextInput,
  View,
} from 'react-native';

import { PathoraDetailHeader } from '@/components/pathora-detail-header';
import { PathoraButton } from '@/components/pathora-button';
import { PathoraSplitSafeArea } from '@/components/pathora-split-safe-area';
import { PathoraColors, PathoraFonts, PathoraSpacing } from '@/constants/pathora-theme';
import { ApiError, forgotPassword, NetworkError, verifyOtp } from '@/lib/api';

const OTP_DISPLAY_SECONDS = 5 * 60;
const OTP_LENGTH = 6;
const RESEND_COOLDOWN_SECONDS = 30;

function formatCountdown(totalSeconds: number): string {
  const minutes = Math.floor(totalSeconds / 60);
  const seconds = totalSeconds % 60;
  return `${minutes}:${seconds.toString().padStart(2, '0')}`;
}

export default function VerifyOtpScreen() {
  const router = useRouter();
  const { email } = useLocalSearchParams<{ email?: string }>();
  const [code, setCode] = useState('');
  const [isCodeFocused, setIsCodeFocused] = useState(false);
  const [isSubmitting, setIsSubmitting] = useState(false);
  const [isResending, setIsResending] = useState(false);
  const [resendSecondsRemaining, setResendSecondsRemaining] = useState(0);
  const resendDeadline = useRef<number | null>(null);
  const [submitError, setSubmitError] = useState<string | null>(null);
  const [secondsRemaining, setSecondsRemaining] = useState(OTP_DISPLAY_SECONDS);
  // This is a visual estimate. Only the server determines whether a code is valid.
  const displayDeadline = useRef<number | null>(null);

  // Keep one native input behind the six visual cells: iOS recognizes native
  // one-time-code fields, not six separate custom digit controls.
  const codeInputRef = useRef<ComponentRef<typeof TextInput>>(null);

  // Navigation animation or returning from Mail can leave the numeric keyboard
  // dismissed. Focus the actual native field only while this route is active.
  // The code suggestion itself is provided by iOS, not by PATH.
  useFocusEffect(
    useCallback(() => {
      if (Platform.OS !== 'ios') return;

      let isScreenActive = true;
      let focusTimer: ReturnType<typeof setTimeout> | undefined;

      const focusCodeField = () => {
        if (focusTimer) clearTimeout(focusTimer);
        focusTimer = setTimeout(() => {
          if (isScreenActive) codeInputRef.current?.focus();
        }, 300);
      };

      focusCodeField();
      const appStateSubscription = AppState.addEventListener('change', (state) => {
        if (state === 'active') focusCodeField();
      });

      return () => {
        isScreenActive = false;
        if (focusTimer) clearTimeout(focusTimer);
        appStateSubscription.remove();
      };
    }, [])
  );

  useEffect(() => {
    if (!email) {
      router.replace('/forgot-password');
    }
  }, [email, router]);

  useEffect(() => {
    // Initialize the visual countdown after mount, not during render.
    displayDeadline.current = Date.now() + OTP_DISPLAY_SECONDS * 1000;

    const interval = setInterval(() => {
      const now = Date.now();
      const deadline = displayDeadline.current;
      if (deadline !== null) {
        setSecondsRemaining(Math.max(0, Math.ceil((deadline - now) / 1000)));
      }
      const nextResend = resendDeadline.current;
      if (nextResend !== null) {
        const remaining = Math.max(0, Math.ceil((nextResend - now) / 1000));
        setResendSecondsRemaining(remaining);
        if (remaining === 0) resendDeadline.current = null;
      }
    }, 1000);

    return () => clearInterval(interval);
  }, []);

  const isCodeValid = code.length === OTP_LENGTH;
  const isResendCoolingDown = resendSecondsRemaining > 0;
  const isResendDisabled = isResending || isSubmitting || isResendCoolingDown;
  const isExpiredDisplay = secondsRemaining <= 0;
  const countdownProgress = `${(secondsRemaining / OTP_DISPLAY_SECONDS) * 100}%` as `${number}%`;

  const handleChangeCode = (text: string) => {
    setCode(text.replace(/[^0-9]/g, '').slice(0, OTP_LENGTH));
    if (submitError) setSubmitError(null);
  };

  const handleVerify = async () => {
    if (!isCodeValid || isSubmitting || !email) return;
    setSubmitError(null);
    setIsSubmitting(true);
    try {
      const result = await verifyOtp({ email, code });
      router.push({ pathname: '/reset-password', params: { email, resetToken: result.resetToken } });
    } catch (error) {
      if (error instanceof ApiError) {
        setSubmitError('That code is invalid or has expired. Please try again or request a new code.');
      } else if (error instanceof NetworkError) {
        setSubmitError('Unable to reach PATH. Please try again.');
      } else {
        setSubmitError('Something went wrong. Please try again.');
      }
    } finally {
      setIsSubmitting(false);
    }
  };

  const handleResend = async () => {
    if (isResendDisabled || !email) return;
    if (resendDeadline.current !== null && Date.now() < resendDeadline.current) return;
    setSubmitError(null);
    setIsResending(true);
    try {
      await forgotPassword({ email });
      const now = Date.now();
      displayDeadline.current = now + OTP_DISPLAY_SECONDS * 1000;
      resendDeadline.current = now + RESEND_COOLDOWN_SECONDS * 1000;
      setSecondsRemaining(OTP_DISPLAY_SECONDS);
      setResendSecondsRemaining(RESEND_COOLDOWN_SECONDS);
      setCode('');
      codeInputRef.current?.focus();
    } catch (error) {
      if (error instanceof ApiError) {
        setSubmitError(error.status === 503
          ? 'Email delivery is temporarily unavailable. Please try again shortly.'
          : error.message);
      } else if (error instanceof NetworkError) {
        setSubmitError('Unable to reach PATH. Please try again.');
      } else {
        setSubmitError('Something went wrong. Please try again.');
      }
    } finally {
      setIsResending(false);
    }
  };

  return (
    <PathoraSplitSafeArea>
      <KeyboardAvoidingView style={styles.flex} behavior={Platform.OS === 'web' ? undefined : 'padding'}>
        <PathoraKeyboardScrollView keyboardAvoidingParent
          style={styles.scroll}
          contentContainerStyle={styles.scrollContent}
          showsVerticalScrollIndicator={false}
          keyboardShouldPersistTaps="handled">
          <PathoraDetailHeader
            topInset={0}
            bottomGap={22}
            eyebrow="PATH"
            title="Verify your email"
            subtitle="Enter the 6-digit code to continue."
            onBack={() => router.back()}
          />

          <View style={styles.emailCard}>
            <View style={styles.mailIcon}>
              <SymbolView name={{ ios: 'envelope.fill', android: 'mail', web: 'mail' }} size={21} tintColor={PathoraColors.teal700} />
            </View>
            <View style={styles.emailDetails}>
              <Text style={styles.cardHeading}>Check your email</Text>
              <Text style={styles.helperText}>
                If this address is linked to an active PATH account, a verification code was requested for:
              </Text>
              <Text selectable style={styles.emailAddress}>{email ?? 'your email address'}</Text>
            </View>
          </View>

          <View style={styles.timerCard}>
            <View style={styles.timerRow}>
              <View style={styles.timerTextGroup}>
                <Text style={styles.timerLabel}>CODE EXPIRATION</Text>
                <Text style={styles.timerDescription}>Valid for 5 minutes from when it was requested</Text>
              </View>
              <View style={[styles.timerPill, isExpiredDisplay && styles.timerPillExpired]}>
                <SymbolView name={{ ios: 'clock', android: 'schedule', web: 'schedule' }} size={16} tintColor={isExpiredDisplay ? PathoraColors.error : PathoraColors.teal700} />
                <Text style={[styles.timerValue, isExpiredDisplay && styles.timerValueExpired]}>
                  {isExpiredDisplay ? 'Expired' : formatCountdown(secondsRemaining)}
                </Text>
              </View>
            </View>
            <View style={styles.timerTrack}>
              <View style={[styles.timerProgress, { width: countdownProgress }, isExpiredDisplay && styles.timerProgressExpired]} />
            </View>
            <Text style={styles.timerHint}>Time shown is approximate. The server validates the code expiry.</Text>
          </View>

          <View style={styles.codeSection}>
            <View style={styles.codeHeadingRow}>
              <Text nativeID="otp-label" style={styles.codeLabel}>Verification code</Text>
              <Text style={styles.codeLength}>{code.length}/{OTP_LENGTH}</Text>
            </View>
            <View style={styles.codeInputContainer}>
              <View style={styles.codeCells} pointerEvents="none" importantForAccessibility="no-hide-descendants">
                {Array.from({ length: OTP_LENGTH }, (_, index) => {
                  const digit = code[index];
                  const active = isCodeFocused && index === Math.min(code.length, OTP_LENGTH - 1);
                  return (
                    <View
                      key={index}
                      style={[
                        styles.codeBox,
                        Boolean(digit) && styles.codeBoxFilled,
                        active && styles.codeBoxActive,
                        Boolean(submitError) && styles.codeBoxError,
                      ]}>
                      {digit ? (
                        <Text style={styles.codeDigit}>{digit}</Text>
                      ) : active ? (
                        <View style={styles.codeCursor} />
                      ) : (
                        <View style={styles.codePlaceholder} />
                      )}
                    </View>
                  );
                })}
              </View>
              {/* One real field allows SMS/email OTP AutoFill, pasting, and reliable backspace. */}
              <PathoraKeyboardTextInput
                ref={codeInputRef}
                testID="path-otp-native-input"
                value={code}
                maxLength={OTP_LENGTH}
                onChangeText={handleChangeCode}
                onFocus={() => setIsCodeFocused(true)}
                onBlur={() => setIsCodeFocused(false)}
                keyboardType="number-pad"
                autoCapitalize="none"
                autoCorrect={false}
                // The system keyboard must own this native field for QuickType AutoFill.
                // iOS: oneTimeCode. Android: sms-otp. Do not set both hint props on iOS.
                textContentType={Platform.OS === 'ios' ? 'oneTimeCode' : undefined}
                autoComplete={Platform.OS === 'android' ? 'sms-otp' : undefined}
                importantForAutofill="yes"
                caretHidden
                smartInsertDelete={false}
                selectionColor="transparent"
                accessibilityLabel="Verification code, 6 digits"
                accessibilityHint="Tap to type or paste the six-digit code."
                style={styles.codeNativeInput}
              />
            </View>
            <Text style={styles.codeHelper}>Type or paste all 6 digits. You can also use a code suggested by your keyboard.</Text>
          </View>

          {submitError ? <Text style={styles.submitError}>{submitError}</Text> : null}

          <PathoraButton
            label={isSubmitting ? 'Verifying…' : 'Verify code'}
            variant="primary"
            onPress={handleVerify}
            disabled={!isCodeValid || isSubmitting || isResending}
            style={styles.verifyButton}
          />

          <View style={styles.footer}>
            {isResendCoolingDown ? (
              <View style={styles.resendConfirmation}>
                <View style={styles.footer} accessibilityLiveRegion="polite">
                  <SymbolView name={{ ios: 'checkmark.circle.fill', android: 'check_circle', web: 'check_circle' }} size={16} tintColor={PathoraColors.teal700} />
                  <Text style={styles.resendSent}>Code sent</Text>
                </View>
                <Text style={styles.resendCountdown} accessibilityLabel={`Resend available in ${resendSecondsRemaining} seconds`}>
                  Resend code in {formatCountdown(resendSecondsRemaining)}
                </Text>
              </View>
            ) : (
              <>
                <Text style={styles.footerText}>Did not receive a code? </Text>
                <Pressable
                  accessibilityRole="button"
                  accessibilityLabel="Request another verification code"
                  accessibilityState={{ disabled: isResendDisabled, busy: isResending }}
                  onPress={handleResend}
                  hitSlop={8}
                  disabled={isResendDisabled}>
                  <Text style={[styles.footerLink, isResendDisabled && styles.resendDisabled]}>
                    {isResending ? 'Requesting…' : 'Resend code'}
                  </Text>
                </Pressable>
              </>
            )}
          </View>
          <Text style={styles.inboxHint}>Also check your spam or promotions folder and confirm the email used to register.</Text>
        </PathoraKeyboardScrollView>
      </KeyboardAvoidingView>
    </PathoraSplitSafeArea>
  );
}

const styles = StyleSheet.create({
  flex: { flex: 1 },
  scroll: { backgroundColor: PathoraColors.paper },
  scrollContent: { flexGrow: 1, paddingHorizontal: PathoraSpacing[24], paddingBottom: PathoraSpacing[32] },
  emailCard: {
    flexDirection: 'row', alignItems: 'flex-start', gap: 12,
    padding: 16, backgroundColor: PathoraColors.surface, borderWidth: 1,
    borderColor: PathoraColors.border, borderRadius: 18, marginBottom: 12,
  },
  mailIcon: { width: 44, height: 44, borderRadius: 14, backgroundColor: PathoraColors.teal100, alignItems: 'center', justifyContent: 'center' },
  emailDetails: { flex: 1, minWidth: 0, gap: 5 },
  cardHeading: { fontFamily: PathoraFonts.en.bold, fontSize: 15, color: PathoraColors.ink900 },
  helperText: { fontFamily: PathoraFonts.en.regular, fontSize: 12.5, lineHeight: 19, color: PathoraColors.textSecondary },
  emailAddress: { fontFamily: PathoraFonts.en.bold, fontSize: 13.5, lineHeight: 21, color: PathoraColors.teal700, flexShrink: 1 },
  timerCard: { borderRadius: 16, borderWidth: 1, borderColor: '#CFE5DF', padding: 15, backgroundColor: '#F1FAF7', marginBottom: 22, gap: 11 },
  timerRow: { flexDirection: 'row', alignItems: 'center', gap: 10 },
  timerTextGroup: { flex: 1, minWidth: 0, gap: 3 },
  timerLabel: { fontFamily: PathoraFonts.en.bold, color: PathoraColors.teal700, fontSize: 10, letterSpacing: 1.1 },
  timerDescription: { fontFamily: PathoraFonts.en.medium, fontSize: 11.5, lineHeight: 17, color: PathoraColors.textSecondary },
  timerPill: { flexDirection: 'row', alignItems: 'center', gap: 5, backgroundColor: '#DCF1EA', paddingHorizontal: 10, paddingVertical: 9, borderRadius: 14 },
  timerPillExpired: { backgroundColor: '#FDECE9' },
  timerValue: { fontFamily: PathoraFonts.en.extraBold, fontSize: 17, color: PathoraColors.teal700, fontVariant: ['tabular-nums'] },
  timerValueExpired: { color: PathoraColors.error, fontSize: 13 },
  timerTrack: { height: 5, borderRadius: 4, backgroundColor: '#D5E8E1', overflow: 'hidden' },
  timerProgress: { height: '100%', backgroundColor: PathoraColors.teal600, borderRadius: 4 },
  timerProgressExpired: { backgroundColor: PathoraColors.error },
  timerHint: { fontFamily: PathoraFonts.en.regular, fontSize: 10.5, lineHeight: 15, color: PathoraColors.textSecondary },
  codeSection: { marginBottom: PathoraSpacing[20] },
  codeHeadingRow: { flexDirection: 'row', alignItems: 'center', justifyContent: 'space-between', marginBottom: 12 },
  codeLabel: { fontFamily: PathoraFonts.en.bold, fontSize: 15, color: PathoraColors.ink900 },
  codeLength: { fontFamily: PathoraFonts.en.semiBold, fontSize: 12, color: PathoraColors.textSecondary, fontVariant: ['tabular-nums'] },
  codeInputContainer: { position: 'relative', height: 60 },
  codeCells: { flexDirection: 'row', gap: 7, height: '100%' },
  codeBox: {
    flex: 1, minWidth: 0, height: '100%', borderWidth: 1.5,
    borderColor: PathoraColors.borderStrong, borderRadius: 13,
    backgroundColor: PathoraColors.surface, alignItems: 'center', justifyContent: 'center',
  },
  codeBoxFilled: { borderColor: '#A6D7CD', backgroundColor: '#F0F9F6' },
  codeBoxActive: { borderWidth: 2, borderColor: PathoraColors.teal600, backgroundColor: PathoraColors.surface },
  codeBoxError: { borderColor: PathoraColors.error },
  codeDigit: { fontFamily: PathoraFonts.en.extraBold, fontSize: 23, color: PathoraColors.ink900, fontVariant: ['tabular-nums'] },
  codeCursor: { width: 2, height: 24, borderRadius: 2, backgroundColor: PathoraColors.teal600 },
  codePlaceholder: { width: 2, height: 24 },
  codeNativeInput: {
    ...StyleSheet.absoluteFill, width: '100%', height: '100%',
    color: 'transparent', backgroundColor: 'transparent', fontSize: 20,
    // The custom digit cells render the code. Hide the native overlay on Android
    // without removing its touch target, keyboard focus or accessibility props.
    opacity: Platform.OS === 'android' ? 0 : 1,
  },
  codeHelper: { marginTop: 10, fontFamily: PathoraFonts.en.regular, fontSize: 11.5, lineHeight: 18, color: PathoraColors.textSecondary },
  submitError: { fontFamily: PathoraFonts.en.medium, fontSize: 13, lineHeight: 19, color: PathoraColors.error, marginBottom: PathoraSpacing[16] },
  verifyButton: { marginBottom: PathoraSpacing[20] },
  footer: { flexDirection: 'row', justifyContent: 'center', alignItems: 'center', flexWrap: 'wrap', gap: 2 },
  footerText: { fontFamily: PathoraFonts.en.regular, fontSize: 13.5, color: PathoraColors.textSecondary },
  footerLink: { fontFamily: PathoraFonts.en.bold, fontSize: 13.5, color: PathoraColors.teal600 },
  resendConfirmation: { alignItems: 'center', gap: 5 },
  resendSent: { fontFamily: PathoraFonts.en.bold, fontSize: 13.5, color: PathoraColors.teal700 },
  resendCountdown: { fontFamily: PathoraFonts.en.medium, fontSize: 12.5, color: PathoraColors.textSecondary, fontVariant: ['tabular-nums'] },
  resendDisabled: { color: PathoraColors.textSecondary },
  inboxHint: { fontFamily: PathoraFonts.en.regular, fontSize: 11.5, lineHeight: 18, color: PathoraColors.textSecondary, textAlign: 'center', marginTop: 10 },
});
