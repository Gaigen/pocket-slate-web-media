# Pocket Slate Browser

A client-side add-on for Minecraft 1.21.1. It adds a single private HTTPS tab to the Pocket Slate phone. Install the matching Fabric or NeoForge builds of Pocket Slate, Inlay Web, and this add-on on the client.

Open **All Apps** and choose **Browser**. Tap the address at the bottom, enter a website, and press **Enter** or the arrow. Use the same tab in portrait, landscape, or the two-handed **G** controls. Fullscreen websites fill the handset display. **Esc** returns control to Minecraft and keeps the tab and its fullscreen playback on the held phone. Use **Shift+Esc** or the player's fullscreen control to bring back the browser toolbar. The phone's home gesture ends the tab and returns to the launcher. Putting the phone away also ends it.

The page, cookies, and address history belong to the temporary local tab. Nearby players and the Minecraft server receive no browser frames. The first version supports HTTPS navigation in one tab. Links that require a new window, downloads, and browser media permissions are outside this version's UI.

## Build

Use Java 21. Build Pocket Slate `0.1.0-chromium.24` and Inlay Web `0.1.0-probe.10` in sibling checkouts before running the wrapper.

```powershell
.\gradlew.bat :fabric:remapJar :neoforge:jar
```

JARs are written to `fabric/build/libs/` and `neoforge/build/libs/`. To use dependency JARs stored elsewhere, pass `-PphoneFabricJar`, `-PwebFabricJar`, `-PphoneNeoForgeJar`, or `-PwebNeoForgeJar` with absolute paths.
