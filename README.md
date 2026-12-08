# Pocket Slate Browser

A client-side add-on for Minecraft 1.21.1. It adds a single private HTTPS tab to the Pocket Slate phone. Install the matching Fabric or NeoForge builds of Pocket Slate, Inlay Web, and this add-on on the client.

Open **All Apps** and choose **Browser**. Enter a web address and press **Enter** or the arrow in the address bar. Use the same tab in portrait, landscape, or the two-handed **G** controls. **Esc** returns control to Minecraft while the tab stays on the handset. The close button and phone home gesture end the tab. Putting the phone away also ends it.

The page, cookies, and address history belong to the temporary local tab. Nearby players and the Minecraft server receive no browser frames. The first version supports HTTPS navigation in one tab. Links that require a new window, downloads, and browser media permissions are outside this version's UI.

## Build

Use Java 21. Build Pocket Slate `0.1.0-chromium.23` and Inlay Web `0.1.0-probe.9` in sibling checkouts before running the wrapper.

```powershell
.\gradlew.bat :fabric:remapJar :neoforge:jar
```

JARs are written to `fabric/build/libs/` and `neoforge/build/libs/`. To use dependency JARs stored elsewhere, pass `-PphoneFabricJar`, `-PwebFabricJar`, `-PphoneNeoForgeJar`, or `-PwebNeoForgeJar` with absolute paths.
