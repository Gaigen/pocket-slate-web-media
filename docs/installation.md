# Pocket Slate Web & Media installation

Pocket Slate Web & Media is a client add-on for Minecraft Java Edition 1.21.1. It adds Browser, SoundCloud, YouTube and TikTok to the Pocket Slate phone.

## Windows x64 quick start

1. Install **Pocket Slate** (tested with `0.1.0-chromium.33`), **Inlay Web** (use `0.1.0-probe.24` for this beta) and **Pocket Slate Web & Media** for Minecraft **1.21.1** using your usual mod manager. Use **Java 21**. Fabric also requires Fabric API.
2. Open the phone. Select **Download Chromium** once to download about **191 MB**. The phone shows progress, verifies the download and opens after installation. Future openings reuse the installed runtime.
3. For YouTube, open **All Apps → YouTube** and select **Prepare playback** once. The addon downloads and verifies about **115 MB** of playback tools for that Minecraft profile. When **Playback tools are ready** appears, open a video from the home page or search.

The Chromium download belongs to Inlay Web and also serves the phone interface. Pocket Slate Web & Media downloads its YouTube tools separately. The Windows x64 Chromium archive is hosted on GitHub Releases and includes the CEF, Chromium and JCEF notices. [Inlay Web Chromium archive](https://github.com/Gaigen/inlay-web-runtime/releases/tag/windows-x64-cef154.0.34-jcef17e805a.1)

The browser addon and its tools run on each player's client. Dedicated-server setup for the base phone is covered by the [Pocket Slate README](https://github.com/Gaigen/pocket-slate#readme).

## Advanced installation

Inlay Web's stock native runtime can open the browser and the YouTube library. The streams tested here use H.264 and AAC, which require a codec-enabled runtime. [CEF codec discussion](https://github.com/chromiumembedded/cef/issues/3559)

### Optional Windows x64 runtime folder

With Minecraft closed, extract a compatible Windows x64 runtime into `inlay-web/runtime/` inside the same instance that contains `mods/`. Keep the full native distribution together. The DLLs belong directly under `runtime/`, beside `jcef_helper.exe`, with the supplied `locales/` and other resources. Inlay Web checks this folder on startup.

### Custom path and other platforms

The existing JVM override still works and takes precedence over the profile folder. Use it for runtime distributions on other platforms or a runtime kept outside the profile. In Prism Launcher, use **Edit Instance → Settings → Java → Java arguments**. In the official launcher, use **Installations → Edit → More Options → JVM Arguments**. Append the argument to the existing settings. [Prism Java settings](https://www.prismlauncher.org/wiki/help-pages/java-settings/) · [Minecraft Launcher JVM arguments](https://help.minecraft.net/hc/en-us/articles/39083573916941)

Windows example with a space in the path.

```text
"-Dinlay.web.runtime.path=C:\Minecraft Runtimes\Inlay Web"
```

Linux example.

```text
-Dinlay.web.runtime.path=/home/you/minecraft-runtimes/inlay-web
```

Restart Minecraft after adding the folder or changing the argument.

### What Prepare playback downloads

The managed versions in this preview are yt-dlp **2026.12.06** and Node.js **24.24.0**. Downloads are stored under `config/pocket-slate-youtube/tools/windows-x64/` in this profile. The app shows progress and verifies both files with pinned SHA-256 checksums. [yt-dlp release and checksums](https://github.com/yt-dlp/yt-dlp/releases/tag/2026.12.06) · [Node.js release and checksums](https://nodejs.org/dist/v24.24.0/)

### Manual setup and Linux

Automatic tool preparation is currently available on Windows x64. For a manual setup, download a recent official yt-dlp executable and a supported Node.js version. Put both on the PATH inherited by the launcher or set absolute executable paths in the game JVM arguments. Use a compatible Inlay Web runtime for your platform. [yt-dlp installation options](https://github.com/yt-dlp/yt-dlp/wiki/Installation) · [yt-dlp JavaScript dependencies](https://github.com/yt-dlp/yt-dlp/wiki/EJS) · [Node.js downloads](https://nodejs.org/en/download)

Windows example.

```text
"-Dpocket.slate.youtube.ytdlp=C:\Playback Tools\yt-dlp.exe"
"-Dpocket.slate.youtube.node=C:\Playback Tools\node.exe"
```

Linux example.

```text
-Dpocket.slate.youtube.ytdlp=/usr/local/bin/yt-dlp
-Dpocket.slate.youtube.node=/usr/bin/node
```

Use one argument per setting. The explicit arguments take precedence over managed files and PATH. A terminal's PATH can differ from a launcher started from the desktop. Restart the launcher if you update PATH. Linux compatibility has not been verified end to end for this preview.

## Use the player

- Open a result from search or paste a public YouTube link.
- Use the resolution menu beside the title when multiple compatible streams are available. Changes take effect as buffered video finishes. A fallback stream may offer one fixed resolution.
- Use the player's fullscreen button to fill the phone display. **Esc** returns control to Minecraft and can leave the video running on a visible held phone. Hiding or putting away the phone pauses or closes playback.
- If a stream stops, use **Try again** to reopen it at the saved position. Public availability, stream format, and service changes affect which videos play. Some videos will only play on the service's own site.

## Troubleshooting

| Symptom | Check |
| --- | --- |
| Browser, SoundCloud, or YouTube is missing | The addon JAR matches the instance's loader and sits next to Pocket Slate and Inlay Web in that instance's `mods/` directory. |
| YouTube says H.264 and AAC are required | Check that `mods/` contains the Inlay Web JAR for your loader with the compatible download catalog. If you use an optional runtime folder or JVM override, check that it contains your compatible native distribution and restart the game. |
| Prepare playback is missing on Windows | The automatic option requires a Windows x64 Java process with a compatible runtime. The button also disappears when the managed tools are already present. |
| Download failed or checksum mismatch | Check that the Node.js and GitHub release downloads are reachable, then retry. The installer validates the complete files before enabling playback with them. |
| Could not save the tools | Check available disk space and that the Minecraft profile's `config/` folder is writable. |
| Search works but a video does not start | Recheck the tool and runtime requirements, then try another public video. A working search does not establish that the video service offers a compatible stream. |
| Chromium fails to start | Check `logs/latest.log` for Chromium startup errors. With Minecraft closed, you can remove the managed runtime cache to prepare the downloaded files again. The cache is normally `inlay-web/runtime-downloaded/` in the instance, or `%LOCALAPPDATA%/InlayWeb/chromium/` for long instance paths on Windows. If you supplied an optional runtime, check that it matches the JCEF version. |

For a useful bug report, include the loader, OS and CPU architecture, all three mod versions, the runtime type, the video URL if it is public, and the player error. Share only the matching error lines from `logs/latest.log`. Review log text for private paths or signed media URLs before sharing it.

## What was tested

On Windows x64, Fabric Loader 0.20.1 and NeoForge 21.1.266 downloaded the published archive over HTTPS in fresh Minecraft 1.21.1 profiles. Both waited for confirmation, showed progress, verified the archive, and opened the phone. Reopening reused the installed runtime. The Fabric check covered a long instance path using the shorter per-user Windows cache. An earlier loopback test also exercised retry after a temporary HTTP 503.

End-to-end installation on Linux is still unverified.

On NeoForge, **Prepare playback** downloaded and verified about 115 MB of yt-dlp and Node.js after Chromium was installed. Restarting reused the tools. Sintel played from the beginning with picture and audio through 1:05.

## Network, files, and third-party software

- The Windows preparation button contacts **nodejs.org** and the **yt-dlp GitHub Releases** service. Ordinary YouTube searches and playback contact YouTube and its media and image hosts directly from the player’s computer.
- The addon uses yt-dlp to resolve available media streams for playback in Shaka Player. The helper is run without browser-cookie or account login arguments. The addon does not keep copies of watched videos.
- The YouTube watch history and saved entries are stored in the local `config/pocket-slate-youtube/` directory. The dedicated server does not install these tools or receive YouTube playback data.
- To remove only the downloaded tools, close Minecraft and remove `config/pocket-slate-youtube/tools/` from that profile. This leaves the watch history and saved entries in place. Remove any related manual JVM arguments separately.
- The player bundles Shaka Player with its [Apache 2.0 notice](../src/main/resources/META-INF/licenses/shaka-player-5.3.7.txt). yt-dlp, Node.js, and Inlay Web are separate components with their own licenses. Pocket Slate Web & Media is an independent project. YouTube access and use are subject to the [YouTube Terms of Service](https://www.youtube.com/t/terms).
