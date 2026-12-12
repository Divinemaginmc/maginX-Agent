// Keep the complete response outside the UI. Publish at most once per frame,
// with a modest cap for expensive Markdown, even when chunks arrive in bursts.
export function streamPaint(paint: () => void) {
  let frame: number | undefined;
  let last = -Infinity;
  function tick(now: number) {
    if (now - last < 32) {
      frame = requestAnimationFrame(tick);
      return;
    }
    frame = undefined;
    last = now;
    paint();
  }
  return {
    schedule() {
      frame ??= requestAnimationFrame(tick);
    },
    cancel() {
      if (frame !== undefined) cancelAnimationFrame(frame);
      frame = undefined;
    },
  };
}
