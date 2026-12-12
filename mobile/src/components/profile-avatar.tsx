import { Image } from 'expo-image';
import { useState } from 'react';
import { Pressable, StyleSheet, Text, View } from 'react-native';
import type { StyleProp, ViewStyle } from 'react-native';

import { PathoraColors, PathoraFonts } from '@/constants/pathora-theme';
import { photoImageSource } from '@/lib/api';

type Props = {
  initials: string;
  photoUrl?: string | null;
  token?: string | null;
  size?: number;
  company?: boolean;
  onPress?: () => void;
  accessibilityLabel?: string;
  style?: StyleProp<ViewStyle>;
};

/** Single initials fallback shared by all student and company photo placements. */
export function ProfileAvatar({
  initials,
  photoUrl,
  token,
  size = 48,
  company = false,
  onPress,
  accessibilityLabel,
  style,
}: Props) {
  const [imageState, setImageState] = useState({ photoUrl, token, failed: false });
  // Reset the failure state when the image identity changes, before rendering it.
  const identityChanged = imageState.photoUrl !== photoUrl || imageState.token !== token;
  if (identityChanged) {
    setImageState({ photoUrl, token, failed: false });
  }
  const failed = !identityChanged && imageState.failed;

  let source: ReturnType<typeof photoImageSource> | null = null;

  if (photoUrl && !failed) {
    try {
      source = photoImageSource(photoUrl, token);
    } catch (error) {
      if (__DEV__) {
        console.error('[PATH profile image URL]', {
          photoUrl,
          error: error instanceof Error ? error.message : String(error),
        });
      }
      source = null;
    }
  }

  const radius = company ? Math.round(size * 0.27) : Math.round(size / 2);

  const avatar = (
    <View
      style={[
        styles.frame,
        {
          width: size,
          height: size,
          borderRadius: radius,
          backgroundColor: company ? PathoraColors.teal100 : PathoraColors.teal700,
        },
        style,
      ]}>
      {source ? (
        <Image
          key={photoUrl ?? 'profile-photo'}
          source={source}
          style={[StyleSheet.absoluteFill, { width: size, height: size }]}
          contentFit={company ? 'contain' : 'cover'}
          cachePolicy={company ? 'memory-disk' : 'memory'}
          transition={100}
          onError={(event) => {
            if (__DEV__) {
              console.error('[PATH profile image load failed]', {
                photoUrl,
                error: event.error,
              });
            }
            setImageState((current) =>
              current.photoUrl === photoUrl && current.token === token
                ? { ...current, failed: true }
                : current,
            );
          }}
          accessibilityLabel={
            accessibilityLabel || (company ? 'Company logo' : 'Profile photo')
          }
        />
      ) : (
        <Text
          style={[
            styles.initials,
            {
              fontSize: size * 0.33,
              color: company ? PathoraColors.teal700 : '#FFFFFF',
            },
          ]}>
          {initials || '?'}
        </Text>
      )}
    </View>
  );

  return onPress ? (
    <Pressable
      accessibilityRole="button"
      accessibilityLabel={accessibilityLabel || 'Preview profile photo'}
      onPress={onPress}
      hitSlop={6}>
      {avatar}
    </Pressable>
  ) : (
    avatar
  );
}

const styles = StyleSheet.create({
  frame: {
    borderWidth: 1,
    borderColor: 'rgba(20, 90, 78, 0.12)',
    alignItems: 'center',
    justifyContent: 'center',
    overflow: 'hidden',
  },
  initials: {
    fontFamily: PathoraFonts.en.extraBold,
  },
});
