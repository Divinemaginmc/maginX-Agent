/** Browser-owned conversations for the standalone build. The Android client uses
 * the Ktor transport instead; both expose the same DTOs to the UI. */
import { streamPaint } from "./stream-paint";
import type { Options } from "ky";
import { toast } from "sonner";
import { v4 as uuid } from "uuid";
import type {
  ConversationDto,
  MessageDto,
  MessageNodeDto,
  MessageSearchResultDto,
  Settings,
  UIMessagePart,
  UploadFilesResponseDto,
} from "~/types";
import type { SSECallbacks } from "./api";
import { changeBranch, removeSelectedMessage } from "./local-branches";
import { localStore as db } from "./local-store";

const ASSISTANT = "maginx";
const MODEL = "qwen3-0.6b";
const settings: Settings = {
  assistantId: ASSISTANT,
  assistants: [{ id: ASSISTANT, name: "Maginx", tags: [] }],
  chatModelId: MODEL,
  providers: [
    {
      id: "local",
      enabled: true,
      name: "llama.cpp",
      models: [{ id: MODEL, modelId: MODEL, displayName: "Qwen3 0.6B", type: "CHAT" }],
    },
  ],
  displaySetting: {
    userNickname: "",
    showUserAvatar: false,
    showModelName: true,
    showTokenUsage: false,
    showThinkingContent: false,
    autoCloseThinking: true,
    codeBlockAutoWrap: true,
    codeBlockAutoCollapse: false,
    showLineNumbers: false,
    sendOnEnter: true,
    enableAutoScroll: true,
    fontSizeRatio: 1,
    pasteLongTextAsFile: false,
    pasteLongTextThreshold: 1000,
  },
  dynamicColor: false,
  themeId: "maginx",
  developerMode: false,
  favoriteModels: [],
  assistantTags: [],
  mcpServers: [],
  searchServices: [],
  searchServiceSelected: 0,
};

const events = new EventTarget();
const active = new Map<string, { chat: ConversationDto; controller: AbortController }>();

function emit(event: string, data: unknown) {
  events.dispatchEvent(new CustomEvent(event, { detail: data }));
}

function snapshot(chat: ConversationDto, refresh = false) {
  const time = Date.now();
  emit(`conversations/${chat.id}/stream`, {
    type: "snapshot",
    seq: time,
    conversation: chat,
    serverTime: time,
  });
  if (refresh) emit("events", { type: "invalidate", assistantId: ASSISTANT, timestamp: time });
}

export function subscribeLocal<T>(url: string, callbacks: SSECallbacks<T>, signal?: AbortSignal) {
  if (signal?.aborted) return;
  const send = (event: string, data: unknown) => callbacks.onMessage({ event, data: data as T });
  const receive = (event: Event) => {
    const data = (event as CustomEvent).detail;
    send(data.type === "invalidate" ? "conversation_list_invalidate" : data.type, data);
  };
  events.addEventListener(url, receive, { signal });
  callbacks.onOpen?.();
  if (url === "events") {
    // The first listener can be the sidebar, before the root settings effect.
    queueMicrotask(() => {
      if (signal?.aborted) return;
      const sendOnEnter = localStorage.getItem("maginx:enter") !== "false";
      send("settings", {
        ...settings,
        displaySetting: {
          ...settings.displaySetting,
          sendOnEnter,
          showTimestamps: localStorage.getItem("maginx:time") !== "false",
        },
      });
    });
  }
  signal?.addEventListener("abort", () => callbacks.onClose?.(), { once: true });
}

function titleFor(parts: UIMessagePart[]) {
  const text =
    parts.find((p) => p.type === "text")?.text ||
    parts.find((p) => p.type === "document")?.fileName;
  return text?.trim().replace(/\s+/g, " ").slice(0, 64) || "New chat";
}

function message(role: string, parts: UIMessagePart[]): MessageDto {
  return {
    id: uuid(),
    role,
    parts,
    createdAt: new Date().toISOString(),
    modelId: role === "ASSISTANT" ? MODEL : null,
  };
}

function node(msg: MessageDto): MessageNodeDto {
  return { id: uuid(), messages: [msg], selectIndex: 0 };
}

function selected(node: MessageNodeDto) {
  return node.messages[node.selectIndex];
}

function plainText(parts: UIMessagePart[]) {
  return parts
    .map((part) => {
      if (part.type === "text") return part.text;
      if (part.type === "document")
        return `${part.fileName}:\n${decodeURIComponent(part.url.slice(part.url.indexOf(",") + 1))}`;
      return "";
    })
    .join("\n\n");
}

// Stay inside the transport limit even if older turns included lengthy files.
// The engine then applies its tokenizer budget. Never clip the current question.
export function modelMessages(nodes: MessageNodeDto[]) {
  const messages = [];
  let remaining = 47_900; // JSON envelope + mode fit in the other 100 characters.
  for (const item of nodes.slice(-12).reverse()) {
    const { role, parts } = selected(item);
    const turn = { role, text: plainText(parts) };
    remaining -= JSON.stringify(turn).length + 1;
    if (remaining < 0 && messages.length) break;
    messages.unshift(turn);
  }
  return messages;
}

// The optional model is text-only. Keep text files as removable, downloadable
// attachments, and include their contents only when the user actually sends.
export async function attachText(form: FormData): Promise<UploadFilesResponseDto> {
  const source = form.getAll("files");
  if (source.length > 12) throw new Error("Choose at most 12 text files.");
  const files = await Promise.all(
    source.map(async (file, id) => {
      if (typeof file === "string" || file.type !== "text/plain" || file.size > 12000) {
        throw new Error("Choose a text or code file up to 12 KB.");
      }
      const text = await file.text();
      if (!text.trim() || text.includes("\0") || text.includes("\uFFFD"))
        throw new Error("Choose a non-empty UTF-8 text file.");
      return {
        id,
        fileName: file.name,
        size: file.size,
        mime: file.type,
        url: `data:text/plain;charset=utf-8,${encodeURIComponent(text)}`,
      };
    }),
  );
  return { files };
}

async function save(chat: ConversationDto) {
  await db.save(chat);
  snapshot(chat, true);
}

async function generate(chat: ConversationDto, previous: MessageNodeDto[]) {
  const controller = new AbortController();
  const running = { chat: { ...chat, isGenerating: true }, controller };
  active.set(chat.id, running);
  snapshot(running.chat, true);
  const reply = message("ASSISTANT", []);
  const branch = previous.length ? changeBranch(previous, 0, reply)[0] : node(reply);
  let text = "";
  const paint = streamPaint(() => {
    if (active.get(chat.id) === running) update(false);
  });
  function update(finished: boolean) {
    const msg: MessageDto = {
      ...reply,
      parts: [{ type: "text", text }],
      finishedAt: finished ? new Date().toISOString() : null,
    };
    const last = { ...branch, messages: [...branch.messages.slice(0, -1), msg] };
    running.chat = {
      ...running.chat,
      updateAt: Date.now(),
      isGenerating: !finished,
      messages: [...chat.messages, last],
    };
    snapshot(running.chat);
  }
  try {
    const messages = modelMessages(chat.messages);
    const response = await fetch("/api/local/chat", {
      method: "POST",
      headers: { "Content-Type": "application/json" },
      signal: controller.signal,
      body: JSON.stringify({ mode: localStorage.getItem("maginx:mode") ?? "fast", messages }),
    });
    if (!response.ok)
      throw new Error((await response.text()).slice(0, 200) || "Unable to start the model.");
    if (!response.headers.get("content-type")?.startsWith("text/plain")) {
      throw new Error(
        "Chat server unavailable. Start the app with npm run preview or npm run dev.",
      );
    }
    if (!response.body) throw new Error("No reply received. Try again.");
    const reader = response.body.pipeThrough(new TextDecoderStream()).getReader();
    while (true) {
      const chunk = await reader.read();
      if (chunk.done) break;
      text += chunk.value;
      paint.schedule();
    }
    if (!text.trim()) throw new Error("No reply received. Try again.");
  } catch (error) {
    if (!controller.signal.aborted)
      toast.error(error instanceof Error ? error.message : "Could not generate a reply.");
  } finally {
    paint.cancel();
    // A deleted conversation must not be resurrected by a late stream callback.
    if (active.get(chat.id) === running) {
      if (text.trim()) update(true);
      active.delete(chat.id);
      await save({
        ...running.chat,
        isGenerating: false,
        messages: text.trim() ? running.chat.messages : [...chat.messages, ...previous],
      });
    }
  }
}

async function startTurn(chat: ConversationDto, previous: MessageNodeDto[] = []) {
  const next = { ...chat, updateAt: Date.now() };
  await db.save(previous.length ? { ...next, messages: [...next.messages, ...previous] } : next);
  void generate(next, previous).catch(() =>
    toast.error("Could not save this reply on your device."),
  );
}

async function search(query: string) {
  const results: MessageSearchResultDto[] = [];
  const keyword = query.toLowerCase();
  await db.visitChats((chat) => {
    const titleMatch = chat.title.toLowerCase().includes(keyword);
    for (const node of chat.messages) {
      const message = selected(node);
      const text = plainText(message.parts);
      const index = text.toLowerCase().indexOf(keyword);
      if (index < 0 && !titleMatch) continue;
      const snippet =
        index < 0
          ? text.slice(0, 96)
          : text.slice(Math.max(0, index - 38), index) +
            `[${text.slice(index, index + query.length)}]` +
            text.slice(index + query.length, index + query.length + 55);
      results.push({
        nodeId: node.id,
        messageId: message.id,
        conversationId: chat.id,
        title: chat.title,
        updateAt: chat.updateAt,
        snippet,
      });
      break;
    }
  });
  return results.sort((a, b) => b.updateAt - a.updateAt);
}

export async function localGet(url: string, options?: Options) {
  const params = new URLSearchParams(options?.searchParams as Record<string, string>);
  if (url === "folders") return db.folders();
  if (url === "conversations/search") return search(params.get("query") ?? "");
  if (url === "conversations/paged") {
    const offset = Number(params.get("offset"));
    const end = offset + Number(params.get("limit"));
    const rows = (await db.summaries())
      .filter((row) => (row.folderId ?? "none") === params.get("folderId"))
      .sort((a, b) => Number(b.isPinned) - Number(a.isPinned) || b.updateAt - a.updateAt);
    const items = rows
      .slice(offset, end)
      .map((row) => ({ ...row, isGenerating: active.has(row.id) }));
    return { items, hasMore: end < rows.length, nextOffset: end };
  }
  const id = url.split("/")[1];
  const chat = active.get(id)?.chat ?? (await db.chat(id));
  if (!chat) throw new Error("This chat isn't saved in this browser.");
  return chat;
}

export async function localDelete(url: string) {
  const [resource, id, action, messageId] = url.split("/");
  if (resource === "files") return; // Draft files live solely in their message parts.
  if (resource === "folders") {
    const chats = (await db.summaries()).filter((c) => c.folderId === id);
    for (const chat of chats)
      await localPost(`conversations/${chat.id}/folder`, { folderId: null });
    return db.removeFolder(id);
  }
  if (resource !== "conversations" || !id) throw new Error("Unknown conversation.");
  if (action === "messages" && messageId) {
    if (active.has(id)) throw new Error("Stop the response before deleting a message.");
    const chat = await db.chat(id);
    if (chat)
      await save({
        ...chat,
        messages: removeSelectedMessage(chat.messages, messageId),
      });
    return;
  }
  if (action) throw new Error("Unknown conversation action.");
  const running = active.get(id);
  active.delete(id);
  running?.controller.abort();
  return db.remove(id);
}

type Mutation = {
  name: string;
  title: string;
  parts: UIMessagePart[];
  messageId: string;
  selectIndex: number;
  folderId: string | null;
};

export async function localPost(url: string, data: unknown) {
  const [resource, id, action, target] = url.split("/");
  const body = data as Mutation;
  const now = Date.now();
  if (resource === "folders") {
    const folder = {
      id: id || uuid(),
      assistantId: ASSISTANT,
      name: body.name,
      sortIndex: 0,
      createAt: now,
    };
    await db.saveFolder(folder);
    return folder;
  }
  const running = active.get(id);
  if (action === "stop") return running?.controller.abort();
  const chat = running?.chat ?? (await db.chat(id));
  if (action === "messages" && !target && !running) {
    const base = chat ?? {
      id,
      assistantId: ASSISTANT,
      title: titleFor(body.parts),
      messages: [],
      chatSuggestions: [],
      isPinned: false,
      createAt: now,
      updateAt: now,
      isGenerating: false,
    };
    return startTurn({ ...base, messages: [...base.messages, node(message("USER", body.parts))] });
  }
  if (!chat) throw new Error("Chat not found.");
  if (["pin", "title", "regenerate-title", "folder"].includes(action)) {
    const next = { ...chat };
    if (action === "pin") next.isPinned = !chat.isPinned;
    if (action === "title") next.title = body.title;
    if (action === "regenerate-title" && chat.messages.length)
      next.title = titleFor(selected(chat.messages[0]).parts);
    if (action === "folder") next.folderId = body.folderId;
    if (running) running.chat = next;
    return save(next);
  }
  if (running) throw new Error("Stop the response before changing this conversation.");
  if (action === "nodes") {
    const index = chat.messages.findIndex((n) => n.id === target);
    return save({ ...chat, messages: changeBranch(chat.messages, index, body.selectIndex) });
  }
  const index = chat.messages.findIndex((n) => selected(n).id === (target ?? body.messageId));
  if (index === -1) throw new Error("Message not found.");
  const current = chat.messages[index];
  const isUser = selected(current).role === "USER";
  const messages = chat.messages.slice(0, index + 1);
  if (action === "fork") {
    const conversationId = uuid();
    await save({
      ...chat,
      id: conversationId,
      messages,
      title: `${chat.title} · Branch`,
      isPinned: false,
      createAt: now,
      updateAt: now,
    });
    return { conversationId };
  }
  if (action === "messages") {
    const edited = message(selected(current).role, body.parts);
    const next = { ...chat, messages: changeBranch(chat.messages, index, edited) };
    return isUser ? startTurn(next) : save(next);
  }
  if (action === "regenerate") {
    if (!isUser) messages.pop();
    const last = messages.at(-1);
    if (!last || selected(last).role !== "USER") throw new Error("No question to regenerate from.");
    const previous = chat.messages.slice(messages.length);
    // Two user turns can be adjacent after an interruption. Keep the second one
    // on the original path instead of treating it as a prior model answer.
    if (previous.length && selected(previous[0]).role === "USER") {
      const copy = message("USER", selected(last).parts);
      return startTurn({ ...chat, messages: changeBranch(chat.messages, index, copy) });
    }
    return startTurn({ ...chat, messages }, previous);
  }
  throw new Error("This action requires a connected phone.");
}
