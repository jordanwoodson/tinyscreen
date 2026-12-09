# Design: Tinyscreen

Status: draft, not yet confirmed

## Product

Unofficial native Android client for `destiny.gg/bigscreen` (live stream, embeds, VODs, DGG chat, whispers, and platform chats). Built primarily for daily multi-hour viewing on the Pixel 11 Pro Fold (cover screen, unfolded flat, tabletop/book half-open) and Android 12+ phones and tablets. It is a dense, real-time media + chat tool — never a marketing page.

## Signature

A dark-first, high-contrast video-first canvas paired with dense, IRC-heritage DGG chat where every layout transition (portrait, landscape, unfolded side-by-side/stacked, tabletop, PiP, overlays) moves the same live video and chat slots seamlessly without reloading. Supports Dark (default), Light, Auto (system) and Scheduled day/night modes across curated light/dark colour palettes.

## Tokens

Defined in code at: `ui/theme/Theme.kt` (`TinyscreenTheme`, `colorSchemeFor`, `LocalChatPalette`, `LocalBadgePalette`, `LocalIsDarkTheme`), `chat/ui/ChatLineView.kt`, and `ui/StreamPanel.kt` (`BadgeTone`).

Theme modes: `Dark` (default), `Light`, `Auto (system)`, `Scheduled` (default dark 20:00–07:00), plus `Pure black` OLED override whenever dark is active.
Palettes (each with dark + light schemes): `Material You` (Dynamic), `DGG Classic`, `Nord`, `Warm`, `Rose`, `Emerald`, `High contrast`.

```yaml
colors_dark_dgg:
  background: "#111111"        # default app backdrop (pureBlack: "#000000")
  surface: "#151618"           # elevated sheets and bars
  surfaceContainerLowest: "#0B0B0C"  # chat stream backdrop
  surfaceContainerLow: "#17181A"     # stream details, strips, input bar
  surfaceContainer: "#1B1C1F"        # cards, pinned strip, polls, own message bg
  surfaceContainerHigh: "#232427"    # input pill, chips, buttons
  surfaceContainerHighest: "#2D2E32" # selected pills, dividers, progress tracks
  primary: "#4FA3FF"           # DGG blue accent
  secondary: "#FFC531"         # gold highlight / spotlight / sub-only lock
  tertiary: "#53FC18"          # Kick green accent
  chatText: "#B9B9B9"          # body messages
  chatBright: "#DEDEDE"        # highlights, own messages, mentions
  chatLink: "#02C2FF"          # clickable URLs and embed icons
  chatGreen: "#6CA528"         # greentext
  chatHighlightBg: "#06263E"   # mentioned/highlighted row backdrop
  liveRed: "#E53935"           # LIVE chip & active badge tone
  error: "#FF8A80"             # chat errors & destructive actions
colors_light_dgg:
  background: "#F5F6F8"
  surfaceContainerLowest: "#FFFFFF"  # chat stream backdrop
  surfaceContainerLow: "#F0F2F6"     # stream details, strips, input bar
  surfaceContainer: "#E9ECF2"        # cards, pinned strip, polls, own message bg
  surfaceContainerHigh: "#E1E5ED"    # input pill, chips, buttons
  surfaceContainerHighest: "#D7DCE6" # selected pills, dividers, progress tracks
  primary: "#0B61B8"
  secondary: "#8C6200"
  chatText: "#262A30"
  chatBright: "#0E1116"
  chatLink: "#006BC2"
  chatGreen: "#356E0C"
  chatHighlightBg: "#D4EBFF"
  error: "#BA1A1A"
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
- **No decorative shadows:** Hierarchy uses tonal surface containers (`surfaceContainerLowest` → `Highest`) and crisp 1dp `outlineVariant` borders/dividers (including a 1dp divider separating stream chrome from the chat bar in portrait/landscape).
- **Single selection colour language:** Selected navigation items, filter chips, theme swatches, and tonal buttons use `primaryContainer`/`onPrimaryContainer` (with a 1dp `primary` border on chips); `secondary` gold is reserved for spotlight/sub-only accents and swatches.
- **Paid-event chips:** the tier colour is an accent only (1dp border and an 8dp dot), passed through `accentOn()` so it keeps ≥3:1 against the bar in every theme; the name is always `chatBright`. Never put text in a raw tier colour (`#2ADDC8` on Light is unreadable).
- **Seamless list surfaces:** `ListItem` inside `Scaffold`, `AlertDialog`, and `ModalBottomSheet` uses `Color.Transparent` so lists never leave a mismatched surface rectangle against their parent container.
- **Breakpoints:** `<600dp` smallest width = Phone (`Portrait` / `Landscape`); `≥600dp` = Unfolded (`Beside` default, `Stacked` optional or tabletop hinge); `≥720dp` width = Two-pane Settings. Readable forms/lists cap at `640dp` centered.
- **Top-embed counts:** an embed link's number is the stream's own viewer count from its platform (eye icon, grouped digits, the same number as the `N Viewers` badge), shown only while it is live; never the chat's "N watching" count, which reads as a wrong viewer count (Jordan, 2026-12-09). The list keeps chat's order, so the numbers can run out of order.
- **Chat tab strip:** every chat tab stays in sight. When the labels don't fit, the tabs that aren't open shrink to their icons; when even those don't fit beside Whispers and Users, those two move into ⋮ (an unread dot shows on it). Widths are measured at the current font size, counting each tab's 48dp touch target.
- **Touch targets:** Compact visual badges/chips preserve ≥40–48dp touch targets (`minimumInteractiveComponentSize` / `heightIn(min = 40.dp)`).
- **Video player HUD & presets:** Customizable quick-action overlay buttons (40dp icon targets, 6dp pill chips) and one-tap control presets (`Xtra Pro`, `Live stream`, `VOD & catch-up`, `Minimal`, `Bedtime & audio`, plus user-saved presets) sit in both the player settings sheet and Settings → Playback. Optional monospace translucent Stats HUD (`Color.Black` at 72% alpha, 1dp 14% white border) pins top-left without blocking gestures.
- **Normal & Unfolded UI layout presets:** Separate customizable layout profiles for **Normal (phone/cover)** (`Default`, `Cinema`, `Chat focus`, `One-handed`, `Stream info`) and **Unfolded (inner screen/tablet)** (`Default`, `Theater`, `Stacked hub`, `Cinema split`, `Chat heavy`, `Left-handed`), plus user-saved custom presets for each mode. Each preset card pairs a compact wireframe schematic with tonal surface tokens and `primaryContainer`/`primary` selection state; accessible live via the chat bar's `Layout & presets` sheet and Settings → Layout and appearance. Supports video proportion, details/browse pane visibility, chat side & width, chat bar position (`Top`/`Bottom`), inline action visibility, and chat row density (`Compact`/`Normal`/`Comfortable`).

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
