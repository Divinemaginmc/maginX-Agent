import type { MessageDto, MessageNodeDto } from "~/types";

// Only the selected path is rendered and sent to the model. Other paths live on
// their fork point in IndexedDB, not in a second copy of the entire conversation.
interface LocalNode extends MessageNodeDto {
  continuations?: Record<string, MessageNodeDto[]>;
}

export function changeBranch(
  nodes: MessageNodeDto[],
  index: number,
  target: MessageDto | number,
): MessageNodeDto[] {
  const node: LocalNode | undefined = nodes[index];
  if (!node) return nodes;
  const messages = typeof target === "number" ? node.messages : [...node.messages, target];
  const selectIndex = typeof target === "number" ? target : messages.length - 1;
  if (!messages[selectIndex] || selectIndex === node.selectIndex) return nodes;

  const continuations = { ...node.continuations };
  if (nodes.length > index + 1) {
    continuations[node.messages[node.selectIndex].id] = nodes.slice(index + 1);
  }
  return [...nodes.slice(0, index), ...restore({ ...node, messages, selectIndex, continuations })];
}

// Deleting one version must not discard all of its siblings or attach the
// deleted version's follow-ups to a different question.
export function removeSelectedMessage(
  nodes: MessageNodeDto[],
  messageId: string,
): MessageNodeDto[] {
  const index = nodes.findIndex((node) => node.messages[node.selectIndex].id === messageId);
  if (index < 0) return nodes;
  const node: LocalNode = nodes[index];
  if (node.messages.length === 1) return nodes.filter((_, i) => i !== index);
  const messages = node.messages.filter((message) => message.id !== messageId);
  const selectIndex = Math.min(node.selectIndex, messages.length - 1);
  return [...nodes.slice(0, index), ...restore({ ...node, messages, selectIndex })];
}

function restore(node: LocalNode): MessageNodeDto[] {
  const id = node.messages[node.selectIndex].id;
  const continuations = { ...node.continuations };
  const following = continuations[id] ?? [];
  delete continuations[id];
  const next: LocalNode = { ...node, continuations };
  return [next, ...following];
}
