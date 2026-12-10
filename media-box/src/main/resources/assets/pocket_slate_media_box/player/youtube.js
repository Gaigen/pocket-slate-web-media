async function startYouTube(video, start, report) {
  const request = (value, signal) => new Promise((resolve, reject) => {
    signal?.throwIfAborted();
    const id = window.inlayQuery({
      request: value,
      onSuccess(raw) {
        signal?.removeEventListener("abort", cancel);
        try {
          const result = JSON.parse(raw);
          if (!result.ok) throw new Error(result.error || "stream");
          resolve(result);
        } catch (problem) {
          reject(problem);
        }
      },
      onFailure(message) {
        signal?.removeEventListener("abort", cancel);
        reject(new Error(String(message)));
      }
    });
    function cancel() {
      window.inlayCancel(id);
      reject(signal.reason);
    }
    signal?.addEventListener("abort", cancel, {once: true});
  });

  shaka.polyfill.installAll();
  const ticketHeader = "x-pocket-slate-stream";
  shaka.net.NetworkingEngine.registerScheme("https", (url, options, type, progress, headersReceived) => {
    const controller = new AbortController();
    const timestamp = performance.now();
    const range = options.headers.Range || options.headers.range || "-";
    const result = request("media " + options.headers[ticketHeader] + " " + range + " " + url, controller.signal)
      .then(reply => {
        const data = Uint8Array.fromBase64(reply.data);
        headersReceived?.(reply.headers);
        progress?.(performance.now() - timestamp, data.byteLength, 0);
        return {uri: reply.url, originalUri: url, data: data.buffer, headers: reply.headers};
      }).catch(problem => {
        if (controller.signal.aborted) return shaka.util.AbortableOperation.aborted().promise;
        const {Severity, Category, Code} = shaka.util.Error;
        throw new shaka.util.Error(Severity.RECOVERABLE, Category.NETWORK, Code.HTTP_ERROR, "", problem, type);
      });
    return new shaka.util.AbortableOperation(result, () => {
      controller.abort();
      return Promise.resolve();
    });
  }, shaka.net.NetworkingEngine.PluginPriority.APPLICATION);

  const sources = [
    {type: "hls", mime: "application/vnd.apple.mpegurl"},
    {type: "dash", mime: "application/dash+xml"}
  ];
  if (video.canPlayType('video/mp4; codecs="avc1.42001E,mp4a.40.2"')) {
    sources.push({type: "mp4", mime: "video/mp4"});
  }
  if (!shaka.Player.isBrowserSupported()) {
    report("youtube_codecs");
    return;
  }

  const player = new shaka.Player();
  let active = -1;
  let loaded = false;
  let ticket;
  let originalAudio = "";
  let audioChoice = "";
  let qualityChoice = 0;
  try {
    await player.attach(video);
    player.configure({
      abr: {defaultBandwidthEstimate: 3000000, restrictions: {maxWidth: 1280, maxHeight: 1280}},
      preferredVideo: [{codec: "avc1"}],
      preferredAudio: [{codec: "mp4a.40.2"}],
      streaming: {bufferingGoal: 15, rebufferingGoal: 2, retryParameters: {maxAttempts: 2}},
      manifest: {retryParameters: {maxAttempts: 2}}
    });
    player.getNetworkingEngine().registerRequestFilter((type, options) => {
      if (ticket) options.headers[ticketHeader] = ticket;
    });
    player.addEventListener("error", () => {
      if (!loaded || video.ended) return;
      loaded = false;
      void loadNext(active + 1, video.currentTime);
    });
    for (const event of ["trackschanged", "variantchanged", "adaptation", "audiotrackchanged"]) {
      player.addEventListener(event, reportTracks);
    }
    video.addEventListener("resize", reportTracks);
    window.addEventListener("media-box-quality", event => {
      if (!Number.isInteger(event.detail)) return;
      qualityChoice = event.detail;
      if (loaded) {
        applyQuality(true);
        reportTracks();
      }
    });
    window.addEventListener("media-box-audio", event => {
      if (typeof event.detail !== "string") return;
      audioChoice = event.detail;
      if (loaded) {
        applyAudio();
        reportTracks();
      }
    });
    await loadNext(0, start);
  } catch {
    report("youtube_error");
  }

  function resolution(track) {
    return Math.min(track.width || 0, track.height || 0);
  }

  function qualityTracks() {
    const choices = new Map();
    for (const track of player.getVideoTracks()) {
      const height = resolution(track);
      if (height && (!choices.has(height) || track.active)) choices.set(height, track);
    }
    return choices;
  }

  function preferredAudio(tracks) {
    const language = audioChoice || originalAudio;
    if (!language) return null;
    const base = language.toLowerCase().split("-")[0];
    return tracks.find(track => track.language?.toLowerCase() === language.toLowerCase())
      || tracks.find(track => track.language?.toLowerCase().split("-")[0] === base);
  }

  function applyAudio() {
    const track = preferredAudio(player.getAudioTracks());
    if (track && !track.active) player.selectAudioTrack(track);
  }

  function applyQuality(clearBuffer = false) {
    const track = qualityChoice && qualityTracks().get(qualityChoice);
    player.configure("abr.enabled", !track);
    if (track && !track.active) player.selectVideoTrack(track, clearBuffer, 0);
  }

  function reportTracks() {
    if (!loaded) return;
    const choices = qualityTracks();
    const audio = player.getAudioTracks();
    const actualTrack = player.getVideoTracks().find(track => track.active);
    report("tracks " + JSON.stringify({
      qualities: [...choices.keys()],
      selectedQuality: choices.has(qualityChoice) ? qualityChoice : 0,
      actualQuality: actualTrack ? resolution(actualTrack) : Math.min(video.videoWidth, video.videoHeight),
      languages: [...new Set(audio.map(track => track.language).filter(language => language && language !== "und"))],
      selectedLanguage: audio.find(track => track.active)?.language || "",
      originalLanguage: originalAudio
    }));
  }

  async function loadNext(index, position) {
    for (; index < sources.length; index++) {
      const source = sources[index];
      try {
        report("resolving");
        const stream = await request(source.type);
        ticket = stream.ticket;
        originalAudio ||= stream.language || "";
        player.configure({preferredAudio: [{language: audioChoice || originalAudio, codec: "mp4a.40.2"}]});
        report("buffering");
        await player.load(stream.url, position || undefined, source.mime);
        const tracks = player.getAudioTracks();
        if (source.type === "hls" &&
            (stream.adaptiveResolutions > 1 && qualityTracks().size < 2 ||
             originalAudio && !preferredAudio(tracks) &&
             tracks.some(track => track.active && track.language && track.language !== "und"))) continue;
        active = index;
        loaded = true;
        applyQuality();
        applyAudio();
        reportTracks();
        video.dataset.source = source.type;
        try {
          await video.play();
        } catch (problem) {
          if (problem.name === "NotAllowedError") report("blocked");
          else throw problem;
        }
        return;
      } catch (problem) {
        loaded = false;
        if (problem.message === "resolver") {
          report("youtube_tools");
          return;
        }
      }
    }
    report("youtube_error");
  }
}
