# KINGTEST Next Update — Ordered Implementation Plan

This plan is for the KINGTEST test app only. Nothing in this branch is a customer release.

## Phase 1 — Context-aware Telegram assistant
- Reuse the explicitly selected TDLib account and existing API configuration.
- Generate a suggested reply from the incoming private message and selected tone.
- Keep static auto-reply as a fallback.
- Require explicit opt-in; add per-account enable/disable and rate limits.
- Do not send an AI-generated reply until the owner has explicitly enabled that mode and confirmed its behavior in settings.

## Phase 2 — Reply schedules
- Add per-account active days and start/end times with timezone display.
- Pause/resume/delete schedules.
- Use Android WorkManager only for deferrable work; do not promise exact-minute execution.
- Keep unattended outbound sends disabled unless the owner explicitly enables the already-approved auto-reply mode.

## Phase 3 — Telegram analytics
- Show incoming message count, auto-reply count, active accounts, last activity, and recent errors.
- Derive statistics from local message history; do not upload private message contents.
- Clearly label the retention window and reset behavior.

## Phase 4 — Safety controls
- Global emergency pause and per-account pause.
- Per-account allow/deny lists for private chats.
- Cooldown and duplicate protection.
- Keep send/edit/delete/forward actions behind fresh, payload-specific confirmation.

## Phase 5 — Management dashboard
- Show API configuration status without revealing keys.
- Show Telegram connection state, app version, last sync, automation status, and recent errors.
- Provide links to permissions, schedules, analytics, and update checking.

## Delivery gates
1. Implement each phase on this branch, with tests where practical.
2. Run Gradle unit tests and assemble the APK.
3. Verify signing uses the existing KINGTEST key before treating the APK as an in-place update.
4. Test install/update, account persistence, schedule pause/resume, and emergency pause on a device.
5. Publish only after all checks pass. Never change the customer repository from this work.
