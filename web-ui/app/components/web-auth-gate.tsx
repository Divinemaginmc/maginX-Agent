import * as React from "react";
import { useTranslation } from "react-i18next";

import { extractErrorMessage } from "~/lib/error";
import { onWebAuthRequired, requestWebAuthToken } from "~/services/api";
import { Button } from "~/components/ui/button";
import {
  Dialog,
  DialogContent,
  DialogDescription,
  DialogHeader,
  DialogTitle,
} from "~/components/ui/dialog";
import { Input } from "~/components/ui/input";
import Logo from "~/components/logo";

export function WebAuthGate() {
  const { t } = useTranslation();
  const [open, setOpen] = React.useState(false);
  const [password, setPassword] = React.useState("");
  const [submitting, setSubmitting] = React.useState(false);
  const [error, setError] = React.useState<string | null>(null);

  // The event stream and other clients can all request sign-in. Repeated events
  // should never clear a partly typed password or interrupt the sign-in request.
  React.useEffect(() => onWebAuthRequired(() => setOpen(true)), []);

  async function onSubmit(event: React.FormEvent<HTMLFormElement>) {
    event.preventDefault();
    if (submitting) return;
    if (!password.length) {
      setError(t("web_auth_gate.password_required"));
      return;
    }
    setSubmitting(true);
    setError(null);
    try {
      await requestWebAuthToken(password);
      window.location.reload();
    } catch (submitError) {
      setError(extractErrorMessage(submitError, t("web_auth_gate.unlock_failed")));
      setSubmitting(false);
    }
  }

  if (!open) return null;
  return (
    <Dialog open>
      <DialogContent
        className="phone-access gap-5 overflow-y-auto bg-card sm:max-w-sm"
        showCloseButton={false}
        onEscapeKeyDown={(event) => event.preventDefault()}
        onInteractOutside={(event) => event.preventDefault()}
      >
        <Logo />
        <DialogHeader className="text-left">
          <DialogTitle>{t("web_auth_gate.title")}</DialogTitle>
          <DialogDescription>{t("web_auth_gate.description")}</DialogDescription>
        </DialogHeader>
        <form className="space-y-3" onSubmit={onSubmit}>
          <Input
            type="password"
            className="h-12 rounded-2xl"
            value={password}
            onChange={(event) => setPassword(event.target.value)}
            aria-label={t("web_auth_gate.password_placeholder")}
            aria-invalid={Boolean(error)}
            placeholder={t("web_auth_gate.password_placeholder")}
            autoComplete="current-password"
            disabled={submitting}
          />
          {error && (
            <p role="alert" className="text-sm text-destructive">
              {error}
            </p>
          )}
          <Button
            className="h-11 w-full rounded-full text-base"
            type="submit"
            disabled={submitting}
          >
            {submitting ? t("web_auth_gate.unlocking") : t("web_auth_gate.unlock")}
          </Button>
        </form>
      </DialogContent>
    </Dialog>
  );
}
