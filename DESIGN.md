# Design: Tinyscreen

Status: draft, not yet confirmed

## Product

Unofficial native Android client for `destiny.gg/bigscreen` (live stream, embeds, VODs, DGG chat, whispers, and platform chats). Built primarily for daily multi-hour viewing on the Pixel 11 Pro Fold (cover screen, unfolded flat, tabletop/book half-open) and Android 12+ phones and tablets. It is a dense, real-time media + chat tool — never a marketing page.

## Signature

A dark, high-contrast video-first canvas paired with dense, IRC-heritage DGG chat where every layout transition (portrait, landscape, unfolded side-by-side/stacked, tabletop, PiP, overlays) moves the same live video and chat slots seamlessly without reloading.

## Tokens

Defined in code at: `ui/theme/Theme.kt` (`DggDark`, `TinyscreenTheme`) and `chat/ui/ChatLineView.kt` (`ChatColors`), `ui/StreamPanel.kt` (`BadgeTone`).

```yaml
colors:
  background: "#111111"        # default app backdrop (pureBlack: "#000000")
  surface: "#151618"           # elevated sheets and bars
  surfaceContainerLowest: "#0B0B0C"  # chat stream backdrop
  surfaceContainerLow: "#17181A"     # stream details, strips, input bar
  surfaceContainer: "#1B1C1F"        # cards, pinned strip, polls, own message bg
  surfaceContainerHigh: "#232427"    # input pill, chips, buttons
  surfaceContainerHighest: "#2D2E32" # selected pills, dividers, progress tracks
  primary: "#4FA3FF"           # DGG blue accent (dynamicColor overrides on Android 12+)
  secondary: "#FFC531"         # gold highlight / spotlight / sub-only lock
  tertiary: "#53FC18"          # Kick green accent
  chatText: "#B9B9B9"          # body messages
  chatBright: "#DEDEDE"        # highlights, own messages, mentions
  chatLink: "#02C2FF"          # clickable URLs and embed icons
  chatGreen: "#6CA528"         # greentext
  chatHighlightBg: "#06263E"   # mentioned/highlighted row backdrop
  liveRed: "#E53935"           # LIVE chip & active badge tone
  error: "#FF8A80"             # chat errors & destructive actions
typography:
  chatMessage: { fontSize: "13.5sp * scale", lineHeight: 1.43 }
  streamTitle: { style: "Material3 titleSmall" }
  badgesAndChips: { fontSize: "11-12sp", fontWeight: "Medium/Bold" }
  sectionHeaders: { style: "Material3 labelMedium/titleSmall" }
spacing:
  tight: "4-6dp"               # chip gaps, chat row vertical padding (2dp)
  standard: "8-12dp"           # panel/sheet horizontal padding
  comfortable: "16dp"          # dialogs, settings rows, sheet headers
rounded:
  badge: "6dp"
  chipAndCard: "8-12dp"
  inputPill: "18-20dp"
motion:
  overlayEnter: { duration: "150-200ms", easing: "fade + subtle vertical slide" }
  overlayExit: { duration: "120ms", easing: "fade + subtle vertical slide" }
```

## Composition

- **Dense & ordered:** Video sits flush under the status bar on pure `#000000`; stream details and chat strips stay compact (38–44dp) so maximum height goes to video and chat lines.
- **No decorative shadows:** Hierarchy uses tonal surface containers (`surfaceContainerLowest` → `Highest`) and crisp 1dp `outlineVariant` borders/dividers.
- **Breakpoints:** `<600dp` smallest width = Phone (`Portrait` / `Landscape`); `≥600dp` = Unfolded (`Beside` default, `Stacked` optional or tabletop hinge); `≥720dp` width = Two-pane Settings. Readable forms/lists cap at `640dp` centered.
- **Touch targets:** Compact visual badges/chips preserve ≥40–48dp touch targets (`minimumInteractiveComponentSize` / `heightIn(min = 40.dp)`).

## Voice

Plain, direct, terse — never verbose marketing copy.
- Buttons: `"Close Embed"`, `"Change Platform"`, `"Chat only"`, `"Back to the latest"`, `"Reload stream"`.
- Errors: `"Can't play this right now"`, `"Disconnected — tap to reconnect"`, `"No settings match \"...\"."`.
- Empty states: `"No Embeds"`, `"Recently watched videos will appear here."`.

## Never

- Never add light mode as default or break Pure Black OLED mode; Tinyscreen is dark-first.
- Never replace `movableContentOf` layouts with `Scaffold`/`BoxWithConstraints` wrappers that cause playback or WebView reloads on rotation/fold.
- Never clutter the portrait start screen with extra persistent bars that steal chat height; keep secondary discovery in sheets/drawers/unfolded panes.
- Never hardcode one-off surface greys when a `MaterialTheme.colorScheme.surfaceContainer*` token fits.

## References

- `screenshots/reference/start_phone.png`, `screenshots/reference/start_unfolded.png`, `screenshots/reference/start_cover.png`, `screenshots/reference/settings_unfolded.png`, `screenshots/reference/embed_phone.png`.
