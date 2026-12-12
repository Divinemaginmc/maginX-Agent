import { useState } from "react";
import { ResponseMode } from "./input/prompt-actions";
import { horizon } from "~/brand";
import { Languages, Laptop, Moon, Plus, SquarePen, Sun } from "lucide-react";
import { useTranslation } from "react-i18next";
import { useTheme } from "~/components/theme-provider";
import { useCurrentAssistant } from "~/hooks/use-current-assistant";
import { useCurrentModel } from "~/hooks/use-current-model";
import { Dialog, DialogContent, DialogTitle, DialogTrigger } from "./ui/dialog";
import { useSidebar } from "./ui/sidebar";
import { UIAvatar } from "./ui/ui-avatar";
import { Switch } from "./ui/switch";
import { useSettingsStore } from "~/stores";
import Logo from "./logo";

const appearances = { light: Sun, dark: Moon, system: Laptop };

function ModelSetup() {
  const { t } = useTranslation();
  const [status, setStatus] = useState<"checking" | "installed" | "missing" | "unavailable" | null>(
    null,
  );
  async function check() {
    setStatus("checking");
    try {
      const response = await fetch("/api/local/chat", { signal: AbortSignal.timeout(8000) });
      const result = await response.json();
      if (!response.ok || typeof result.installed !== "boolean") throw new Error();
      setStatus(result.installed ? "installed" : "missing");
    } catch {
      setStatus("unavailable");
    }
  }
  return (
    <section className="model-setup">
      <div className="preference-row">
        <span>
          {t("maginx.model")}
          <strong className="block">Qwen3 0.6B</strong>
        </span>
        <ResponseMode disabled={false} />
      </div>
      <button type="button" disabled={status === "checking"} onClick={check}>
        {t("maginx.check")}
      </button>
      {status && <p role="status">{t(`maginx.${status}`)}</p>}
    </section>
  );
}

export function Preferences({ drawer = false }: { drawer?: boolean }) {
  const { t, i18n } = useTranslation();
  const { theme, setTheme } = useTheme();
  const { settings } = useCurrentAssistant();
  const { currentModel } = useCurrentModel();
  const setSettings = useSettingsStore((state) => state.setSettings);
  const display = settings?.displaySetting;
  const avatar = display?.userAvatar;
  return (
    <Dialog>
      <DialogTrigger asChild>
        <button
          type="button"
          className={drawer ? "drawer-profile" : "profile-trigger"}
          title={t("maginx.settings")}
          aria-label={t("maginx.settings")}
        >
          {avatar?.content || avatar?.url ? (
            <UIAvatar name={display?.userNickname ?? ""} avatar={avatar} />
          ) : (
            <img width="40" height="40" src={horizon} alt="" />
          )}
          {drawer && <span>{display?.userNickname || t("maginx.settings")}</span>}
        </button>
      </DialogTrigger>
      <DialogContent className="preferences sm:max-w-sm" aria-describedby={undefined}>
        <DialogTitle>{t("maginx.settings")}</DialogTitle>
        <div className="appearance" role="group" aria-label={t("conversation_sidebar.theme_mode")}>
          {Object.entries(appearances).map(([mode, Icon]) => (
            <button
              key={mode}
              type="button"
              aria-pressed={mode === theme}
              onClick={() => setTheme(mode as keyof typeof appearances)}
            >
              <Icon size={19} />
              {t(`conversation_sidebar.theme_${mode}`)}
            </button>
          ))}
        </div>
        <label className="preference-row">
          <Languages size={18} />
          {t("conversation_sidebar.language")}
          <select
            value={i18n.language}
            onChange={(event) => void i18n.changeLanguage(event.target.value)}
          >
            <option value="en-US">English</option>
            <option value="zh-CN">简体中文</option>
          </select>
        </label>
        {__STANDALONE__ && display && settings && (
          <label className="preference-row">
            {t("maginx.send_on_enter")}
            <Switch
              checked={display.sendOnEnter}
              onCheckedChange={(checked) => {
                localStorage.setItem("maginx:enter", String(checked));
                setSettings({ ...settings, displaySetting: { ...display, sendOnEnter: checked } });
              }}
            />
          </label>
        )}
        {__STANDALONE__ && display && settings && (
          <label className="preference-row">
            {t("maginx.timestamps")}
            <Switch
              checked={display.showTimestamps !== false}
              onCheckedChange={(checked) => {
                localStorage.setItem("maginx:time", String(checked));
                setSettings({
                  ...settings,
                  displaySetting: { ...display, showTimestamps: checked },
                });
              }}
            />
          </label>
        )}
        {__STANDALONE__ && <ModelSetup />}
        <div className="app-details">
          <Logo />
          {!__STANDALONE__ && currentModel && (
            <span>{currentModel.displayName || currentModel.modelId}</span>
          )}
          <p>{t(__STANDALONE__ ? "maginx.storage" : "maginx.phone")}</p>
          <a
            href="https://github.com/Divinemaginmc/maginX-Agent"
            target="_blank"
            rel="noreferrer"
            className="underline underline-offset-4"
          >
            {t("maginx.source")} · AGPL-3.0
          </a>
        </div>
      </DialogContent>
    </Dialog>
  );
}

export function ChatHeader({ title, onNewChat }: { title?: string; onNewChat: () => void }) {
  const { t } = useTranslation();
  const { toggleSidebar, open, isMobile, openMobile } = useSidebar();
  const { dark, setTheme } = useTheme();
  const switchTo = dark ? "light" : "dark";
  return (
    <header className="chat-header" data-chat={Boolean(title)}>
      <button
        type="button"
        className="header-action history-trigger"
        onClick={toggleSidebar}
        aria-label={t("maginx.history")}
        title={t("maginx.history")}
        aria-expanded={isMobile ? openMobile : open}
      >
        <svg
          width="24"
          height="24"
          viewBox="0 0 24 24"
          aria-hidden="true"
          fill="none"
          stroke="currentColor"
          strokeWidth="2"
          strokeLinecap="round"
        >
          <path d="M3 8h18M3 16h12" />
        </svg>
      </button>
      <Logo />
      {title && (
        <h1 title={title} className="chat-title">
          {title}
        </h1>
      )}
      <div className="header-actions">
        <button
          type="button"
          className="header-action theme-trigger"
          onClick={() => setTheme(switchTo)}
          title={t(`conversation_sidebar.theme_${switchTo}`)}
          aria-label={t(`conversation_sidebar.theme_${switchTo}`)}
        >
          {dark ? <Sun size={21} /> : <Moon size={21} />}
        </button>
        <button
          type="button"
          className="new-chat"
          onClick={onNewChat}
          aria-label={t("maginx.new_chat")}
        >
          <Plus className="desktop-new" size={18} />
          <SquarePen className="mobile-new" size={21} />
          <span>{t("maginx.new_chat")}</span>
        </button>
        <Preferences />
      </div>
    </header>
  );
}
