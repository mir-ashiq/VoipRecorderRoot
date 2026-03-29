# VoipRecorderRoot

Private sideload Android recorder prototype for rooted devices.

## Scope
- Target: Android 10 to 16
- Distribution: private sideload only
- Call apps: WhatsApp and Instagram VoIP sessions
- Recording mode: explicit user action with visible recording state

## Current Implementation
- Foreground recording service with session lifecycle
- MediaProjection consent and active projection lifecycle wiring
- Uplink audio capture loop with WAV output
- Downlink root backend interface with root availability probe
- Stereo interleaving pipeline (uplink + downlink)
- Encrypted recording sealing using Android Keystore (AES-GCM)
- Retention cleanup policy (default 30 days)
- Consent gate in UI before every recording session

## Rooted Prerequisites
- Bootloader unlocked
- Root manager installed on device
- App installed as a privileged or root-assisted app path
- Native backend hooks configured per certified device profile

## Important
- Device-specific native hooks are still required for true downlink audio capture.
- Current root backend includes availability check but no OEM-specific PCM hook implementation.
- Recording laws vary by jurisdiction. Use explicit informed consent.
- Android 10-16 compatibility is implemented at app/runtime level, but reliable downlink capture still depends on per-device root backend certification.

## Next Steps
1. Implement vendor-specific native downlink PCM backends (AudioFlinger/HAL path).
2. Add video encoder + mux integration for synchronized A/V file generation.
3. Add device profile system for supported rooted models.
4. Build certification matrix and reliability report tooling.
