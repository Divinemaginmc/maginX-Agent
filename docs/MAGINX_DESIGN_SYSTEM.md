# MAGINX SIGNATURE · maginx-Agent

A friendly, intelligent companion. One focal point per screen. Aim for tactile, expressive mobile interactions and editorial restraint. Simplicity is not emptiness. Preserve the native Kotlin / Compose app and the companion web client; neither is a mockup for the other.

## Reference contract

The design checkpoint is `f34bdb02ad7bb02a94135532a2587f2c42f7fece` above `3f34f07a9371b68e3b23bab787cbafa7877059a0`. Compare with [welcome](img/maginx-welcome.webp) and [conversation](img/maginx-chat.webp). Start with `MaginxWelcome.kt`, `MaginxTheme.kt`, `ChatPage.kt`, `ChatInput.kt`, `web-ui/app/maginx.css`, `web-ui/public/maginx.svg`, and `app/src/main/res/drawable-nodpi/maginx_*.webp`. Do not redraw the folded ribbon M or replace the cobalt companion, luminous wave or starter art with generic symbols.

| Role | Light | Dark |
|---|---|---|
| Background | #FCFDFF | #0E111B |
| Surface | #FFFFFF | #191F30 |
| Raised | #EDF2FB | #20283D |
| Primary | #345FF5 | #92AEFF |
| Text | #151928 | #F1F4FF |
| Secondary text | #5D6780 | #A5AFC6 |
| Border | #DFE5F3 | #303852 |

Google Sans Flex for UI, JetBrains Mono for code. Use optical spacing, 48 dp touch targets, precise alignment, gentle tonal separation and room for translations. No decorative dashboards, emoji icons, gratuitous outlines, neon or blurred glass. Keep the welcome greeting, collectible pen, bulb, code tile, document and calendar distinct from the quiet reading surface. Composer stays reachable above the keyboard. Honor user themes, bubbles, density and wallpaper.

## Artwork and motion

Use individual transparent WebPs, cropped to clean silhouettes. A glossy spherical companion with two luminous pill eyes, not a humanoid robot. Studio light upper left, soft rim, polished ceramic, rounded shapes, plausible glass, cobalt and restrained violet reflections. Check both backgrounds at actual phone size. The processor and lock mean on-device inference; cloud means connected providers; microphone, journal, folder and palette mean voice, memory, workspaces and appearance. Reuse these for relevant empty states. Pre-render complex lighting. Never animate a full-screen shader to suggest activity.

Use 180–280 ms ordinary transitions, spring press feedback, restrained haptics for deliberate actions, and a slower layer-only breath while active. Respect system motion scale. No invented audio amplitude, fake typing, forced autoscroll or idle polling. Voice labels and live transcripts reflect the controller. Minimize keeps the live session visible in chat; End stops it. Respect background shutdown and permissions.

## Engineering review

- Preserve drafts, attachments, selected branches, tools, provider choice and storage. Setup opens real editors, never installs or enables a model implicitly. Distinguish configured from verified connectivity. Local inference does not imply that tools or speech are offline.
- Measure cold start, long Markdown streams, keyboard and drawer jank on a physical phone. Avoid per-token history scans, offscreen collectors and periodic parsing. Conflate presentation only, never model data. Verify the final chunk and cancellation.
- Check narrow phones, large fonts, RTL, dark/light, reduced motion, search, pins and interrupted streams. Test both web transports and native unit tests. Record actual results separately from planned checks.
- Commit milestones on the working branch. Preserve licenses, submodule pins and the APK workflow. Only run the authorized test build; verify tests, signatures and checksums. No main overwrite, merge or release.

## Compact Android revision · VELOCITY 218

- Keep the ribbon M and the two-tone Magin X wordmark. One masked light sweep on entry; never a continuous shimmer. Black canvas, graphite surfaces, white text and blue `#609BFF` in dark mode. Keep existing theme choices and the rendered companion.
- Drawer order: Projects, Images, Library, Magin X, Explore, recent history. Chat stays pinned to the footer. Magin X owns model/provider setup; Explore owns tools and connections. Exclude relocated destinations from both settings layouts and their search results. Preserve old chats and assistant IDs rather than deleting legacy records.
- Keyboard focus does not open an extra toolbar. Show Ask Magin for an empty conversation and Reply to Magin after the first message. Check dictation, live voice permissions, attachments, typing, send, stop, editing and long drafts on a small device.
- Account appearance is device-only, keyed by the exact authenticated subject. It is not a database access policy. Do not hand a shared installation to a second user. Before enabling mandatory ownership, verify inbox recovery, offline/revoked sessions, background jobs, web access, Quick Chat, notifications, shared intents, backup restoration and upgrade rollback against an isolated test workspace. No silent data migration.
