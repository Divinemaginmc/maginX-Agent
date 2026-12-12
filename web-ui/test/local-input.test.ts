import assert from "node:assert/strict";
import test from "node:test";
import type { MessageNodeDto, UIMessagePart } from "../app/types";
import { attachText, modelMessages } from "../app/services/local-chat";

function upload(contents: string, type = "text/plain") {
  const form = new FormData();
  form.set("files", new File([contents], "notes.txt", { type }));
  return attachText(form);
}

function question(...parts: UIMessagePart[]): MessageNodeDto {
  return {
    id: "question",
    selectIndex: 1,
    messages: [
      {
        id: "unused",
        createdAt: "",
        role: "USER",
        parts: [{ type: "text", text: "other branch" }],
      },
      { id: "chosen", createdAt: "", role: "USER", parts },
    ],
  };
}

test("only selected messages and decoded text attachments reach the model", async () => {
  const text = "会议 at 11:00\nStairs, 100% clear";
  const { files } = await upload(text);
  const item = question({ type: "text", text: "When?" }, { type: "document", ...files[0] });
  assert.deepEqual(modelMessages([item]), [{ role: "USER", text: `When?\n\nnotes.txt:\n${text}` }]);
});

test("empty, binary and oversized files cannot become text attachments", async () => {
  await assert.rejects(upload("  "));
  await assert.rejects(upload("a\0b"));
  await assert.rejects(upload("image", "image/png"));
  await assert.rejects(upload("X".repeat(12_001)));
});

test("drop old context at turn boundaries, never truncate a new question", () => {
  const old = question({ type: "text", text: "small" });
  const big = question({ type: "text", text: "a".repeat(48_000) });
  assert.deepEqual(modelMessages([old, big, old]), [{ role: "USER", text: "small" }]);
  assert.equal(modelMessages([old, big])[0].text.length, 48_000);
  assert.equal(modelMessages(Array(18).fill(old)).length, 12);
});
