import { SymbolView } from 'expo-symbols';
import { Pressable, StyleSheet } from 'react-native';

import { PathoraColors as C } from '@/constants/pathora-theme';

/** Shared accessible gear action for the existing teal profile headers. */
export function AccountSettingsButton({ onPress }: { onPress: () => void }) {
  return (
    <Pressable
      accessibilityRole="button"
      accessibilityLabel="Settings"
      accessibilityHint="Manage your account, privacy and support"
      onPress={onPress}
      hitSlop={4}
      style={({ pressed }) => [styles.button, pressed && styles.pressed]}>
      <SymbolView name={{ ios: 'gearshape', android: 'settings', web: 'settings' }}
        size={23} tintColor={C.surface} />
    </Pressable>
  );
}

const styles = StyleSheet.create({
  button: { width: 48, height: 48, borderRadius: 24, borderWidth: 1,
    borderColor: 'rgba(255,255,255,0.25)', backgroundColor: 'rgba(255,255,255,0.12)',
    alignItems: 'center', justifyContent: 'center' },
  pressed: { opacity: 0.72 },
});
