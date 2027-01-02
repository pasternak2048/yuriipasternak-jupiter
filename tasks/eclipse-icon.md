# Eclipse D · v0.6.3

Both editions use [Eclipse D](../docs/design/concepts/eclipse-moons-d.svg) for the launcher and About. The adaptive foreground, Android monochrome layer and About screen share the same transparent planet and moon vectors. Widgets inherit the launcher drawable when artwork is absent. About rotates only the four moons through 16 degrees over 720 ms on entry and replay. The planet and play symbol stay fixed. The gravity playground keeps its own artwork.

Offline and Cast debug builds succeeded. All 35 mobile unit tests passed. On Pixel 9a, the isolated launcher test checked both layers and exported the README icon. The About navigation and five-tap playground tests passed. The launcher and About icon captures were visually checked against the approved design.
