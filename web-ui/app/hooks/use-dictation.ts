import { useEffect, useRef, useState } from "react";
import { useTranslation } from "react-i18next";
import { toast } from "sonner";

interface Recognition {
  lang: string;
  interimResults: boolean;
  onresult: (event: { results: ArrayLike<ArrayLike<{ transcript: string }>> }) => void;
  onerror: (event: { error: string }) => void;
  onend: () => void;
  start(): void;
  stop(): void;
  abort(): void;
}

export function useDictation(draftKey: string | null) {
  const { t, i18n } = useTranslation("input");
  const original = useRef("");
  const active = useRef<Recognition | null>(null);
  const [listening, setListening] = useState(false);

  function cancel() {
    const current = active.current;
    active.current = null;
    current?.abort();
    setListening(false);
  }
  useEffect(() => cancel, [draftKey]);

  function toggle(value: string, onChange: (text: string) => void) {
    if (active.current) {
      active.current.stop();
      return;
    }
    const browser = window as Window & {
      SpeechRecognition?: new () => Recognition;
      webkitSpeechRecognition?: new () => Recognition;
    };
    const Recognizer = browser.SpeechRecognition ?? browser.webkitSpeechRecognition;
    if (!Recognizer) {
      toast.info(t("voice.unsupported"));
      return;
    }
    original.current = value;
    const recognizer = new Recognizer();
    recognizer.lang = i18n.language;
    recognizer.interimResults = true;
    recognizer.onresult = ({ results }) => {
      if (active.current !== recognizer) return;
      const speech = Array.from(results, (result) => result[0].transcript).join(" ");
      onChange([value.trimEnd(), speech].filter(Boolean).join(" "));
    };
    recognizer.onerror = ({ error }) => {
      if (active.current !== recognizer) return;
      toast.error(
        t(
          error === "not-allowed" || error === "service-not-allowed"
            ? "voice.permission"
            : "voice.failed",
        ),
      );
      cancel();
    };
    recognizer.onend = () => {
      if (active.current !== recognizer) return;
      active.current = null;
      setListening(false);
    };
    try {
      active.current = recognizer;
      recognizer.start();
      setListening(true);
    } catch {
      cancel();
      toast.error(t("voice.failed"));
    }
  }
  function discard(onChange: (text: string) => void) {
    if (!active.current) return;
    cancel();
    onChange(original.current);
  }
  return { toggle, listening, cancel, discard };
}
