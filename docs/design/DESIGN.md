# Jupiter mobile design

Original approved iteration: v0.12. HTML reference: [Jupiter Prototype v0.0.1](Jupiter-prototype-v0.0.1.html).

## Visual contract
Neutral dark and light themes; customizable accent. Cards, mini-player and large artwork: 6 dp radius; small artwork: 4 dp. Preserve circular controls and pills. Official Lucide icons, nominal 24 dp, 2 dp stroke. All 22 named prototype SVG icons use official Lucide 0.456.0 geometry, sourced from https://github.com/lucide-icons/lucide/tree/0.456.0/icons. Adapt to Android viewport without changing relative layout.

## Content spacing

Use `JupiterSpacing` for new Compose content. Separate major sections by 28 dp in portrait and 20 dp in the wide layout. Use 12 dp between a heading and its content or between related cards, 8 dp between related controls, and 3–4 dp between title and subtitle. Account for spacing already inside touch targets. Keep dense list rows and touch targets intact.

## Shipped refinements through v0.2.14

These owner-approved changes take precedence over the original HTML for the affected controls. See the [Pixel examples](../../README.md#screenshots) and [acceptance map](../mvp-coverage.md).

- **Identity** — White (`#FFFFFF`) is the default accent. Preserve saved colors, including the original green. Keep Rose Quartz and Solar Amber as presets. Use contrasting foregrounds and outlines when a fill approaches its background.
- **Context actions** — Use a bottom sheet on phones in portrait and a centered dialog in wide layouts. Keep form actions visible below scrollable content. Use 20 dp side insets and 48 dp minimum action rows. Surface transient messages and Undo in themed snackbars.
- **Motion** — Overlay fast scroll on the list with a larger index preview during drag. Fade only overflowing player titles. Keep the active sleep timer accessible from the player header.
- **Mobile navigation** — Root Search uses the tab bar. Collection leads with Favorites, artwork collages and a two-pane landscape browser. Library filters inline. Keep keyboard actions and explicit selection available.
- **Listening** — Show active playback modes with a ring. Show the sleep timer under the player title and keep the Queue title on its own. The queue menu saves unique tracks in playback order. Keep the Sound shortcut in player actions.
- **Sound** — Settings opens ReplayGain mode and clipping protection, then a five-band equalizer. Enabling EQ reveals segmented presets, five vertical ±12 dB sliders with a curve and zero line, and an EQ-only reset. ReplayGain details open on demand.
- **Bluetooth sync** — Show below Visualization during local Bluetooth playback when visualization is enabled. Pair the current track preview with a slider and ±1 ms controls. Keep Apply full-width above Reset and Cancel so the Ukrainian label fits.
- **[Eclipse D](concepts/eclipse-moons-d.svg)** — Use the shared monochrome planet and moon vectors for the launcher and About regardless of accent. Keep three curved bands, a horizontal play symbol in the eye and the four-moon arrangement with a 40.375-unit radius on a 100-unit canvas and a 42° spread across the lower trio. Ganymede sits at upper right, with Europa, Io and Callisto at lower left at 59%, 69% and 92% of its diameter. Retain the Android themed icon. On About, rotate only the moons from −16° to 0° over 720 ms on entry and tap. Use the empty playlist’s music note on a white disc with a neutral, album-specific gradient in lists, the player and notifications. Embedded covers take priority.
- **Navigation** — Keep the Library header pinned in both orientations. Preserve tab and scroll state. Distinguish the selected artist, genre or folder in landscape. Keep the mini-player consistent across tabs.
- **Player** — Animate the optional particle spectrum from decoded audio and cover colors. Collapse its space when disabled. Keep artwork stable across title wrapping. Show the seek timestamp while dragging. Open the queue around the current song, using artwork rows, drag handles and a visible active state even with white selected.
- **Dialogs** — Use consistent themed track actions, playlist picker, information, naming and deletion confirmation dialogs. Cast device selection and connection controls belong only to the Cast edition.
- **Settings** — Group current values under Audio, Personalization, Library and About in both layouts. Keep Visualization in Audio and preserve the landscape overview scroll position. Crossfade temporarily disables Gapless. Appearance previews themes and mini-player colors. Music library distinguishes Music from added folders and offers timed Undo. About shows edition, version, author, licenses and project link. On entry, only the moons rotate through 16 degrees over 720 ms. A single tap on the planet restarts this animation, including while it is running. Keep the replay action accessible in both languages.

## Player and folder additions in v0.2.15

Use the existing track dialog from Now playing. Include artist and album navigation and a sleep timer with presets, custom minutes, end-of-track and cancellation. Tapping the artist opens its Library group. Mark repeat-one with a centered 1. Folder menus toggle a favorite shortcut or open playlist creation with a subfolder switch and resulting track count.

## About Easter egg

A single planet tap replays the original tilt. Five taps within 1.6 seconds open an offline starfield. The playground planet omits the decorative ring and satellite and shows four moving moons without orbit lines or trails. Softened gravity curves throws around Jupiter. Escaping moons ease back into orbit. Jupiter stays visible throughout. Drag and release a moon to change its orbit, tilt to influence its motion or double-tap to reset. Only the playground uses natural planet and moon colors, with moon diameters proportional to one another. Use flat volcanic spots on Io, branching cracks on Europa, contrasting terrain on Ganymede and bright craters on Callisto. Tap Jupiter or a moon for its mean diameter and a fact from [JPL](https://ssd.jpl.nasa.gov/sats/phys_par/) and [NASA](https://science.nasa.gov/jupiter/jupiter-moons/). The playground hides system bars until an edge swipe. Controls fade after five idle seconds and return on an empty sky tap. Facts and the dedication appear without the header. Occasional shooting stars, grab and release haptics and a soft bass halo accompany the scene. The halo requires local playback with visualization enabled. After 30 idle seconds, reveal the [Stellarium Modern](https://github.com/Stellarium/stellarium/blob/master/skycultures/modern/index.json) closed Taurus head with both [D3-Celestial forelegs](https://github.com/ofrohn/d3-celestial/blob/master/data/constellations.lines.json) and the Pleiades on an offline, north-up tangent-plane chart (only the Pleiades are magnified around Alcyone for legibility) using [catalog positions](https://en.wikipedia.org/wiki/List_of_stars_in_Taurus). Aldebaran responds to bass and the Pleiades to treble. Tap the constellation, star or cluster for details, hold the cluster for a dedication, or tap Jupiter to fade the chart out. See [NASA on M45](https://science.nasa.gov/mission/hubble/science/explore-the-night-sky/hubble-messier-catalog/messier-45/) and [Aldebaran dimensions](https://www.nonnweiler.de/fileadmin/user_upload/Nonnweiler/3_Tourismus_und_Freizeit/Sternenlab/englisch/Station_2_engl.pdf). Back or Close returns to About. Stop frame callbacks and sensor sampling when the scene is no longer resumed.

## Search

Focusing or clearing Search replaces results with up to ten recent terms. Use 52 dp rows with 20 dp history icons in one column or two in wide layouts. Fade between views over 200 ms. Tap to repeat, remove one or clear all. Keep the rail stationary and hide the mini-player during landscape keyboard input in Search. Group matches by tracks, artists, albums, folders and genres. Use normal row typography without match highlighting. Keep the full track order when playing from a preview. Back from a group returns to results.

## Library refinements in v0.3.0

Use the For you chart action for rankings. Keep smart cards aligned with short labels and separate them from personal playlists. Long track, artist and playlist names scroll only on overflow when animation is enabled. Use the shared popup for sorting, with separate field and direction controls. Keep maintenance read-only with category pills and counts. Backup shows the last local export time, matched and missing tracks and explicit replacement confirmation.

## Statistics, widgets and dialogs

Use a dark rounded widget surface, music-note fallback artwork, two text lines and 48 dp transport targets. Use Compact below 280 dp, Wide from 280 dp and Large from 280 × 128 dp. Wide gains the favorite control at 344 dp. Large separates artwork, timeline and controls.

Statistics uses Overview and Rankings tabs with independent scrolling and one period filter. Show one activity chart at a time. Keep ranking rows unnumbered.

Track info uses 56 dp minimum metadata rows with 4 dp between label and value. Allow long values to wrap. Action rows use a 48 dp minimum, hairline group dividers and consistent 12 dp header and footer gaps.

## Original prototype interactions
Bottom navigation: Для тебе, Пошук, Бібліотека, Колекція. Home: continue listening, recently played, recently added, most played; local history only. Track cards include artwork and play action. Library pills: artists, albums, tracks, genres, folders. Collection: two-column playlist grid, non-deletable Favorites first, no play overlays. Mini-player above navigation; tap opens full player, swipe down collapses. Playback continues across navigation. Track context menu: favorites, playlist, queue, info. Queue reorder and removal. Full player: square album art, waveform (superseded by the particle spectrum above), seek and transport controls. Settings: theme, accent, crossfade, manual scan. Cover empty library, denied permission, scan progress/cancel/error/success, empty queue and playlists.

## Agent contract
Europa implements approved UI; Callisto reviews fidelity; Ganymede tests interactions and states. Escalate missing or conflicting design decisions. Prototype is not production architecture; audio and scan are simulated. Gapless and crossfade required for MVP; EQ deferred. Browser verification outstanding. No application implementation authorized here.
