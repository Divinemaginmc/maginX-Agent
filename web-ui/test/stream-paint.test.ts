import assert from "node:assert/strict";
import test from "node:test";
import { streamPaint } from "../app/services/stream-paint";

test("burst chunks coalesce, trailing text paints without another chunk and cancel drops queued work", () => {
  let pending: FrameRequestCallback | undefined;
  globalThis.requestAnimationFrame = (callback) => {
    assert.equal(pending, undefined);
    pending = callback;
    return 0;
  };
  globalThis.cancelAnimationFrame = () => {
    pending = undefined;
  };
  function frame(now: number) {
    const callback = pending;
    pending = undefined;
    callback?.(now);
  }
  let paints = 0;
  const stream = streamPaint(() => paints++);
  stream.schedule();
  stream.schedule();
  frame(0);
  assert.equal(paints, 1);
  stream.schedule();
  frame(16);
  assert.equal(paints, 1);
  frame(33);
  assert.equal(paints, 2);
  stream.schedule();
  stream.cancel();
  frame(99);
  assert.equal(paints, 2);
});
