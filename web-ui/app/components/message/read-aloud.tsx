import { useEffect, useRef, useState } from "react";
import { Square, Volume2 } from "lucide-react";
import { useTranslation } from "react-i18next";
import { toast } from "sonner";
import type { MessageDto } from "~/types";
import { Button } from "../ui/button";

// Only the current owner may cancel playback when its message unmounts.
let owner: (() => void) | null = null;
export function stopReading() {
  if (!owner) return;
  owner();
  window.speechSynthesis.cancel();
}

export function ReadAloud({ message }: { message: MessageDto }) {
  const { t, i18n } = useTranslation("input");
  const current = useRef<(() => void) | null>(null);
  const [playing, setPlaying] = useState(false);
  useEffect(
    () => () => {
      if (current.current === owner) stopReading();
    },
    [message.id],
  );
  if (typeof window === "undefined" || !window.speechSynthesis) return null;
  if (!message.parts.some((p) => p.type === "text" && p.text.trim())) return null;
  const label = t(playing ? "voice.silence" : "voice.read");
  function toggle() {
    stopReading();
    if (playing) return;
    const text = message.parts
      .filter((p) => p.type === "text")
      .map((p) => p.text)
      .join("\n");
    const speech = new SpeechSynthesisUtterance(text);
    speech.lang = i18n.language;
    current.current = owner = finish;
    function finish() {
      if (owner !== finish) return;
      owner = null;
      setPlaying(false);
    }
    speech.onend = finish;
    speech.onerror = () => {
      if (owner === finish) toast.error(t("voice.playback_failed"));
      finish();
    };
    setPlaying(true);
    window.speechSynthesis.speak(speech);
  }
  return (
    <Button
      size="icon-xs"
      variant="ghost"
      type="button"
      aria-label={label}
      title={label}
      onClick={toggle}
    >
      {playing ? <Square fill="currentColor" /> : <Volume2 />}
    </Button>
  );
}
