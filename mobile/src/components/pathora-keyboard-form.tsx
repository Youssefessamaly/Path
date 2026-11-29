import {
  createContext, forwardRef, useCallback, useContext, useEffect, useRef,
  type ComponentRef, type RefObject,
} from 'react';
import {
  Keyboard, KeyboardAvoidingView, Platform, ScrollView, TextInput, View,
  type ScrollViewInstance, type ScrollViewProps, type TextInputProps,
} from 'react-native';

type Input = ComponentRef<typeof TextInput>;
type FieldView = ComponentRef<typeof View>;
type FocusedField = { input: Input; container: FieldView | Input };
type KeyboardInputProps = TextInputProps & {
  /** Optional native reference to the full bordered field, not just its text. */
  fieldRef?: RefObject<FieldView | null>;
};
type FocusContext = {
  focus: (field: FocusedField) => void;
  blur: (input: Input) => void;
};
const FormFocus = createContext<FocusContext | null>(null);
const FIELD_GAP = 20;

/** Scroll just enough to reveal the focused field, not the entire form. */
export function focusedFieldScrollDelta(
  inputTop: number, inputHeight: number, viewportTop: number, viewportBottom: number,
): number {
  const top = viewportTop + FIELD_GAP;
  const bottom = viewportBottom - FIELD_GAP;
  if (bottom <= top || inputHeight <= 0) return 0;
  // A very tall multiline input cannot fit in its entirety. Keep its top visible;
  // the native input handles scrolling the caret within the text area.
  if (inputHeight > bottom - top) return inputTop - top;
  if (inputTop < top) return inputTop - top;
  return Math.max(0, inputTop + inputHeight - bottom);
}

/** Keep the original native TextInput props, ref and handlers intact. */
export const PathoraKeyboardTextInput = forwardRef<Input, KeyboardInputProps>(
  function PathoraKeyboardTextInput({ fieldRef, onFocus, onBlur, ...props }, ref) {
    const inputRef = useRef<Input>(null);
    const context = useContext(FormFocus);
    const attach = useCallback((input: Input | null) => {
      inputRef.current = input;
      if (typeof ref === 'function') ref(input);
      else if (ref) ref.current = input;
    }, [ref]);
    return (
      <TextInput
        {...props}
        ref={attach}
        onFocus={(event) => {
          if (Platform.OS === 'android' && inputRef.current) {
            context?.focus({ input: inputRef.current, container: fieldRef?.current ?? inputRef.current });
          }
          onFocus?.(event);
        }}
        onBlur={(event) => {
          if (Platform.OS === 'android' && inputRef.current) context?.blur(inputRef.current);
          onBlur?.(event);
        }}
      />
    );
  },
);

type Props = ScrollViewProps & {
  /** The screen already owns a KeyboardAvoidingView (including any fixed footer). */
  keyboardAvoidingParent?: boolean;
};

/** Android-only focus scrolling; iOS/web keep the original ScrollView behavior. */
export const PathoraKeyboardScrollView = forwardRef<ScrollViewInstance, Props>(
  function PathoraKeyboardScrollView({ keyboardAvoidingParent = false, ...props }, ref) {
    const scrollRef = useRef<ScrollViewInstance>(null);
    const focused = useRef<FocusedField | null>(null);
    const offset = useRef(0);
    const timer = useRef<ReturnType<typeof setTimeout> | null>(null);
    const android = Platform.OS === 'android';

    const attach = useCallback((scroll: ScrollViewInstance | null) => {
      scrollRef.current = scroll;
      if (typeof ref === 'function') ref(scroll);
      else if (ref) ref.current = scroll;
    }, [ref]);

    const cancel = useCallback(() => {
      if (timer.current !== null) clearTimeout(timer.current);
      timer.current = null;
    }, []);

    const reveal = useCallback(() => {
      if (!android) return;
      cancel();
      // Measure after the keyboard/resize animation, including when switching fields.
      timer.current = setTimeout(() => {
        timer.current = null;
        const field = focused.current;
        const scroll = scrollRef.current;
        const viewport = scroll?.getNativeScrollRef();
        if (!field || !scroll || !viewport || !field.input.isFocused()) return;
        viewport.measureInWindow((_x, top, _width, height) => {
          if (focused.current !== field || scrollRef.current !== scroll || height <= 0) return;
          field.container.measureInWindow((_ix, inputTop, _iw, inputHeight) => {
            if (focused.current !== field || scrollRef.current !== scroll || !field.input.isFocused()) return;
            const delta = focusedFieldScrollDelta(inputTop, inputHeight, top, top + height);
            if (Math.abs(delta) > 2) {
              scroll.scrollTo({ y: Math.max(0, offset.current + delta), animated: true });
            }
          });
        });
      }, 100);
    }, [android, cancel]);

    const focus = useCallback((field: FocusedField) => {
      focused.current = field;
      reveal();
    }, [reveal]);
    const blur = useCallback((input: Input) => {
      if (focused.current?.input === input) {
        focused.current = null;
        cancel();
      }
    }, [cancel]);

    useEffect(() => {
      if (!android) return;
      const shown = Keyboard.addListener('keyboardDidShow', reveal);
      const hidden = Keyboard.addListener('keyboardDidHide', cancel);
      return () => { shown.remove(); hidden.remove(); cancel(); };
    }, [android, reveal, cancel]);

    if (!android) return <ScrollView {...props} ref={attach} />;

    const scroll = (
      <FormFocus.Provider value={{ focus, blur }}>
        <ScrollView
          {...props}
          ref={attach}
          keyboardShouldPersistTaps={props.keyboardShouldPersistTaps ?? 'handled'}
          scrollEventThrottle={props.scrollEventThrottle ?? 16}
          onScroll={(event) => {
            offset.current = event.nativeEvent.contentOffset.y;
            props.onScroll?.(event);
          }}
          onLayout={(event) => {
            props.onLayout?.(event);
            if (focused.current) reveal();
          }}
        />
      </FormFocus.Provider>
    );
    if (keyboardAvoidingParent) return scroll;
    return <KeyboardAvoidingView style={{ flex: 1 }} behavior="padding">{scroll}</KeyboardAvoidingView>;
  },
);
