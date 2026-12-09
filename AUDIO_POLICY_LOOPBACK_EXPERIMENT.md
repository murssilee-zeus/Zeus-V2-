# Zeus AudioPolicy LOOP_BACK experiment

This branch adds an isolated Shizuku UserService backend for testing a playback mix
with `ROUTE_FLAG_LOOP_BACK` only. It does not set `ROUTE_FLAG_RENDER`.

## Intended path

Tidal UID -> AudioPolicy loopback mix -> PCM Float pipe -> Zeus DSP -> Float AudioTrack.

The mix is scoped to the Tidal package UID (`com.aspiro.tidal`), so Zeus' own
output is not selected by the mix rule. The existing MediaProjection capture
backend remains the fallback when Shizuku is unavailable or the privileged
policy cannot be registered.

## Important test precautions

- This is experimental and has not yet been verified on a physical device.
- Grant Shizuku permission to Zeus and use a Shizuku session running as shell
  (UID 2000) or root (UID 0).
- Disable Tidal USB exclusive mode; a direct exclusive path may bypass Android's
  policy mixer.
- Start with low device volume. A LOOP_BACK-only policy intentionally redirects
  the matching playback mix away from its normal render route.
- Stop Zeus immediately if Tidal becomes silent or the output is unstable.
- All normal stop and error paths attempt to stop the AudioRecord and call
  `unregisterAudioPolicy`. The privileged service also unregisters on an
  unexpected pipe/recorder failure and is non-daemon so Shizuku can destroy it
  with its client.
- The policy is not considered validated until the device confirms all three:
  the policy registers, PCM samples arrive, and Zeus output is audible without
  the original stream playing in parallel.

## Current limitations

The first experiment uses a fixed Tidal package name and 48 kHz stereo float.
It is not bit-perfect and does not promise USB exclusive playback or rates above
48 kHz. The policy API is hidden/SystemApi and device/OEM behavior can differ.
