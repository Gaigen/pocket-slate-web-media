# Pocket Slate Media Box

Media Box plays web video on RetroConsole TVs.

## Install

Download [Media Box 0.1.5](https://github.com/Gaigen/pocket-slate-web-media/releases/tag/media-box-v0.1.5) for **Minecraft 1.21.1** on **Fabric or NeoForge**. Use **Java 21**. Fabric also requires Fabric API.

Install Media Box and [RetroConsole](https://github.com/Gaigen/retroconsole#download) 0.3.4 or newer on both the client and the dedicated server. Install [Inlay Web](https://github.com/Gaigen/inlay-web#install) on the client for playback. Choose the 1.21.1 build of each dependency. The Pocket Slate phone is optional.

## In game

Find Media Box in the **Redstone Blocks** creative tab. Pick up redstone to unlock the recipe in the crafting book. Craft it with 3 iron ingots, 2 copper ingots, 1 redstone dust, and 3 smooth stone.

Place the Media Box directly beside a RetroConsole screen and right-click the box. Paste a YouTube video link or a direct HTTPS video URL and select **Watch**. YouTube accepts standard, shortened, and Shorts links to individual videos.

The first run may ask to install Chromium. On Windows x64, the box can download the verified yt-dlp and Node.js binaries for YouTube, with progress shown in the menu. It uses the same Minecraft profile directory as Pocket Slate's YouTube app. On other platforms, make `yt-dlp` and `node` available on `PATH`.

The menu shows which step the player is waiting on and how long it has been waiting. Paste another link to change the video, or retry if the player times out. Use the timeline to seek. YouTube shows the quality and audio tracks available for the playing stream.

Playback starts muted. Set the listening radius with **Sound range** (4–64 blocks) and adjust **Volume** separately. The sound fades with distance from the Media Box. Close the menu to let video continue in the world.

Media Box saves these two client settings to `config/pocket-slate-media-box.json` when you close the menu after changing a slider. The defaults are 70 percent volume and a 24-block radius. Playback is controlled on each client.

The Media Box follows the TV's current aperture and assembled screen wall while the video keeps its position. A RetroConsole game takes priority on a shared screen. Playback is local to the client. Leaving the world or breaking the Media Box stops it. Screen chunks load through Minecraft's normal rendering distance.

## Build

Use Java 21 and Gradle 9.2.1. From this directory use the parent wrapper with `:fabric:remapJar` and `:neoforge:jar`. The build looks for RetroConsole and Inlay Web in sibling repositories next to Pocket Slate Web & Media. Set `retroFabricJar`, `retroNeoForgeJar`, `webFabricJar`, and `webNeoForgeJar` to use dependency JARs in other locations.

## Credits

Media Box is developed by **Gaigen** and shares the YouTube player and resolver with Pocket Slate Web & Media.
