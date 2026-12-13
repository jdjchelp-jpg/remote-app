# Project memory

## Product intent & audience

- Universal TV remote control web app (demo of a native-first spec) built with Vite + React + Tailwind + lucide-react.
- Audience: a single power user with multiple TVs/streaming sticks (Samsung, Sony, Apple TV, Android TV stick, etc.) who wants honest, tested compatibility — not a "supports everything" mockup.
- Core philosophy: honesty over feature inflation. Devices discovered ≠ controllable; unsupported protocols are reported as such, never faked or silently substituted.

## Brand personality & voice

- Honest, diagnostic, engineering-forward. Trust is the product: statuses state exactly what is verified.
- Material 3 Expressive style — expressive but not gimmicky; clear hierarchy, accessible sizing.

## Visual design & UX direction

- Three views: Remote, Trackpad, Devices & Diagnostics, with a floating navigation bar shell.
- Remote: large rounded D-pad, clearly differentiated power button (long-press → power menu), tonal secondary buttons, media shortcuts.
- Two remote layouts (Compact: large D-pad + essentials; Full Classic: number pad, channel block, source, colored A/B/C/D buttons) sharing one command system, switchable via toggle.
- Honest button model: optional commands render as native / mapped / unsupported per driver, with "Show unavailable" toggle and legend.
- Trackpad: swipe surface mapping gestures to D-pad directions, tap = select, directional indicator while dragging.
- Haptic feedback + animated pressed states where the platform supports it; dynamic Android-style colors theme the UI.
- Accessibility: contrast, touch targets, screen-reader labels.

## Decisions, constraints & rationale

- Driver registry mirrors the spec's contracts: Samsung Legacy (J-series), Samsung Tizen (8001/8002), Android TV Remote v2, Fire OS LAN Remote (+ optional ADB), Vega OS (discovery-only experimental), Sony Bravia IRCC/REST, LG webOS SSAP, Apple TV MRP/Companion, Roku ECP, Vizio SmartCast (probe HTTPS 7345 and 9000, device-scoped TLS).
- Connection Doctor runs seven stages per driver: discovered → OS identified → protocol identified → pairing available → auth → commands supported → full control verified. Samsung J5200-style profiles stop at "protocol unverified"; Vega devices end as "discovered but not controllable."
- "Scan network" is simulated in the browser; real mDNS/SSDP/handshakes belong to future Kotlin/RN native builds. Driver contracts here mirror what those builds will implement.
- Network simulation seeds realistic devices (e.g., J5200, Vega stick).
- Remote Profiles persist in Supabase (auth + secure storage handled per `.bolt/prompt`); each stores driver, last IP, layout, pairing state, last diagnostics. Never store raw credentials in memory — only profile references.
- Streaming device vs. attached TV are treated as distinct control targets (controlling a stick ≠ controlling the TV's HDMI/power).
- Layout configurability should stay simple — a layout toggle, not a full editor.

## Open questions & assumptions

- Whether the web app should ever gain real local-network discovery or remain a UI/UX prototype until the native builds land.
- Exact Supabase row-level security setup and whether profiles should be per-user or device-scoped.
- How mapped buttons (e.g., colored A/B/C/D on drivers lacking them) should surface alternatives beyond the "unsupported" label.
- Assumption: pairing credential flows are simulated in the browser build; no real tokens are handled here.