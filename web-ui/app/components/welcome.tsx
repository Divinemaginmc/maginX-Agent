import { memo } from "react";
import { useTranslation } from "react-i18next";
import { orb, wave } from "~/brand";

function Sparkle({ className }: { className: string }) {
  return (
    <svg className={className} viewBox="0 0 24 24" fill="currentColor">
      <path d="M11.23 1c.2-.92 1.34-.92 1.54 0C14.2 8 16 9.8 23 11.23c.92.2.92 1.34 0 1.54C16 14.2 14.2 16 12.77 23c-.2.92-1.34.92-1.54 0C9.8 16 8 14.2 1 12.77c-.92-.2-.92-1.34 0-1.54C8 9.8 9.8 8 11.23 1Z" />
    </svg>
  );
}

export const Welcome = memo(function Welcome() {
  const { t } = useTranslation("page");
  return (
    <div className="welcome">
      <div className="maginx-sky" aria-hidden="true">
        <img alt="" src={wave} className="particle-wave" />
        <div className="companion">
          <Sparkle className="glint glint-left" />
          <Sparkle className="glint glint-right" />
          <Sparkle className="glint glint-little" />
          <i className="mote mote-left" />
          <i className="mote mote-right" />
          <img src={orb} width="150" height="150" alt="" fetchPriority="high" />
        </div>
      </div>
      <h1>
        {t("conversations.welcome_prompt")}
        <span>{t("conversations.today")}</span>
      </h1>
    </div>
  );
});
