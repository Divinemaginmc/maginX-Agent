import type { ConversationDto, ConversationListDto, FolderDto } from "~/types";

// Keep attachments and message bodies out of the history index. Opening the drawer
// should not require deserializing the user's entire chat history on a phone.
let database: Promise<IDBDatabase> | undefined;
function open() {
  return (database ??= new Promise<IDBDatabase>((resolve, reject) => {
    const request = indexedDB.open("maginx-chat", 1);
    request.onupgradeneeded = () => {
      for (const table of ["chats", "summaries", "folders"]) {
        request.result.createObjectStore(table, { keyPath: "id" });
      }
    };
    request.onsuccess = () => resolve(request.result);
    request.onerror = () => reject(request.error);
  }));
}

async function read<T>(table: string, id?: string): Promise<T> {
  const db = await open();
  return new Promise((resolve, reject) => {
    const store = db.transaction(table).objectStore(table);
    const request = id ? store.get(id) : store.getAll();
    request.onsuccess = () => resolve(request.result);
    request.onerror = () => reject(request.error);
  });
}

async function write(tables: string[], update: (tx: IDBTransaction) => void) {
  const db = await open();
  return new Promise<void>((resolve, reject) => {
    const tx = db.transaction(tables, "readwrite");
    tx.oncomplete = () => resolve();
    tx.onabort = () => reject(tx.error);
    update(tx);
  });
}

export const localStore = {
  chat: (id: string) => read<ConversationDto | undefined>("chats", id),
  // Yield between records instead of cloning every message and attachment at once.
  async visitChats(visit: (chat: ConversationDto) => void) {
    const db = await open();
    return new Promise<void>((resolve, reject) => {
      const request = db.transaction("chats").objectStore("chats").openCursor();
      request.onerror = () => reject(request.error);
      request.onsuccess = () => {
        const cursor = request.result;
        if (!cursor) return resolve();
        try {
          visit(cursor.value);
          cursor.continue();
        } catch (error) {
          reject(error);
        }
      };
    });
  },
  summaries: () => read<ConversationListDto[]>("summaries"),
  save: (chat: ConversationDto) =>
    write(["chats", "summaries"], (tx) => {
      // Generation is transient. Reloading mid-stream leaves a resumable user turn.
      const { messages, chatSuggestions, ...summary } = { ...chat, isGenerating: false };
      tx.objectStore("chats").put({ ...summary, messages, chatSuggestions });
      tx.objectStore("summaries").put(summary);
    }),
  remove: (id: string) =>
    write(["chats", "summaries"], (tx) => {
      tx.objectStore("chats").delete(id);
      tx.objectStore("summaries").delete(id);
    }),
  folders: () => read<FolderDto[]>("folders"),
  saveFolder: (folder: FolderDto) =>
    write(["folders"], (tx) => tx.objectStore("folders").put(folder)),
  removeFolder: (id: string) => write(["folders"], (tx) => tx.objectStore("folders").delete(id)),
};
