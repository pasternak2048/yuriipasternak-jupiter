# Local audio focus and reconnection

Use a distinct request and route callbacks for each focus acquisition. Ignore stale events after release and preserve pending playback across repeated transient losses. User pause, permanent focus loss and noisy output cancel automatic resume. System ducking remains enabled for music, with a shared gain fallback for both decks. Track the routed audio device only while focus is held. A reconnect never requests playback.

Pixel 9a API 37, KOSS Porta Pro Wireless. The isolated silentPlaybackFocusAndRoute test requested notification, transient voice communication and permanent media focus. Playback advanced during notification focus, paused and resumed across transient loss, then stayed paused after permanent loss. On physical disconnect playback paused at 12.3 s. Android still showed 12.3 s paused after A2DP reconnected. The initial test detected reconnection prematurely, so the final test now waits for removal before addition. Android media Play resumed on KOSS. The physical button and a real phone call were not tested.

53 playback JVM tests passed. The updated silent test passed without headset interaction. Muted deck overlap and route controls passed on Pixel. Cast debug Kotlin compiled. Installed offline debug.
