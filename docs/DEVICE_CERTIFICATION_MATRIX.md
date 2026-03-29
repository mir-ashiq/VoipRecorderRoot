# Device Certification Matrix

Use this matrix to certify rooted devices for dual-audio VoIP recording.

| OEM | Model | Android | Root Method | Downlink Backend | Uplink OK | Downlink OK | Video OK | 30 min Stress | Notes |
| --- | --- | --- | --- | --- | --- | --- | --- | --- | --- |
| Example | ExampleModel | 12 | Magisk | audioflinger-hook-v1 | yes | no | yes | no | Implement backend and retest |

## Required Scenarios
- Standard call 5 minutes (audio + video)
- Route changes: speaker to earpiece to Bluetooth
- App background/foreground transitions
- 30 minute sustained call
- Service restart recovery

## Pass Criteria
- No crash during test flow
- Output artifact sealed to encrypted file
- Uplink channel non-silent for full duration
- Downlink channel present on supported backend devices
- Sync drift acceptable for playback
