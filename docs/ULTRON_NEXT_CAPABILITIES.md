# Ultron — next capabilities and implementation status

This file distinguishes what is implemented in this source tree from planned work.

## Implemented in this update

- First-party repository references now point to `https://github.com/pietroafonso3011-maker/Ultron`.
- The PC toolset includes `open_folder`: the assistant can open an existing directory in the PC's normal file manager.
- Relative folder names resolve under the PC user's home directory. Absolute paths are accepted when supplied by the user.
- Missing paths and regular files are rejected; this tool does not execute shell commands.
- The existing phone-to-PC pairing remains based on Tailscale plus a per-device pairing key.

## Not yet implemented

### Android wake word while outside the app

The Android build still uses tap-to-listen. Always-on wake-word detection needs a dedicated microphone foreground service, a persistent notification, a clear start/stop control, boot/background policy handling, and a local wake-word detector. Android 14+ microphone foreground-service restrictions and OEM battery managers mean this cannot be made reliable by simply keeping `SpeechRecognizer` open. It must be implemented and tested on real devices before being advertised as available.

### Phone screen understanding on demand

The Android Pilot accessibility service can inspect and operate supported app UI when enabled. A universal "what is on my screen?" command needs an explicit user-triggered capture/inspection flow, clear disclosure of which screen content is sent to the selected AI provider, and handling for secure windows that Android intentionally blocks.

### PC controlling the phone

The current pairing primarily lets the phone use the PC's brain and tools. It does not yet expose a complete, bidirectional remote-control API for the PC to operate the phone. That needs an authenticated Android-side command channel and explicit Android permissions/consent for each capability.

## Security requirements for future work

- Never expose the PC control server directly to the public internet.
- Keep Tailscale/private networking and per-device pairing authentication.
- Require confirmation for destructive, financial, publishing, or outbound actions.
- Make microphone and screen capture status visible and user-controllable.
- Do not copy mail, calendar, or messaging credentials to paired devices.
