# Pocket Slate Media Box

A Minecraft 1.21.1 add-on that plays web video on RetroConsole TVs. Install the matching Fabric or NeoForge builds of RetroConsole and Media Box on the client and on a dedicated server. Install Inlay Web on the client for playback. The Pocket Slate phone is optional.

Place the Media Box directly beside a RetroConsole screen and right-click the box. Paste a YouTube video link or a direct HTTPS video URL and select **Watch**. YouTube accepts standard, shortened, and Shorts links to individual videos.

The first run may ask to install Chromium. On Windows x64, the box can download the verified yt-dlp and Node.js binaries for YouTube, with progress shown in the menu. It uses the same Minecraft profile directory as Pocket Slate's YouTube app. On other platforms, make `yt-dlp` and `node` available on `PATH`.

The menu shows which step the player is waiting on and how long it has been waiting. Paste another link to change the video, or retry if the player times out. Use the timeline to seek. YouTube shows the quality and audio tracks available for the playing stream.

Playback starts muted. Set the listening radius with **Sound range** and adjust the volume separately. The sound fades with distance from the Media Box and reaches zero at the set radius. Close the menu to let the video continue in the world.

The Media Box follows the TV's current aperture and assembled screen wall while the video keeps its position. A RetroConsole game takes priority on a shared screen. Playback is local to the client. Leaving the world or breaking the Media Box stops it. Screen chunks load through Minecraft's normal rendering distance.

## Build

Use Java 21 and Gradle 9.2.1. From this directory use the parent wrapper with `:fabric:remapJar` and `:neoforge:jar`. The build looks for RetroConsole and Inlay Web in sibling repositories next to Pocket Slate Web & Media. Set `retroFabricJar`, `retroNeoForgeJar`, `webFabricJar`, and `webNeoForgeJar` to use dependency JARs in other locations.

## Credits

Media Box is developed by **Gaigen** and shares the YouTube player and resolver with Pocket Slate Web & Media.
