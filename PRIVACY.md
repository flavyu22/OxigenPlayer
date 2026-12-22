# Privacy model

OxigenPlayer plays local and remote media on the device. Local playback does not
upload media content to OxigenPlayer infrastructure. The media browser requests
read-only access and uses it only to list and play device or removable-storage
media selected by the user.

"Continue watching" keeps the title, address and position of up to 20 unfinished
videos in private app storage; it is never uploaded and can be cleared from the
start screen. On Android TV the five newest titles and their progress are also
shown on the home screen, where other apps with TV-guide access may read them.
The media address itself is not shared there.

Network actions are explicit:

- opening online subtitle search sends the detected film title, and pressing
  Search sends the entered title, with languages and normal network metadata, to
  the subtitle providers;
- configured TMDB lookup can send the title to improve subtitle matching;
- translation is disabled by default; cloud-capable engines receive subtitle
  text only after the user enables translation and selects a compatible mode;
- locally hosted LibreTranslate or Ollama keeps requests on the configured LAN;
- ML Kit and supported Gemini Nano processing run on-device;
- direct update checks contact the configured HTTPS endpoint.

Provider keys, session tokens and configured bearer tokens are encrypted with AES-GCM under a non-exportable Android Keystore key when available, with memory-only fallback. The OpenSubtitles
password is used only for login and is not stored. The app does not intentionally
log passwords, tokens, provider keys or subtitle text.

Android backup rules exclude credentials, playback history, update downloads and
subtitle working files. Uninstalling removes private application data; files the
user exported through Android's document picker remain at the chosen destination.


Playback control is exposed only to the application and trusted Android system controllers; arbitrary third-party media controllers are rejected by design.
