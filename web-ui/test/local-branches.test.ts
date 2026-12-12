import assert from "node:assert/strict";
import test from "node:test";
import type { MessageDto, MessageNodeDto } from "../app/types";
import { changeBranch, removeSelectedMessage } from "../app/services/local-branches";

const message = (id: string): MessageDto => ({
  id,
  role: id.startsWith("q") ? "USER" : "ASSISTANT",
  createdAt: "",
  parts: [{ type: "text", text: id }],
});
const node = (id: string): MessageNodeDto => ({ id, messages: [message(id)], selectIndex: 0 });
const visible = (nodes: MessageNodeDto[]) => nodes.map((n) => n.messages[n.selectIndex].id);

test("editing a question keeps the original answer and follow-ups on the old path", () => {
  const original = [node("q1"), node("a1"), node("q2"), node("a2")];
  const edited = changeBranch(original, 0, message("q3"));
  assert.deepEqual(visible(edited), ["q3"]);
  const restored = changeBranch([...edited, node("a3")], 0, 0);
  assert.deepEqual(visible(restored), visible(original));
  assert.deepEqual(visible(changeBranch(structuredClone(restored), 0, 1)), ["q3", "a3"]);
  assert.equal(original[0].messages.length, 1);
});

test("regenerated answers keep their own continuations, including nested edits", () => {
  const initial = [node("q1"), node("a1"), node("q2"), node("a2")];
  const edited = changeBranch(initial, 2, message("q3"));
  const retry = changeBranch(edited, 1, message("a4"));
  assert.deepEqual(visible(retry), ["q1", "a4"]);
  const previous = changeBranch(retry, 1, 0);
  assert.deepEqual(visible(previous), ["q1", "a1", "q3"]);
  assert.deepEqual(visible(changeBranch(previous, 2, 0)), visible(initial));
  assert.equal(changeBranch(initial, -1, 1), initial);
  assert.equal(changeBranch(initial, 0, 9), initial);
});

test("deleting one version restores its sibling and only that sibling's follow-ups", () => {
  const initial = [node("q1"), node("a1"), node("q2"), node("a2")];
  const edited = [...changeBranch(initial, 0, message("q3")), node("a3")];
  const latest = [...changeBranch(edited, 0, message("q4")), node("a4")];
  const middle = changeBranch(latest, 0, 1);
  const after = removeSelectedMessage(middle, "q3");
  assert.deepEqual(visible(after), ["q4", "a4"]);
  assert.equal(after[0].messages.length, 2);
  assert.deepEqual(visible(changeBranch(after, 0, 0)), visible(initial));
  assert.deepEqual(visible(removeSelectedMessage(after, "q4")), visible(initial));
  assert.deepEqual(visible(middle), ["q3", "a3"]);
});

test("deleting an unbranched message preserves later messages", () => {
  const nodes = [node("q1"), node("a1"), node("q2")];
  assert.deepEqual(visible(removeSelectedMessage(nodes, "a1")), ["q1", "q2"]);
  assert.equal(removeSelectedMessage(nodes, "unknown"), nodes);
});
