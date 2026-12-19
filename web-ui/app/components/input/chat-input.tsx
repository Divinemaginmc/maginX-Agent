import { orb } from "~/brand";
import { Dialog, DialogContent, DialogTitle } from "../ui/dialog";
import { stopReading } from "../message/read-aloud";
import * as React from "react";

import { useDictation } from "~/hooks/use-dictation";
import { PromptActions, PromptTools, ResponseMode } from "./prompt-actions";
import {
  ArrowUp,
  Clipboard,
  File,
  FileDown,
  Image,
  LoaderCircle,
  Mic,
  Plus,
  SlidersHorizontal,
  Square,
  Video,
  X,
  Zap,
} from "lucide-react";
import { useTranslation } from "react-i18next";
import { toast } from "sonner";

import { useCurrentAssistant } from "~/hooks/use-current-assistant";
import { ModelList } from "~/components/input/model-list";
import { ReasoningPickerButton } from "~/components/input/reasoning-picker";
import { SearchPickerButton } from "~/components/input/search-picker";
import { McpPickerButton } from "~/components/input/mcp-picker";
import { ExtensionPickerButton } from "~/components/input/extension-picker";
import { useSettingsStore } from "~/stores";
import { Button } from "~/components/ui/button";
import {
  DropdownMenu,
  DropdownMenuContent,
  DropdownMenuItem,
  DropdownMenuTrigger,
} from "~/components/ui/dropdown-menu";
import { Textarea } from "~/components/ui/textarea";
import { resolveFileUrl } from "~/lib/files";
import { cn } from "~/lib/utils";
import api from "~/services/api";
import type { ConversationDto, UIMessagePart, UploadFilesResponseDto } from "~/types";

export interface ChatInputProps {
  value: string;
  isHome?: boolean;
  attachments: UIMessagePart[];
  suggestions?: string[];
  conversation?: ConversationDto | null;
  draftKey?: string | null;
  ready?: boolean;
  disabled?: boolean;
  isGenerating?: boolean;
  isEditing?: boolean;
  onValueChange: (value: string) => void;
  onAddParts: (parts: UIMessagePart[]) => void;
  shouldDeleteFileOnRemove?: (part: UIMessagePart) => boolean;
  onRemovePart: (index: number, part: UIMessagePart) => Promise<void> | void;
  onSend: () => Promise<void> | void;
  onStop?: () => Promise<void> | void;
  onCancelEdit?: () => void;
  onSuggestionClick?: (suggestion: string) => void;
  onExportConversation?: (includeReasoning: boolean) => void;
  className?: string;
}

const IMAGE_UPLOAD_ACCEPT = "image/*";

async function detectUploadFile(
  file: globalThis.File,
): Promise<{ allowed: boolean; mimeType: string }> {
  const { fileTypeFromBuffer } = await import("file-type");
  const buffer = await file.slice(0, 4100).arrayBuffer();
  const detected = await fileTypeFromBuffer(buffer);

  // 无法识别 magic bytes → 文本文件 → 允许，强制 text/plain 防止 OS MIME 映射污染（如 .ts → video/mp2t）
  if (!detected) return { allowed: true, mimeType: "text/plain" };

  // 识别为图片 / 视频 / 音频 → 允许，使用 magic bytes 检测到的 MIME
  if (
    detected.mime.startsWith("image/") ||
    detected.mime.startsWith("video/") ||
    detected.mime.startsWith("audio/")
  ) {
    return { allowed: true, mimeType: detected.mime };
  }

  // 允许常见文档格式
  const ALLOWED_DOCUMENT_MIMES = new Set([
    "application/pdf",
    "application/msword",
    "application/vnd.openxmlformats-officedocument.wordprocessingml.document",
    "application/vnd.ms-excel",
    "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
    "application/vnd.ms-powerpoint",
    "application/vnd.openxmlformats-officedocument.presentationml.presentation",
  ]);
  if (ALLOWED_DOCUMENT_MIMES.has(detected.mime)) {
    return { allowed: true, mimeType: detected.mime };
  }

  // 其他可识别的二进制格式（exe、zip 等）→ 拒绝
  return { allowed: false, mimeType: detected.mime };
}

function toMessagePart(
  file: UploadFilesResponseDto["files"][number],
): UIMessagePart {
  if (file.mime.startsWith("image/")) {
    return {
      type: "image",
      url: file.url,
      metadata: { fileId: file.id },
    };
  }

  if (file.mime.startsWith("video/")) {
    return {
      type: "video",
      url: file.url,
      metadata: { fileId: file.id },
    };
  }

  if (file.mime.startsWith("audio/")) {
    return {
      type: "audio",
      url: file.url,
      metadata: { fileId: file.id },
    };
  }

  return {
    type: "document",
    url: file.url,
    fileName: file.fileName,
    mime: file.mime,
    metadata: { fileId: file.id },
  };
}

function partLabel(part: UIMessagePart, t: (key: string) => string): string {
  switch (part.type) {
    case "document":
      return part.fileName;
    case "image":
      return t("chat.attachment_image");
    case "video":
      return t("chat.attachment_video");
    case "audio":
      return t("chat.attachment_audio");
    default:
      return t("chat.attachment_file");
  }
}

function partIcon(part: UIMessagePart) {
  switch (part.type) {
    case "image":
      return <Image className="size-3.5" />;
    case "video":
      return <Video className="size-3.5" />;
    case "audio":
      return <Mic className="size-3.5" />;
    case "document":
      return <File className="size-3.5" />;
    default:
      return <File className="size-3.5" />;
  }
}

function getPartFileId(part: UIMessagePart): number | null {
  const value = part.metadata?.fileId;
  return typeof value === "number" ? value : null;
}

function hasFilesInDataTransfer(dataTransfer: DataTransfer | null): boolean {
  if (!dataTransfer) return false;
  if (dataTransfer.files.length > 0) return true;
  return Array.from(dataTransfer.items).some((item) => item.kind === "file");
}

function ChatInputInner({
  value,
  isHome,
  attachments,
  suggestions = [],
  conversation = null,
  draftKey = null,
  ready = true,
  disabled = false,
  isGenerating = false,
  isEditing = false,
  onValueChange,
  onAddParts,
  shouldDeleteFileOnRemove,
  onRemovePart,
  onSend,
  onStop,
  onCancelEdit,
  onSuggestionClick,
  onExportConversation,
  className,
}: ChatInputProps) {
  const { t } = useTranslation("input");
  const sendOnEnter = useSettingsStore(
    (state) => state.settings?.displaySetting.sendOnEnter ?? true,
  );
  const pasteLongTextAsFile = useSettingsStore(
    (state) => state.settings?.displaySetting.pasteLongTextAsFile ?? false,
  );
  const pasteLongTextThreshold = useSettingsStore(
    (state) => state.settings?.displaySetting.pasteLongTextThreshold ?? 1000,
  );
  const { currentAssistant, settings } = useCurrentAssistant();

  const modelHint = React.useMemo(() => {
    if (__STANDALONE__ || !settings) return null;
    const available = settings.providers.filter(provider => provider.enabled)
      .flatMap(provider => provider.models.filter(model => model.type === "CHAT"));
    if (!available.length) return t("model_list.setup");
    // An existing chat can override the assistant's model on the phone.
    const id = currentAssistant?.chatModelId ?? settings.chatModelId;
    return isHome && !available.some(model => model.id === id) ? t("model_list.choose") : null;
  }, [currentAssistant?.chatModelId, isHome, settings, t]);

  const quickMessages = React.useMemo(() => {
    const ids = currentAssistant?.quickMessageIds;
    const allQuickMessages = settings?.quickMessages ?? [];
    if (!Array.isArray(ids) || ids.length === 0 || allQuickMessages.length === 0) {
      return [] as QuickMessageOption[];
    }
    const idSet = new Set(ids);
    return allQuickMessages
      .filter((qm) => idSet.has(qm.id))
      .map((qm) => ({
        title: qm.title.trim() || t("chat.quick_message_default_title"),
        content: qm.content.trim(),
      }))
      .filter((item): item is QuickMessageOption => item.content.length > 0);
  }, [currentAssistant?.quickMessageIds, settings?.quickMessages, t]);

  const imageInputRef = React.useRef<HTMLInputElement | null>(null);
  const fileInputRef = React.useRef<HTMLInputElement | null>(null);
  const textareaRef = React.useRef<HTMLTextAreaElement | null>(null);
  const dictation = useDictation(draftKey);
  const [submitting, setSubmitting] = React.useState(false);
  const [uploading, setUploading] = React.useState(false);
  const [toolsOpen, setToolsOpen] = React.useState(false);
  const [uploadMenuOpen, setUploadMenuOpen] = React.useState(false);
  const [error, setError] = React.useState<string | null>(null);
  const [dragActive, setDragActive] = React.useState(false);
  const dragDepthRef = React.useRef(0);

  const isEmpty = value.trim().length === 0 && attachments.length === 0;

  const canStop = ready && Boolean(onStop) && isGenerating && !disabled;
  const canSend = ready && !isGenerating && !disabled && !isEmpty;
  const canUpload =
    ready && !disabled && !isGenerating && !uploading && !submitting;
  const canSwitchModel =
    ready && !disabled && !isGenerating && !uploading && !submitting;
  const canUseQuickMessage = ready && !disabled && !uploading && !submitting;
  const actionDisabled = submitting || uploading || (!canStop && !canSend);

  React.useEffect(() => {
    setToolsOpen(false);
  }, [draftKey]);

  React.useEffect(() => {
    if (isEditing) textareaRef.current?.focus();
  }, [isEditing]);

  function insertPrompt(prompt: string) {
    dictation.cancel();
    const separator = value && !/\s$/.test(prompt) ? "\n" : "";
    onValueChange(prompt + separator + value);
    setError(null);
    textareaRef.current?.focus();
    requestAnimationFrame(() => {
      const input = textareaRef.current;
      if (input) {
        input.focus();
        input.setSelectionRange(input.value.length, input.value.length);
      }
    });
  }

  async function pasteText() {
    try {
      const text = await navigator.clipboard.readText();
      if (!text) throw new Error();
      handleQuickMessageSelect(text);
    } catch {
      toast.info(t("chat.clipboard_failed"));
    }
  }

  React.useEffect(() => {
    if (!canUpload) {
      setUploadMenuOpen(false);
      setDragActive(false);
      dragDepthRef.current = 0;
    }
  }, [canUpload]);

  const uploadFiles = React.useCallback(
    async (fileList: FileList | globalThis.File[] | null) => {
      if (!ready || !fileList || fileList.length === 0) {
        return;
      }

      setUploading(true);
      setError(null);
      try {
        const allFiles = Array.from(fileList);
        const results = await Promise.all(
          allFiles.map(async (f) => ({ file: f, ...(await detectUploadFile(f)) })),
        );
        const uploadableFiles = results.filter((r) => r.allowed);
        const skippedFiles = results.filter((r) => !r.allowed);

        if (skippedFiles.length > 0) {
          toast.warning(
            t("chat.unsupported_file_skipped", { count: skippedFiles.length }),
          );
        }

        if (uploadableFiles.length === 0) {
          return;
        }

        const formData = new FormData();
        uploadableFiles.forEach(({ file, mimeType }) => {
          // 用 magic bytes 检测结果覆盖浏览器的 file.type，修正跨平台 MIME 歧义
          const safeFile =
            file.type !== mimeType
              ? new globalThis.File([file], file.name, { type: mimeType })
              : file;
          formData.append("files", safeFile, safeFile.name);
        });

        const response = await api.postMultipart<UploadFilesResponseDto>(
          "files/upload",
          formData,
        );
        const parts = response.files.map(toMessagePart);
        onAddParts(parts);
      } catch (uploadError) {
        const message =
          uploadError instanceof Error
            ? uploadError.message
            : t("chat.upload_failed");
        setError(message);
      } finally {
        setUploading(false);
      }
    },
    [onAddParts, ready, t],
  );

  const handlePrimaryAction = React.useCallback(async () => {
    if (actionDisabled) {
      return;
    }

    if (canSend && modelHint) {
      toast.info(modelHint);
      return;
    }
    dictation.cancel();
    setSubmitting(true);
    setError(null);

    try {
      if (canStop) {
        await onStop?.();
        return;
      }

      if (canSend) {
        setToolsOpen(false);
        await onSend();
      }
    } catch (submitError) {
      const message =
        submitError instanceof Error
          ? submitError.message
          : t("chat.send_failed");
      setError(message);
    } finally {
      setSubmitting(false);
    }
  }, [actionDisabled, canSend, canStop, modelHint, onSend, onStop, t]);

  const handleTextChange = React.useCallback(
    (event: React.ChangeEvent<HTMLTextAreaElement>) => {
      onValueChange(event.target.value);
      if (error) {
        setError(null);
      }
    },
    [error, onValueChange],
  );

  const handleQuickMessageSelect = React.useCallback(
    (content: string) => {
      if (!canUseQuickMessage || !content) {
        return;
      }

      const needLineBreak = value.length > 0 && !value.endsWith("\n");
      onValueChange(`${value}${needLineBreak ? "\n" : ""}${content}`);
      if (error) {
        setError(null);
      }
      textareaRef.current?.focus();
    },
    [canUseQuickMessage, error, onValueChange, value],
  );

  const handleSuggestionSelect = React.useCallback(
    (suggestion: string) => {
      if (!canUseQuickMessage || !suggestion) {
        return;
      }

      onSuggestionClick?.(suggestion);
      if (error) {
        setError(null);
      }
      textareaRef.current?.focus();
    },
    [canUseQuickMessage, error, onSuggestionClick],
  );

  const handleKeyDown = React.useCallback(
    (event: React.KeyboardEvent<HTMLTextAreaElement>) => {
      if (event.key !== "Enter") return;
      if (isGenerating) return;
      if (event.nativeEvent.isComposing) return;

      // 镜像逻辑：
      // sendOnEnter = true: Enter 发送，Shift+Enter 换行
      // sendOnEnter = false: Shift+Enter 发送，Enter 换行
      const shouldSend = sendOnEnter ? !event.shiftKey : event.shiftKey;
      if (!shouldSend) return;

      event.preventDefault();
      void handlePrimaryAction();
    },
    [handlePrimaryAction, isGenerating, sendOnEnter],
  );

  const handleUploadInputChange = React.useCallback(
    async (event: React.ChangeEvent<HTMLInputElement>) => {
      const files = Array.from(event.target.files ?? []);
      event.target.value = "";
      await uploadFiles(files);
    },
    [uploadFiles],
  );

  const handlePaste = React.useCallback(
    async (event: React.ClipboardEvent<HTMLTextAreaElement>) => {
      if (!canUpload) return;

      // 粘贴长文本自动转换为文件
      if (pasteLongTextAsFile) {
        const text = event.clipboardData.getData("text/plain");
        if (text.length > pasteLongTextThreshold) {
          event.preventDefault();
          const file = new globalThis.File([text], "pasted_text.txt", {
            type: "text/plain",
          });
          toast.info(t("chat.long_text_as_file"));
          void uploadFiles([file]);
          return;
        }
      }

      const files = Array.from(event.clipboardData.items)
        .filter((item) => item.kind === "file")
        .map((item) => item.getAsFile())
        .filter((file): file is globalThis.File => file !== null);

      if (files.length === 0) {
        return;
      }

      event.preventDefault();
      void uploadFiles(files);
    },
    [canUpload, pasteLongTextAsFile, pasteLongTextThreshold, t, uploadFiles],
  );

  const handleDragEnter = React.useCallback(
    (event: React.DragEvent<HTMLDivElement>) => {
      if (!canUpload || !hasFilesInDataTransfer(event.dataTransfer)) return;
      event.preventDefault();
      event.stopPropagation();
      dragDepthRef.current += 1;
      setDragActive(true);
    },
    [canUpload],
  );

  const handleDragOver = React.useCallback(
    (event: React.DragEvent<HTMLDivElement>) => {
      if (!canUpload || !hasFilesInDataTransfer(event.dataTransfer)) return;
      event.preventDefault();
      event.stopPropagation();
      event.dataTransfer.dropEffect = "copy";
      if (!dragActive) {
        setDragActive(true);
      }
    },
    [canUpload, dragActive],
  );

  const handleDragLeave = React.useCallback(
    (event: React.DragEvent<HTMLDivElement>) => {
      event.preventDefault();
      event.stopPropagation();
      dragDepthRef.current = Math.max(0, dragDepthRef.current - 1);
      if (dragDepthRef.current === 0) {
        setDragActive(false);
      }
    },
    [],
  );

  const handleDrop = React.useCallback(
    async (event: React.DragEvent<HTMLDivElement>) => {
      if (!hasFilesInDataTransfer(event.dataTransfer)) return;
      event.preventDefault();
      event.stopPropagation();
      dragDepthRef.current = 0;
      setDragActive(false);
      if (!canUpload) return;
      await uploadFiles(event.dataTransfer.files);
    },
    [canUpload, uploadFiles],
  );

  const sendHint = sendOnEnter
    ? t("chat.send_hint_enter")
    : t("chat.send_hint_newline");
  const placeholder = ready
    ? t("chat.placeholder_ready")
    : t("chat.placeholder_not_ready");

  return (
    <>
      <div className={cn("composer-area", className)}>
        <div
          className={cn("composer", dragActive && "dragging")}
          onDragEnter={handleDragEnter}
          onDragOver={handleDragOver}
          onDragLeave={handleDragLeave}
          onDrop={(event) => {
            void handleDrop(event);
          }}
        >
          {dragActive ? (
            <div className="pointer-events-none absolute inset-0 z-20 flex items-center justify-center rounded-3xl border-2 border-dashed border-primary/50 bg-background/80 px-4 text-center text-sm font-medium text-primary">
              {t("chat.drop_to_upload")}
            </div>
          ) : null}
          {isEditing ? (
            <div className="flex items-center justify-between rounded-xl border border-primary/30 bg-primary/5 px-3 py-2 text-xs">
              <span className="text-primary">{t("chat.editing_tip")}</span>
              <Button
                type="button"
                variant="ghost"
                size="sm"
                className="h-6 px-2 text-xs"
                onClick={onCancelEdit}
                disabled={submitting || uploading}
              >
                {t("chat.cancel_edit")}
              </Button>
            </div>
          ) : null}

          {suggestions.length > 0 ? (
            <div className="flex gap-2 overflow-x-auto rounded-lg px-1 py-1">
              {suggestions.map((suggestion, index) => (
                <button
                  key={`${suggestion}-${index}`}
                  type="button"
                  disabled={!canUseQuickMessage}
                  className={cn(
                    "shrink-0 rounded-lg border bg-background px-3 py-1 text-xs text-foreground transition-colors hover:bg-muted disabled:cursor-not-allowed disabled:opacity-50",
                  )}
                  onClick={() => {
                    handleSuggestionSelect(suggestion);
                  }}
                >
                  {suggestion}
                </button>
              ))}
            </div>
          ) : null}

          {attachments.length > 0 ? (
            <div className="flex max-h-[15dvh] flex-wrap gap-2 overflow-y-auto px-2 pt-1">
              {attachments.map((part, index) => {
                const key = `${part.type}-${index}`;
                return (
                  <div
                    key={key}
                    className="group inline-flex max-w-[min(100%,220px)] items-center gap-1 rounded-full border bg-background/80 px-2 py-1 text-xs"
                  >
                    {part.type === "image" ? (
                      <img
                        alt="upload"
                        className="size-5 rounded object-cover"
                        src={resolveFileUrl(part.url)}
                      />
                    ) : (
                      partIcon(part)
                    )}
                    <span className="truncate">{partLabel(part, t)}</span>
                    <button
                      aria-label={t("chat.remove")}
                      className="rounded p-0.5 text-muted-foreground hover:bg-muted hover:text-foreground"
                      onClick={async () => {
                        if (!ready || disabled || isGenerating || submitting)
                          return;

                        const fileId = getPartFileId(part);
                        if (
                          fileId != null &&
                          (shouldDeleteFileOnRemove?.(part) ?? true)
                        ) {
                          try {
                            await api.delete<{ status: string }>(
                              `files/${fileId}`,
                            );
                          } catch (deleteError) {
                            const message =
                              deleteError instanceof Error
                                ? deleteError.message
                                : t("chat.delete_attachment_failed");
                            setError(message);
                            return;
                          }
                        }

                        await onRemovePart(index, part);
                      }}
                      type="button"
                    >
                      <X className="size-3" />
                    </button>
                  </div>
                );
              })}
            </div>
          ) : null}

          {!__STANDALONE__ && (
            <div id="device-tools" className="device-tools" hidden={!toolsOpen}>
              <SearchPickerButton disabled={!canSwitchModel} />
              <McpPickerButton disabled={!canSwitchModel} />
              <ExtensionPickerButton conversation={conversation} draftKey={draftKey} disabled={!canSwitchModel} />
              <ReasoningPickerButton disabled={!canSwitchModel} />
              <QuickMessageButton quickMessages={quickMessages} disabled={!canUseQuickMessage} onSelect={content => {
                handleQuickMessageSelect(content);
                setToolsOpen(false);
              }} />
            </div>
          )}
          <Textarea
            ref={textareaRef}
            id="maginx-input"
            dir="auto"
            value={value}
            onChange={handleTextChange}
            onKeyDown={handleKeyDown}
            onPaste={event => void handlePaste(event)}
            placeholder={dictation.listening ? t("voice.listening") : placeholder}
            aria-label={placeholder}
            disabled={!ready || disabled}
            readOnly={dictation.listening}
            rows={2}
          />
          <div className="composer-toolbar">
            <div className="composer-tools">
              <input
                ref={fileInputRef} className="hidden" multiple type="file"
                accept={__STANDALONE__ ? "text/*,.md,.txt,.csv,.json,.ts,.js,.py" : undefined}
                onChange={handleUploadInputChange}
              />
              <input ref={imageInputRef} accept={IMAGE_UPLOAD_ACCEPT} className="hidden" multiple type="file" onChange={handleUploadInputChange} />
              <DropdownMenu open={uploadMenuOpen} onOpenChange={setUploadMenuOpen}>
                <DropdownMenuTrigger asChild>
                  <button type="button" className="add-file" disabled={!canUpload} aria-label={t("chat.attach")} title={t("chat.attach")}>
                    <Plus size={22} className={cn("transition-transform", uploadMenuOpen && "rotate-45")} />
                  </button>
                </DropdownMenuTrigger>
                <DropdownMenuContent side="top" align="start" sideOffset={10} collisionPadding={12}>
                  {!__STANDALONE__ && <DropdownMenuItem onSelect={() => imageInputRef.current?.click()}>
                    <Image />{t("chat.upload_image")}
                  </DropdownMenuItem>}
                  <DropdownMenuItem onSelect={() => fileInputRef.current?.click()}>
                    <File />{t(__STANDALONE__ ? "chat.text_file" : "chat.upload_document")}
                  </DropdownMenuItem>
                  <DropdownMenuItem onSelect={() => void pasteText()}>
                    <Clipboard />{t("chat.clipboard")}
                  </DropdownMenuItem>
                  {onExportConversation && <DropdownMenuItem onSelect={() => onExportConversation(false)}>
                    <FileDown />{t("chat.export_conversation")}
                  </DropdownMenuItem>}
                  {onExportConversation && !__STANDALONE__ && <DropdownMenuItem onSelect={() => onExportConversation(true)}>
                    <FileDown />{t("chat.export_conversation_with_reasoning")}
                  </DropdownMenuItem>}
                </DropdownMenuContent>
              </DropdownMenu>
              {__STANDALONE__ ? <PromptTools disabled={!canUseQuickMessage} onPick={insertPrompt} /> : (
                <button
                  type="button" className="tool-picker" aria-label={t("prompts.tools")}
                  aria-expanded={toolsOpen} aria-controls="device-tools" disabled={!canSwitchModel}
                  onClick={() => setToolsOpen(open => !open)}
                >
                  <SlidersHorizontal size={18} /><span>{t("prompts.tools")}</span>
                </button>
              )}
            </div>
            <div className="composer-controls">
              {__STANDALONE__ ? <ResponseMode disabled={!canSwitchModel} /> :
                <ModelList disabled={!canSwitchModel} className="model-picker" />}
              <button
                aria-label={t(dictation.listening ? "voice.stop" : "voice.start")}
                aria-pressed={dictation.listening}
                title={t(dictation.listening ? "voice.stop" : "voice.start")}
                type="button" className="dictate" disabled={!canUseQuickMessage}
                onClick={() => { stopReading(); dictation.toggle(value, onValueChange); }}
              >
                {dictation.listening ? <Square fill="currentColor" size={16} /> : <Mic size={21} />}
              </button>
              {dictation.listening && (
                <Dialog open onOpenChange={(open) => { if (!open) dictation.discard(onValueChange); }}>
                  <DialogContent className="voice-session" aria-describedby={undefined} showCloseButton={false}>
                    <img src={orb} alt="" />
                    <DialogTitle>{t("voice.listening")}</DialogTitle>
                    <p ref={(el) => { if (el) el.scrollTop = el.scrollHeight; }}>{value}</p>
                    <div className="flex gap-3">
                      <button type="button" onClick={() => dictation.discard(onValueChange)}>{t("voice.discard")}</button>
                      <button type="button" onClick={() => dictation.toggle(value, onValueChange)}>{t("voice.stop")}</button>
                    </div>
                  </DialogContent>
                </Dialog>
              )}
              <button
                aria-label={t(canStop ? "chat.stop" : "chat.send")}
                title={canStop ? t("chat.stop") : sendHint}
                type="button" className="send-message"
                disabled={actionDisabled}
                onClick={() => void handlePrimaryAction()}
              >
                {submitting || uploading ? <LoaderCircle size={19} className="animate-spin" /> :
                  isGenerating ? <Square size={16} fill="currentColor" /> : <ArrowUp size={24} strokeWidth={2.3} />}
              </button>
            </div>
          </div>
        </div>
        {error && <p className="composer-error" role="alert">{error}</p>}
      </div>
      {isHome && <PromptActions disabled={!canUseQuickMessage} onPick={insertPrompt} />}
    </>
  );
}

export const ChatInput = React.memo(ChatInputInner);
ChatInput.displayName = "ChatInput";

type QuickMessageOption = {
  title: string;
  content: string;
};

interface QuickMessageButtonProps {
  quickMessages: QuickMessageOption[];
  disabled?: boolean;
  onSelect: (content: string) => void;
}

function QuickMessageButton({
  quickMessages,
  disabled = false,
  onSelect,
}: QuickMessageButtonProps) {
  const { t } = useTranslation("input");
  if (quickMessages.length === 0) {
    return null;
  }

  return (
    <DropdownMenu modal={false}>
      <DropdownMenuTrigger asChild>
        <Button
          type="button"
          variant="ghost"
          size="sm"
          disabled={disabled}
          aria-label={t("injection.tab_quickmessages")}
          className="rounded-full text-muted-foreground hover:text-foreground"
        >
          <Zap className="size-4" />
        </Button>
      </DropdownMenuTrigger>
      <DropdownMenuContent className="w-[min(92vw,20rem)] max-h-64 overflow-y-auto" side="top" align="start"
        onCloseAutoFocus={event => event.preventDefault()}>
        {quickMessages.map((quickMessage, index) => {
          const key = `${quickMessage.title}-${index}`;
          return (
            <DropdownMenuItem
              key={key}
              className="items-start"
              onClick={() => {
                onSelect(quickMessage.content);
              }}
            >
              <div className="min-w-0">
                <div className="truncate text-sm font-medium">
                  {quickMessage.title}
                </div>
                <div className="text-muted-foreground mt-0.5 line-clamp-2 text-xs">
                  {quickMessage.content}
                </div>
              </div>
            </DropdownMenuItem>
          );
        })}
      </DropdownMenuContent>
    </DropdownMenu>
  );
}
