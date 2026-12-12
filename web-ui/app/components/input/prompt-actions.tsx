import {
  ArrowUpLeft,
  Check,
  ChevronDown,
  Columns2,
  FileCheck,
  Languages,
  ListChecks,
  ListTree,
  Palette,
  SlidersHorizontal,
  Table2,
  TextSelect,
  Zap,
} from "lucide-react";
import { useSyncExternalStore } from "react";
import { useTranslation } from "react-i18next";
import { starters } from "~/brand";
import {
  DropdownMenu,
  DropdownMenuContent,
  DropdownMenuItem,
  DropdownMenuLabel,
  DropdownMenuTrigger,
} from "../ui/dropdown-menu";

interface InsertProps {
  disabled: boolean;
  onPick: (text: string) => void;
}

export function PromptActions({ onPick, disabled }: InsertProps) {
  const { t } = useTranslation("input");
  return (
    <div className="prompt-actions" role="group" aria-label={t("prompts.title")}>
      {Object.entries(starters).map(([key, image]) => (
        <DropdownMenu key={key} modal={false}>
          <DropdownMenuTrigger asChild>
            <button type="button" className="prompt-action" disabled={disabled}>
              <img src={image} alt="" width="28" height="28" />
              {t(`prompts.${key}.name`)}
            </button>
          </DropdownMenuTrigger>
          <DropdownMenuContent
            className="prompt-choices"
            sideOffset={10}
            collisionPadding={14}
            onCloseAutoFocus={(event) => event.preventDefault()}
          >
            <DropdownMenuLabel>{t(`prompts.${key}.title`)}</DropdownMenuLabel>
            {[0, 1, 2].map((index) => (
              <DropdownMenuItem
                key={index}
                onSelect={() => onPick(t(`prompts.${key}.items.${index}.text`))}
              >
                {t(`prompts.${key}.items.${index}.label`)} <ArrowUpLeft size={16} />
              </DropdownMenuItem>
            ))}
          </DropdownMenuContent>
        </DropdownMenu>
      ))}
    </div>
  );
}

const tools = {
  proofread: FileCheck,
  translate: Languages,
  checklist: ListChecks,
  simplify: TextSelect,
  compare: Columns2,
  table: Table2,
};

export function PromptTools({ onPick, disabled }: InsertProps) {
  const { t } = useTranslation("input");
  return (
    <DropdownMenu modal={false}>
      <DropdownMenuTrigger asChild>
        <button
          type="button"
          className="tool-picker"
          disabled={disabled}
          aria-label={t("prompts.tools")}
        >
          <SlidersHorizontal size={18} />
          <span>{t("prompts.tools")}</span>
        </button>
      </DropdownMenuTrigger>
      <DropdownMenuContent
        side="top"
        align="start"
        collisionPadding={12}
        sideOffset={10}
        onCloseAutoFocus={(event) => event.preventDefault()}
      >
        <DropdownMenuLabel>{t("prompts.tools")}</DropdownMenuLabel>
        {Object.entries(tools).map(([name, Icon]) => (
          <DropdownMenuItem key={name} onSelect={() => onPick(t(`prompts.${name}.text`))}>
            <Icon /> {t(`prompts.${name}.label`)}
          </DropdownMenuItem>
        ))}
      </DropdownMenuContent>
    </DropdownMenu>
  );
}

const modes = { fast: Zap, detailed: ListTree, creative: Palette };

function subscribeMode(listener: () => void) {
  window.addEventListener("maginx:mode", listener);
  window.addEventListener("storage", listener);
  return () => {
    window.removeEventListener("maginx:mode", listener);
    window.removeEventListener("storage", listener);
  };
}

function readMode(): keyof typeof modes {
  const saved = localStorage.getItem("maginx:mode");
  return saved && Object.hasOwn(modes, saved) ? (saved as keyof typeof modes) : "fast";
}

export function ResponseMode({ disabled }: { disabled: boolean }) {
  const { t } = useTranslation("input");
  const mode = useSyncExternalStore(subscribeMode, readMode, () => "fast" as const);
  const Current = modes[mode];
  return (
    <DropdownMenu>
      <DropdownMenuTrigger asChild>
        <button
          type="button"
          className="mode-picker"
          disabled={disabled}
          aria-label={`${t("mode.title")}: ${t(`mode.${mode}.name`)}`}
        >
          <Current
            size={17}
            className="mode-icon"
            fill={mode === "fast" ? "currentColor" : "none"}
          />
          {t(`mode.${mode}.name`)} <ChevronDown size={15} />
        </button>
      </DropdownMenuTrigger>
      <DropdownMenuContent
        className="response-modes"
        side="top"
        align="end"
        sideOffset={10}
        collisionPadding={12}
      >
        <DropdownMenuLabel>{t("mode.title")} · Qwen3 0.6B</DropdownMenuLabel>
        {Object.entries(modes).map(([key, Icon]) => (
          <DropdownMenuItem
            key={key}
            onSelect={() => {
              localStorage.setItem("maginx:mode", key);
              window.dispatchEvent(new Event("maginx:mode"));
            }}
          >
            <Icon />
            <span>
              {t(`mode.${key}.name`)}
              <small>{t(`mode.${key}.description`)}</small>
            </span>
            {mode === key && <Check className="ml-auto text-primary" />}
          </DropdownMenuItem>
        ))}
      </DropdownMenuContent>
    </DropdownMenu>
  );
}
