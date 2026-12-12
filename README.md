# Pocket Slate Web & Media

A client-side add-on for Minecraft 1.21.1 that adds an HTTPS browser, SoundCloud, YouTube and TikTok to Pocket Slate.

## Install

Download [Web & Media 0.1.37](https://github.com/Gaigen/pocket-slate-web-media/releases/tag/web-media-v0.1.37) for **Minecraft 1.21.1** on **Fabric or NeoForge**. Use **Java 21**. Fabric also requires Fabric API.

Install the matching Web & Media JAR, [Pocket Slate](https://github.com/Gaigen/pocket-slate#install) and [Inlay Web](https://github.com/Gaigen/inlay-web#install) on the client. Choose the 1.21.1 build of each dependency. The [installation guide](docs/installation.md) covers Chromium, the separate YouTube tool setup and the platforms tested so far.

This repository also contains [Media Box](media-box/README.md), a separate JAR that plays video on RetroConsole TVs. Web & Media is client-side. It adds apps to the phone's **All Apps** menu without adding crafting recipes.

## Browser

Open **All Apps** and choose **Browser**. Type a search or web address into the bottom bar. Press **Enter** or the arrow to open an address or search DuckDuckGo. Press the star or **Ctrl+D** to save a page, and the globe to return to the start page. The default **Minimal** layout shows the last site and a button for bookmarks and history. The start page's gear lets you show both lists directly on the start page. **Ctrl+L** selects the address, **Ctrl+R** reloads, and **Alt+Left/Right** moves through the tab's history. Use the same tab in portrait, landscape, or the two-handed **G** controls. Use **Fit page** below the address bar to shrink wide pages and dialogs within the handset. Select **Fit page** again to restore the usual zoom. Fullscreen websites fill the handset display. **Esc** returns control to Minecraft and keeps the tab and its fullscreen playback on the held phone. Use **Shift+Esc** or the player's fullscreen control to bring back the browser toolbar. The phone's home gesture ends the tab and returns to the launcher. Putting the phone away also ends it.

The open page and cookies belong to the temporary local tab. Bookmarks, the last 100 distinct sites or pages, and the start page layout are stored in `config/pocket-slate-browser.json` in the local Minecraft client. Nearby players and the Minecraft server receive no browser frames. The browser supports HTTPS navigation in one tab. Ordinary HTTPS links that ask for a new tab open in the current tab. Scripted popups and downloads are blocked. Sites that request HTTP authentication show a sign-in form inside the phone.

## SoundCloud

Open **SoundCloud** from **All Apps**. Use **Add link** to open a public track or playlist, then play, pause, seek or pick a track from the playlist. The heart saves the current track or playlist to your local library. Find it again under **Saved** or **Recently played**. The mini-player keeps playing as you browse your library.

Press **Esc** or the minimize button to return to Minecraft with playback running on the held phone. You can move the phone to your off hand and use it again to return to the same player. Use the phone's bottom bar to close SoundCloud and return to the launcher. Putting the phone away stops playback.

The **Volume** slider below the player controls changes SoundCloud's volume and remembers it between sessions.

Library search covers saved and recently played music. Direct public SoundCloud links work without an account. The SoundCloud catalog API requires a registered application and is separate from the library search.

The widget can load on the default Inlay Web runtime even when its audio will not play. Playback was verified on Windows with a codec-enabled Chromium runtime configured through `inlay.web.runtime.path`.

## YouTube

Open **YouTube** from **All Apps**. Search for a public video or paste a YouTube link. Videos play in Shaka on the phone when YouTube provides a compatible HLS stream or an MP4 fallback. Use the heart to save a video locally, or reopen it from **Recently watched**. The player can remain visible on the held phone while you move around in first person. Hiding the display pauses playback. The bottom bar closes the app.

The Windows x64 preview can prepare yt-dlp and Node.js from the phone after a compatible Inlay Web runtime is configured. See the [installation guide](docs/installation.md) for the in-game setup, platform requirements, and troubleshooting.

If a stream stops, **Try again** resolves it again at the saved position. **Watch on YouTube** opens the original video in your system browser.

## TikTok

Open **TikTok** from **All Apps** and paste a public video or playlist link. The app uses the [TikTok embedded player](https://developers.tiktok.com/docs/en/embed-player) in the phone. **My clips** plays saved and recently watched videos in sequence. Public playlists open as their own streams and can be saved using the heart. The app stores lists locally for the active Minecraft profile.

Enter a title or a topic to open TikTok's video search in the phone browser. **Explore TikTok** opens the official Explore page. Use the phone's bottom bar to return to the TikTok app.

Use the arrow buttons, mouse wheel, or a vertical swipe to move through your feed. Press **Esc** to keep the player on the held phone or use the bottom bar to close it. Playback depends on whether the video or playlist is available in the embedded player.

## Settings and downloads

The Browser start page, history, and bookmarks use `config/pocket-slate-browser.json`. Media settings, saved entries, and recent entries live under `config/pocket-slate-youtube/`, `config/pocket-slate-soundcloud/`, and `config/pocket-slate-tiktok/`. YouTube tools use `config/pocket-slate-youtube/tools/`. The installation guide describes the downloads and their sources.

## Build

Use Java 21. Build Pocket Slate `0.1.0-chromium.33` and Inlay Web `0.1.0-probe.24` in sibling checkouts before running the wrapper. Users can run the add-on with Pocket Slate `0.1.0-chromium.28` or later through the Pocket Slate Add-on API v1.

```powershell
.\gradlew.bat :fabric:remapJar :neoforge:jar
```

`pocket-slate-web-media` JARs are written to `fabric/build/libs/` and `neoforge/build/libs/`. To use dependency JARs stored elsewhere, pass `-PphoneFabricJar`, `-PwebFabricJar`, `-PphoneNeoForgeJar`, or `-PwebNeoForgeJar` with absolute paths.

## Releases

A `web-media-v<mod_version>` tag builds Web & Media. A `media-box-v<mod_version>` tag builds Media Box using the version in `media-box/gradle.properties`. Use annotated tags for the changelog. GitHub Actions downloads the matching dependency JARs and publishes the Fabric and NeoForge builds with their SHA-256 checksums.

Web & Media releases appear as **Latest**. Media Box releases are listed under their own version on the Releases page.

To retry a release for an existing tag, run **Build and publish add-on** from GitHub Actions with the tag as input.

## Credits

Pocket Slate Web & Media is developed by **Gaigen**. See the bundled [Shaka Player](src/main/resources/META-INF/licenses/shaka-player-5.3.7.txt) and [Inter](src/main/resources/META-INF/licenses/inter-ofl.txt) notices.
