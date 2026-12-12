import { createContext, useCallback, useContext, useRef, useState, type ReactNode } from "react";
import { useTranslation } from "react-i18next";
import { Button } from "./ui/button";
import { Dialog, DialogContent, DialogFooter, DialogTitle } from "./ui/dialog";
import { Input } from "./ui/input";

interface Request {
  title: string;
  initialValue?: string;
  confirmLabel?: string;
  destructive?: boolean;
}

type Answer = string | null;
type Ask = (request: Request) => Promise<Answer>;
const Context = createContext<Ask | null>(null);

/** Browser prompt()/confirm() can be blocked in an embedded mobile browser. */
export function ActionDialogProvider({ children }: { children: ReactNode }) {
  const { t } = useTranslation();
  const [request, setRequest] = useState<Request | null>(null);
  const resolve = useRef<(answer: Answer) => void>(undefined);
  const ask = useCallback<Ask>(
    (value) =>
      new Promise((done) => {
        resolve.current?.(null);
        resolve.current = done;
        setRequest(value);
      }),
    [],
  );
  function finish(answer: Answer) {
    resolve.current?.(answer);
    resolve.current = undefined;
    setRequest(null);
  }
  return (
    <Context.Provider value={ask}>
      {children}
      {request && (
        <Dialog
          open
          onOpenChange={(open) => {
            if (!open) finish(null);
          }}
        >
          <DialogContent
            className="overflow-y-auto sm:max-w-sm"
            aria-describedby={undefined}
            showCloseButton={false}
          >
            <form
              className="grid gap-5"
              onSubmit={(event) => {
                event.preventDefault();
                const input = new FormData(event.currentTarget).get("value");
                finish(input === null ? "ok" : input.toString().trim());
              }}
            >
              <DialogTitle>{request.title}</DialogTitle>
              {request.initialValue !== undefined && (
                <Input
                  name="value"
                  aria-label={request.title}
                  defaultValue={request.initialValue}
                  maxLength={140}
                  autoFocus
                  onFocus={(event) => event.target.select()}
                  required
                  pattern=".*\S.*"
                />
              )}
              <DialogFooter className="flex-row justify-end">
                <Button variant="ghost" type="button" onClick={() => finish(null)}>
                  {t("maginx.cancel")}
                </Button>
                <Button variant={request.destructive ? "destructive" : "default"} type="submit">
                  {request.confirmLabel ??
                    t(request.destructive ? "maginx.confirm_delete" : "maginx.save")}
                </Button>
              </DialogFooter>
            </form>
          </DialogContent>
        </Dialog>
      )}
    </Context.Provider>
  );
}

export function useActionDialog() {
  const ask = useContext(Context);
  if (!ask) throw new Error("ActionDialogProvider is missing");
  return ask;
}
