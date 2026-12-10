"use strict";

const byId = id => document.getElementById(id);
const copy = {
  en: {
    searchHint: "Search or paste a link", search: "Search", home: "Home", recent: "Recent", saved: "Saved",
    featured: "Blender open movies", resume: "Continue watching", clear: "Clear search", searchWeb: "Search on YouTube",
    results: "Search results", searching: "Searching…", noResults: "No videos found.", searchUnavailable: "YouTube search is unavailable.",
    localResults: "Showing matches from this phone.", resumeAt: "Resume at",
    channels: "Channels", uploads: "Latest videos", loadingChannel: "Loading channel…",
    emptyChannel: "No videos found on this channel.", channelUnavailable: "This channel could not load.",
    channelWeb: "Open channel on YouTube",
    emptyRecent: "Videos you watch appear here.", emptySaved: "Use the heart below a video to save it.",
    invalid: "Enter a YouTube video, Shorts, or youtu.be link.", back: "Back to videos", minimize: "Minimize into the world",
    video: "YouTube video", shorts: "YouTube Short", save: "Save video", unsave: "Remove from saved",
    loading: "Loading video…", resolver: "Install or update yt-dlp to play video on the phone.", unavailable: "This video could not load in the phone player.",
    interrupted: "YouTube stopped playback in the phone player.",
    blocked: "This video can only be watched on YouTube.", missing: "This video is unavailable or private.",
    retry: "Try again", onYoutube: "Watch on YouTube", persistError: "Could not save your video library.",
    preparePlayback: "Prepare playback", playbackSetup: "Downloads yt-dlp and Node.js for this Minecraft profile (about 115 MB).",
    playbackDownloading: "Downloading yt-dlp and Node.js…", playbackPrepared: "Playback tools are ready.",
    playbackDownloadFailed: "Download failed. Check your connection and try again.",
    playbackChecksum: "The download did not match its checksum. Try again.",
    playbackStorage: "Could not save the playback tools. Check disk space and folder permissions.",
    playbackCodecs: "YouTube playback needs an Inlay Web runtime with H.264 and AAC. See the installation guide.",
    phoneHome: "Phone home", quality: "Video quality", fixedQuality: "Only one quality available", audioTrack: "Audio track", originalAudio: "Original", videoAudio: "Audio", shortsTab: "Shorts", channelVideos: "Videos", noShorts: "No Shorts found.", previousShort: "Previous", nextShort: "Next"
  },
  ru: {
    searchHint: "Поиск или ссылка", search: "Найти", home: "Главная", recent: "Недавние", saved: "Сохранённое",
    featured: "Короткометражки Blender", resume: "Продолжить просмотр", clear: "Очистить поиск", searchWeb: "Искать на YouTube",
    results: "Результаты поиска", searching: "Ищем видео…", noResults: "Видео не найдены.", searchUnavailable: "Поиск YouTube сейчас недоступен.",
    localResults: "Показаны совпадения на телефоне.", resumeAt: "Продолжить с",
    channels: "Каналы", uploads: "Последние видео", loadingChannel: "Загружаем канал…",
    emptyChannel: "На канале нет доступных видео.", channelUnavailable: "Не удалось загрузить канал.",
    channelWeb: "Открыть канал на YouTube",
    emptyRecent: "Здесь появятся просмотренные видео.", emptySaved: "Нажми на сердечко под видео, чтобы сохранить его.",
    invalid: "Вставь ссылку на видео, Shorts или youtu.be.", back: "Назад к видео", minimize: "Свернуть и вернуться в игру",
    video: "Видео YouTube", shorts: "YouTube Shorts", save: "Сохранить видео", unsave: "Убрать из сохранённых",
    loading: "Загружаем видео…", resolver: "Для видео на телефоне установи или обнови yt-dlp.", unavailable: "Видео не загрузилось в плеере телефона.",
    interrupted: "YouTube остановил воспроизведение на телефоне.",
    blocked: "Это видео доступно только на YouTube.", missing: "Видео недоступно или закрыто автором.",
    retry: "Повторить", onYoutube: "Смотреть на YouTube", persistError: "Не удалось сохранить список видео.",
    preparePlayback: "Подготовить воспроизведение", playbackSetup: "Скачает yt-dlp и Node.js в этот профиль Minecraft (около 115 МБ).",
    playbackDownloading: "Скачиваем yt-dlp и Node.js…", playbackPrepared: "Компоненты готовы.",
    playbackDownloadFailed: "Скачать компоненты не удалось. Проверь подключение и повтори.",
    playbackChecksum: "Контрольная сумма файла не совпала. Попробуй ещё раз.",
    playbackStorage: "Не удалось сохранить компоненты. Проверь место на диске и права на папку профиля.",
    playbackCodecs: "Для видео нужен движок Inlay Web с H.264 и AAC. Подробнее в инструкции по установке.",
    phoneHome: "На главный экран телефона", quality: "Качество видео", fixedQuality: "Доступно одно качество", audioTrack: "Аудиодорожка", originalAudio: "Оригинал", videoAudio: "Звук", shortsTab: "Shorts", channelVideos: "Видео", noShorts: "Короткие ролики не найдены.", previousShort: "Предыдущий", nextShort: "Следующий"
  }
};
const limit = 45;
const maxQuery = 140;
const featured = [
  { id: "eRsGyueVLvQ", title: "Sintel", author: "Blender", channel: "UCSMOQeBJ2RAnuFungnQOxLg", duration: "14:48" },
  { id: "WhWc3b3KhnY", title: "Spring", author: "Blender", channel: "UCSMOQeBJ2RAnuFungnQOxLg" },
  { id: "R6MlUcmOul8", title: "Tears of Steel", author: "Blender", channel: "UCSMOQeBJ2RAnuFungnQOxLg" },
  { id: "mN0zPOpADL4", title: "Agent 327: Operation Barbershop", author: "Blender Studio" }
];
let labels = copy.en;
let library = { recent: [], saved: [] };
let tab = "home";
let search = { run: 0, query: "", videos: [], shorts: [], channels: [], status: "" };
let channelPage;
let libraryScroll = 0;
let returnFocus;
let current;
let toastTimer;
let saves = Promise.resolve();
let visible = true;
let playbackTools;
let playbackSetupState = "";
let preparingPlayback = false;
const videoCodecsAvailable = Boolean(window.MediaSource?.isTypeSupported('audio/mp4; codecs="mp4a.40.2"')
  && window.MediaSource?.isTypeSupported('video/mp4; codecs="avc1.4D401F"'));

function request(value, signal) {
  return new Promise((resolve, reject) => {
    signal?.throwIfAborted();
    const id = window.inlayQuery({
      request: value,
      onSuccess: raw => {
        signal?.removeEventListener("abort", cancel);
        try {
          const result = JSON.parse(raw);
          if (!result.ok) throw new Error(result.error || "YouTube app request failed");
          resolve(result);
        } catch (error) {
          reject(error);
        }
      },
      onFailure: error => {
        signal?.removeEventListener("abort", cancel);
        reject(error);
      }
    });
    function cancel() {
      window.inlayCancel(id);
      reject(signal.reason);
    }
    signal?.addEventListener("abort", cancel, { once: true });
  });
}

function parseVideo(input) {
  try {
    const value = input.trim();
    const url = new URL(value.includes("://") ? value : "https://" + value);
    if (url.protocol !== "https:" || url.port || url.username || url.password) return null;
    const path = url.pathname.split("/").filter(Boolean);
    let id;
    let shorts = false;
    if (url.hostname === "youtu.be" && path.length === 1) id = path[0];
    else if (["youtube.com", "www.youtube.com", "m.youtube.com"].includes(url.hostname)) {
      if (url.pathname === "/watch") id = url.searchParams.get("v");
      else if (path.length === 2 && ["shorts", "live", "embed"].includes(path[0])) {
        id = path[1];
        shorts = path[0] === "shorts";
      }
    }
    if (!validId(id)) return null;
    const timestamp = url.searchParams.get("t") || url.searchParams.get("start") || "";
    const parts = timestamp.match(/^(?:(\d+)h)?(?:(\d+)m)?(?:(\d+)s)?$/);
    const seconds = /^\d{1,6}$/.test(timestamp) ? Number(timestamp)
      : parts ? Number(parts[1] || 0) * 3600 + Number(parts[2] || 0) * 60 + Number(parts[3] || 0) : 0;
    return { id, shorts, start: Number.isSafeInteger(seconds) && seconds <= 86400 ? seconds : 0 };
  } catch {
    return null;
  }
}

function validId(id) { return typeof id === "string" && /^[A-Za-z0-9_-]{11}$/.test(id); }
function validChannel(id) { return typeof id === "string" && /^UC[A-Za-z0-9_-]{22}$/.test(id); }
function short(value) { return typeof value === "string" ? value.trim().slice(0, 200) : ""; }
function time(value) { return Number.isInteger(value) && value >= 0 && value <= 86400 ? value : 0; }
function timestamp(seconds) {
  const minutes = Math.floor(seconds / 60);
  return minutes + ":" + String(seconds % 60).padStart(2, "0");
}

function cleanList(value) {
  if (!Array.isArray(value)) return [];
  const entries = new Map();
  for (const item of value.slice(0, limit)) {
    if (!validId(item?.id) || entries.has(item.id)) continue;
    entries.set(item.id, { id: item.id, title: short(item.title), author: short(item.author),
      shorts: item.shorts === true, duration: short(item.duration), position: time(item.position),
      channel: validChannel(item.channel) ? item.channel : "" });
  }
  return [...entries.values()];
}

function persist() {
  const snapshot = "save " + JSON.stringify(library);
  saves = saves.then(() => request(snapshot)).catch(() => toast(labels.persistError));
}

function toast(message) {
  const element = byId("toast");
  clearTimeout(toastTimer);
  element.textContent = message;
  element.hidden = false;
  toastTimer = setTimeout(() => { element.hidden = true; }, 2500);
}

function title(entry) { return entry.title || (entry.shorts ? labels.shorts : labels.video); }

function videoCard(entry, resume = false, queue = []) {
  const button = document.createElement("button");
  button.className = entry.shorts ? "entry short-entry" : "entry";
  button.type = "button";
  button.dataset.video = entry.id;
  const image = document.createElement("span");
  image.className = "entry-image";
  const thumbnail = document.createElement("img");
  thumbnail.className = "thumbnail";
  thumbnail.alt = "";
  thumbnail.loading = "lazy";
  thumbnail.src = "https://i.ytimg.com/vi/" + entry.id + "/mqdefault.jpg";
  image.append(thumbnail);
  if (entry.duration) {
    const duration = document.createElement("span");
    duration.className = "duration";
    duration.textContent = entry.duration;
    image.append(duration);
  }
  const text = document.createElement("span");
  text.className = "entry-copy";
  const heading = document.createElement("strong");
  heading.textContent = title(entry);
  const detail = document.createElement("small");
  detail.textContent = resume ? labels.resumeAt + " " + timestamp(entry.position) : entry.author || (entry.shorts ? labels.shorts : labels.video);
  text.append(heading, detail);
  button.append(image, text);
  button.onclick = () => {
    returnFocus = entry.id;
    openVideo({ ...entry, queue, start: resume || tab === "recent" ? entry.position : 0 });
  };
  return button;
}

function channelAvatar(channel) {
  const holder = document.createElement("span");
  holder.className = "avatar";
  holder.setAttribute("aria-hidden", "true");
  holder.textContent = Array.from(channel.name)[0] || "";
  if (typeof channel.avatar === "string" && /^https:\/\/yt3\.(?:ggpht\.com|googleusercontent\.com)\//.test(channel.avatar)) {
    const image = document.createElement("img");
    image.alt = "";
    image.src = channel.avatar;
    image.onerror = () => { holder.textContent = Array.from(channel.name)[0] || ""; };
    holder.replaceChildren(image);
  }
  return holder;
}

function channelCard(channel) {
  const button = document.createElement("button");
  button.type = "button";
  button.className = "channel-card";
  button.dataset.channel = channel.id;
  const text = document.createElement("span");
  text.className = "entry-copy";
  const name = document.createElement("strong");
  name.textContent = channel.name;
  text.append(name);
  if (channel.handle) {
    const handle = document.createElement("small");
    handle.textContent = channel.handle;
    text.append(handle);
  }
  button.append(channelAvatar(channel), text);
  button.onclick = () => void openChannel(channel);
  return button;
}

function renderLibrary() {
  for (const name of ["home", "shorts", "recent", "saved"]) byId(name).setAttribute("aria-pressed",
    String(tab === name || name === "shorts" && tab === "search" && search.onlyShorts));
  const resumed = tab === "home" ? library.recent.find(entry => entry.position >= 5) : null;
  byId("resume-section").hidden = !resumed;
  byId("resume-entry").replaceChildren(...(resumed ? [videoCard(resumed, true)] : []));
  const browsing = tab === "search";
  const viewingChannel = tab === "channel";
  const channels = browsing && !search.onlyShorts ? search.channels : [];
  const shortResults = browsing && !search.onlyShorts ? search.shorts : [];
  byId("search-shorts").hidden = !shortResults.length;
  byId("short-entries").replaceChildren(...shortResults.map(entry => videoCard(entry, false, shortResults)));
  byId("channel-results").hidden = !channels.length;
  byId("channels").replaceChildren(...channels.map(channelCard));
  byId("channel-head").hidden = byId("channel-tabs").hidden = !viewingChannel;
  if (viewingChannel) {
    byId("channel-videos").setAttribute("aria-pressed", String(!channelPage.shorts));
    byId("channel-shorts").setAttribute("aria-pressed", String(channelPage.shorts));
    byId("channel-avatar").replaceChildren(channelAvatar(channelPage));
    byId("channel-name").textContent = channelPage.name;
    byId("channel-handle").textContent = channelPage.handle;
    byId("channel-handle").hidden = !channelPage.handle;
  }
  const entries = viewingChannel ? channelPage.videos : browsing ? search.onlyShorts ? search.shorts : search.videos
    : tab === "home" ? featured.filter(entry => entry.id !== resumed?.id) : library[tab];
  const shortQueue = entries.filter(entry => entry.shorts);
  const status = viewingChannel ? channelPage.status : browsing ? search.status
    : entries.length ? "" : tab === "recent" ? "emptyRecent" : "emptySaved";
  byId("library-title").textContent = viewingChannel ? channelPage.shorts ? labels.shortsTab : labels.uploads
    : browsing ? search.onlyShorts ? labels.shortsTab : labels.results : tab === "home" ? labels.featured : labels[tab];
  byId("library-title").hidden = viewingChannel && channelPage.shorts
    || browsing && !entries.length && Boolean(channels.length || shortResults.length);
  byId("entries").replaceChildren(...entries.map(entry => videoCard(entry, false, entry.shorts ? shortQueue : [])));
  byId("entries").setAttribute("aria-busy", String(status === "searching" || status === "loadingChannel"));
  byId("empty").hidden = !status;
  byId("empty").textContent = status ? labels[status] : "";
  byId("search-web").hidden = !browsing || !["searchUnavailable", "localResults"].includes(status);
  byId("channel-web").hidden = !viewingChannel || status !== "channelUnavailable";
  if (byId("watch").hidden) byId("back").hidden = !viewingChannel;
}

function selectTab(name) {
  tab = name;
  search.run++;
  byId("library").scrollTop = 0;
  renderLibrary();
}

async function findVideos(query, onlyShorts = false) {
  if (tab === "search" && search.query === query && search.onlyShorts === onlyShorts && search.status === "searching") return;
  const run = search.run + 1;
  tab = "search";
  search = { run, query, onlyShorts, videos: [], shorts: [], channels: [], status: "searching" };
  byId("library").scrollTop = 0;
  renderLibrary();
  let answer;
  try { answer = await request("search " + query); } catch { answer = { unavailable: true }; }
  if (search.run !== run) return;
  search.videos = cleanList(answer.videos);
  search.shorts = cleanList(answer.shorts).filter(entry => entry.shorts);
  search.channels = Array.isArray(answer.channels)
    ? answer.channels.filter(item => validChannel(item?.id) && short(item.name)).slice(0, 4)
    : [];
  if (answer.unavailable) {
    const words = query.toLocaleLowerCase().split(/\s+/);
    search.videos = cleanList([...library.recent, ...library.saved, ...featured].filter(entry => {
      const text = (entry.title + " " + entry.author).toLocaleLowerCase();
      return words.every(word => text.includes(word));
    }));
    if (onlyShorts) search.shorts = search.videos.filter(entry => entry.shorts);
    search.status = (onlyShorts ? search.shorts : search.videos).length ? "localResults" : "searchUnavailable";
  } else {
    search.status = onlyShorts ? search.shorts.length ? "" : "noShorts"
      : search.videos.length || search.channels.length || search.shorts.length ? "" : "noResults";
  }
  renderLibrary();
}

async function openChannel(channel, shorts = false) {
  if (tab === "channel" && channelPage.id === channel.id && channelPage.shorts === shorts) {
    showWatch(false);
    return;
  }
  const previous = tab === "channel" ? channelPage.previous : {
    tab,
    scroll: byId("library").hidden ? libraryScroll : byId("library").scrollTop,
    id: channel.id
  };
  const next = { ...channel, previous, shorts, handle: channel.handle || "", videos: [], status: "loadingChannel" };
  tab = "channel";
  channelPage = next;
  returnFocus = undefined;
  libraryScroll = 0;
  showWatch(false);
  let answer;
  try { answer = await request((shorts ? "channel-shorts " : "channel ") + next.id); } catch { answer = { unavailable: true }; }
  if (tab !== "channel" || channelPage !== next) return;
  next.name = short(answer.name) || next.name;
  next.avatar = answer.avatar || next.avatar;
  next.videos = cleanList(answer.videos);
  next.status = answer.unavailable ? "channelUnavailable" : next.videos.length ? "" : shorts ? "noShorts" : "emptyChannel";
  renderLibrary();
}

function renderWatch() {
  const entry = current.entry;
  byId("video-title").textContent = title(entry);
  const author = byId("video-author");
  author.textContent = entry.author;
  author.hidden = !entry.author;
  author.disabled = !validChannel(entry.channel);
  const saved = library.saved.some(video => video.id === entry.id);
  const button = byId("save");
  button.setAttribute("aria-pressed", String(saved));
  button.ariaLabel = saved ? labels.unsave : labels.save;
  button.title = button.ariaLabel;
  button.firstElementChild.textContent = saved ? "♥" : "♡";
  const index = current.queue.findIndex(video => video.id === entry.id);
  byId("short-navigation").hidden = !entry.shorts || current.queue.length < 2;
  byId("previous-short").disabled = index < 1;
  byId("next-short").disabled = index < 0 || index >= current.queue.length - 1;
}

function renderPlaybackSetup() {
  const panel = byId("playback-setup");
  const button = byId("prepare-playback");
  const progress = byId("playback-setup-progress");
  const canPrepare = videoCodecsAvailable && playbackTools?.available && !playbackTools.ready;
  panel.hidden = videoCodecsAvailable && !canPrepare && !playbackSetupState;
  button.hidden = !canPrepare || preparingPlayback;
  progress.hidden = !preparingPlayback;
  progress.max = playbackTools?.total || 1;
  progress.value = playbackTools?.received || 0;
  progress.ariaLabel = labels.playbackDownloading;
  byId("playback-setup-message").textContent = !videoCodecsAvailable ? labels.playbackCodecs
    : labels[playbackSetupState || "playbackSetup"];
}

byId("prepare-playback").onclick = async () => {
  if (preparingPlayback) return;
  preparingPlayback = true;
  playbackSetupState = "playbackDownloading";
  renderPlaybackSetup();
  const updates = setInterval(async () => {
    try {
      const currentTools = await request("tools-status");
      if (preparingPlayback) {
        playbackTools = currentTools;
        renderPlaybackSetup();
      }
    } catch {}
  }, 400);
  try {
    playbackTools = await request("prepare-tools");
    playbackSetupState = "playbackPrepared";
  } catch (problem) {
    playbackSetupState = problem.message === "checksum" ? "playbackChecksum"
      : problem.message === "storage" ? "playbackStorage" : "playbackDownloadFailed";
  } finally {
    clearInterval(updates);
    preparingPlayback = false;
    renderPlaybackSetup();
  }
};

function showWatch(watch) {
  if (!watch && current) pausePlayer(current);
  if (watch && !byId("library").hidden) libraryScroll = byId("library").scrollTop;
  byId("library").hidden = watch;
  byId("watch").hidden = !watch;
  byId("back").hidden = !watch && tab !== "channel";
  byId("app-brand").hidden = watch;
  for (const id of ["watch-title", "watch-tools"]) byId(id).hidden = !watch;
  document.body.classList.toggle("watching", watch);
  if (watch) {
    byId("watch").scrollTop = 0;
    renderWatch();
  } else {
    closeTrackMenus();
    leaveFullscreen();
    renderLibrary();
    byId("library").scrollTop = libraryScroll;
    if (returnFocus) byId("library").querySelector('[data-video="' + returnFocus + '"]')?.focus({ preventScroll: true });
  }
}

function renderQuality(session) {
  if (current !== session) return;
  const details = byId("quality");
  const fixed = byId("quality-fixed");
  if (!session.loaded || session.failed) {
    details.open = false;
    details.hidden = fixed.hidden = true;
    return;
  }

  const tracks = session.display.dataset.source === "mp4" ? [] : session.player.getVideoTracks();
  const active = tracks.find(track => track.active);
  const family = active?.codecs?.split(".")[0];
  const byHeight = new Map();
  for (const track of tracks) {
    const size = resolution(track);
    if (!size || (family && track.codecs?.split(".")[0] !== family)) continue;
    if (!byHeight.has(size) || track.active) byHeight.set(size, track);
  }
  const options = [...byHeight.values()].sort((a, b) => resolution(b) - resolution(a));
  const height = resolution(active) || Math.min(session.display.videoWidth, session.display.videoHeight);
  const caption = height ? height + "p" : "";
  details.hidden = options.length < 2;
  fixed.hidden = !details.hidden || !caption;
  fixed.textContent = caption;
  fixed.title = labels.fixedQuality;
  if (details.hidden) {
    details.open = false;
    return;
  }

  const toggle = byId("quality-toggle");
  toggle.textContent = caption;
  toggle.ariaLabel = labels.quality + " · " + caption;
  toggle.title = labels.quality;
  byId("quality-list").replaceChildren(...options.map(track => {
    const button = document.createElement("button");
    button.type = "button";
    button.textContent = resolution(track) + "p";
    button.title = track.width + " × " + track.height;
    button.setAttribute("aria-pressed", String(Boolean(track.active)));
    button.onclick = () => {
      if (current !== session || !session.loaded) return;
      details.open = false;
      toggle.focus();
      if (!track.active) session.player.selectVideoTrack(track);
    };
    return button;
  }));
}

function resolution(track) {
  return Math.min(track?.width || 0, track?.height || 0);
}

function languageMatches(left, right) {
  return Boolean(left && right && left.toLowerCase().split("-")[0] === right.toLowerCase().split("-")[0]);
}

function audioTrackFor(player, language) {
  if (!language) return;
  const tracks = player.getAudioTracks();
  return tracks.find(track => track.language?.toLowerCase() === language.toLowerCase() && track.active)
    || tracks.find(track => track.language?.toLowerCase() === language.toLowerCase())
    || tracks.find(track => languageMatches(track.language, language) && track.active)
    || tracks.find(track => languageMatches(track.language, language));
}

function renderAudio(session) {
  if (current !== session) return;
  const details = byId("audio");
  const toggle = byId("audio-toggle");
  const tracks = session.loaded && !session.failed && session.display.dataset.source !== "mp4"
    ? session.player.getAudioTracks() : [];
  const byLanguage = new Map();
  for (const track of tracks) {
    if (!track.language || track.language === "und") continue;
    if (!byLanguage.has(track.language) || track.active) byLanguage.set(track.language, track);
  }
  details.hidden = byLanguage.size < 2;
  if (details.hidden) {
    details.open = false;
    return;
  }
  const names = new Intl.DisplayNames([document.documentElement.lang], { type: "language", fallback: "code" });
  const active = tracks.find(track => track.active);
  toggle.textContent = active?.language?.split("-")[0].toUpperCase() || labels.videoAudio;
  toggle.ariaLabel = labels.audioTrack;
  toggle.title = labels.audioTrack;
  const options = [...byLanguage.values()].sort((a, b) =>
    Number(languageMatches(b.language, session.originalAudio)) - Number(languageMatches(a.language, session.originalAudio))
    || a.language.localeCompare(b.language));
  byId("audio-list").replaceChildren(...options.map(track => {
    const button = document.createElement("button");
    button.type = "button";
    let name = track.language;
    try { name = names.of(track.language); } catch {}
    button.textContent = name + (languageMatches(track.language, session.originalAudio) ? " · " + labels.originalAudio : "");
    button.setAttribute("aria-pressed", String(Boolean(track.active)));
    button.onclick = () => {
      if (current !== session || !session.loaded) return;
      session.audioLanguage = track.language;
      details.open = false;
      toggle.focus();
      if (!track.active) session.player.selectAudioTrack(track);
    };
    return button;
  }));
}

function closeTrackMenus() {
  for (const id of ["quality", "audio"]) byId(id).open = false;
}

document.addEventListener("pointerdown", event => {
  for (const id of ["quality", "audio"]) {
    const details = byId(id);
    if (details.open && !details.contains(event.target)) details.open = false;
  }
});
document.addEventListener("fullscreenchange", closeTrackMenus);

function leaveFullscreen() {
  if (document.fullscreenElement) void document.exitFullscreen().catch(() => {});
}

function status(message, retry = false, error = false) {
  byId("player-notice").hidden = !message && !error;
  byId("player-status").textContent = message;
  byId("player-status").hidden = !message;
  byId("recovery-actions").hidden = !error;
  byId("retry").hidden = !retry;
}

shaka.polyfill.installAll();
const streamTicketHeader = "x-pocket-slate-stream";
shaka.net.NetworkingEngine.registerScheme("https", (url, options, type, progress, headersReceived) => {
  const started = performance.now();
  const ticket = options.headers[streamTicketHeader];
  const range = options.headers["Range"] || options.headers.range || "-";
  const controller = new AbortController();
  const response = request("media " + ticket + " " + range + " " + url, controller.signal).then(reply => {
    const data = Uint8Array.fromBase64(reply.data);
    headersReceived?.(reply.headers);
    progress?.(performance.now() - started, data.byteLength, 0);
    return { uri: reply.url, originalUri: url, data: data.buffer, headers: reply.headers };
  }).catch(problem => {
    if (controller.signal.aborted) return shaka.util.AbortableOperation.aborted().promise;
    const { Severity, Category, Code } = shaka.util.Error;
    throw new shaka.util.Error(Severity.RECOVERABLE, Category.NETWORK, Code.HTTP_ERROR, "", problem, type);
  });
  return new shaka.util.AbortableOperation(response, () => {
    controller.abort();
    return Promise.resolve();
  });
}, shaka.net.NetworkingEngine.PluginPriority.APPLICATION);

function openVideo(video, force = false) {
  const start = time(video.start);
  if (current?.entry.id === video.id && !current.failed && !force &&
      (!start || Math.abs(current.position - start) < 2)) {
    showWatch(true);
    return;
  }

  const previous = current;
  const known = library.saved.find(item => item.id === video.id) || library.recent.find(item => item.id === video.id);
  const entry = { id: video.id, title: short(video.title || known?.title), author: short(video.author || known?.author),
    shorts: Boolean(video.shorts || known?.shorts), duration: short(video.duration || known?.duration), position: start,
    channel: validChannel(video.channel) ? video.channel : known?.channel || "" };
  const display = document.createElement("video");
  display.controls = true;
  display.playsInline = true;
  display.controlsList.add("nodownload", "noremoteplayback");
  display.disablePictureInPicture = true;
  display.setAttribute("aria-label", entry.title || labels.video);
  const queue = video.queue || (current?.entry.id === entry.id ? current.queue : []);
  const session = { entry, queue, display, player: null, failed: false, remembered: false, loaded: false,
    position: start, savedPosition: start, originalAudio: "", audioLanguage: "" };
  current = session;
  if (previous) {
    pausePlayer(previous);
    void previous.player?.destroy().catch(() => {});
  }

  const slot = byId("player");
  byId("watch").classList.toggle("watching-short", entry.shorts);
  slot.dataset.state = "loading";
  delete slot.dataset.error;
  slot.replaceChildren(display);
  renderQuality(session);
  renderAudio(session);
  showWatch(true);
  status(labels.loading);
  if (!entry.title || entry.shorts && !entry.author && queue.length < 2) {
    void fetchMetadata(session).then(() => fillShortQueue(session));
  } else {
    void fillShortQueue(session);
  }
  void startPlayback(session, start);
}

async function startPlayback(session, start) {
  const video = session.display;
  video.addEventListener("resize", () => renderQuality(session));
  video.addEventListener("playing", () => {
    if (current !== session || session.failed) return;
    if (!playerIsVisible()) {
      pausePlayer(session);
      return;
    }
    byId("player").dataset.state = "playing";
    status("");
    if (!session.remembered) {
      session.remembered = true;
      library.recent = [session.entry, ...library.recent.filter(entry => entry.id !== session.entry.id)].slice(0, limit);
      persist();
    }
  });
  video.addEventListener("timeupdate", () => {
    if (current === session && session.loaded && !video.ended && !video.paused) rememberPosition(session);
  });
  video.addEventListener("pause", () => {
    if (current !== session || !session.loaded || session.failed || video.ended) return;
    byId("player").dataset.state = "paused";
    rememberPosition(session, true);
  });
  video.addEventListener("ended", () => {
    if (current !== session || session.failed) return;
    byId("player").dataset.state = "ended";
    session.entry.position = session.position = 0;
    storePosition(session, true);
  });

  let phase = "attach";
  try {
    if (!videoCodecsAvailable || !shaka.Player.isBrowserSupported()) throw new Error("unsupported");
    const player = new shaka.Player();
    session.player = player;
    await player.attach(video);
    if (current !== session) return;
    player.configure({
      abr: { enabled: false, defaultBandwidthEstimate: 3000000, restrictions: { maxHeight: 720 } },
      preferredVideo: [{ codec: "avc1" }],
      preferredAudio: [{ codec: "mp4a.40.2" }],
      streaming: { bufferingGoal: 15, rebufferingGoal: 2, retryParameters: { maxAttempts: 2 } },
      manifest: { retryParameters: { maxAttempts: 2 } }
    });
    function renderTracks() {
      renderQuality(session);
      renderAudio(session);
    }

    for (const event of ["trackschanged", "variantchanged", "audiotrackchanged"]) {
      player.addEventListener(event, renderTracks);
    }
    const network = player.getNetworkingEngine();
    let ticket;
    network.registerRequestFilter((type, options) => {
      if (ticket) options.headers[streamTicketHeader] = ticket;
    });
    const supportsMp4 = Boolean(video.canPlayType('video/mp4; codecs="avc1.42001E,mp4a.40.2"'));
    const kind = {
      hls: { command: "stream", mime: "application/vnd.apple.mpegurl" },
      dash: { command: "dash", mime: "application/dash+xml" },
      mp4: { command: "progressive", mime: "video/mp4" }
    };

    async function loadNext(candidates, position) {
      let lastError;
      for (const source of candidates) {
        if (current !== session) return;
        phase = source;
        try {
          const stream = await request(kind[source].command + " " + session.entry.id);
          if (current !== session) return;
          ticket = stream.ticket;
          session.originalAudio ||= stream.language || "";
          const language = session.audioLanguage || session.originalAudio;
          player.configure({ preferredAudio: [{ language, codec: "mp4a.40.2" }] });
          await player.load(stream.url, position || undefined, kind[source].mime);
          if (current !== session) return;
          const preferred = audioTrackFor(player, language);
          if (preferred && !preferred.active) player.selectAudioTrack(preferred);
          if (source === "hls") {
            const videoTracks = player.getVideoTracks();
            const resolutions = new Set(videoTracks.map(resolution).filter(Boolean));
            const chosen = player.getAudioTracks().find(track => track.active);
            if ((!preferred && language && chosen?.language && chosen.language !== "und")
                || (stream.adaptiveResolutions > 1 && resolutions.size < 2)) {
              throw new Error("HLS is missing alternate resolutions or the original audio");
            }
          }
          return finishLoading();
        } catch (problem) {
          if (current !== session) return;
          if (problem.message === "resolver") throw problem;
          video.dataset[source + "Failure"] = playbackDetails(phase, problem);
          lastError = problem;
        }
      }
      throw lastError || new Error("stream");
    }

    player.addEventListener("error", async event => {
      if (current !== session || !session.loaded || session.failed) return;
      const candidates = phase === "hls" ? ["dash"] : [];
      if (phase !== "mp4" && supportsMp4) candidates.push("mp4");
      if (!candidates.length) {
        failed(session, event.detail?.code);
        return;
      }
      if (video.currentTime > 0) rememberPosition(session, true);
      session.loaded = false;
      renderTracks();
      video.pause();
      byId("player").dataset.state = "loading";
      status(labels.loading);
      video.dataset[phase + "Failure"] = playbackDetails(phase, event.detail);
      try {
        await loadNext(candidates, session.position);
      } catch (problem) {
        video.dataset.failure = playbackDetails(phase, problem);
        failed(session, problem.code ?? event.detail?.code);
      }
    });

    async function finishLoading() {
      video.dataset.source = phase;
      session.loaded = true;
      renderTracks();
      byId("player").dataset.state = "ready";
      status("");
      if (!playerIsVisible()) return;
      try {
        await video.play();
      } catch (problem) {
        if (problem.name !== "NotAllowedError" && problem.name !== "AbortError") failed(session, problem.code);
      }
    }

    await loadNext(supportsMp4 ? ["hls", "dash", "mp4"] : ["hls", "dash"], start);
  } catch (problem) {
    video.dataset.failure = playbackDetails(phase, problem);
    failed(session, problem.code, problem.message === "resolver");
  }
}

function playbackDetails(phase, problem) {
  const detail = problem.data?.slice(0, 2).map(item => item?.message ?? (typeof item === "string" ? item : ""));
  return [phase, problem.name, problem.message, ...(detail ?? [])]
    .filter(Boolean).join(" ").replace(/https?:\S+/g, "(media URL)").slice(0, 350);
}

function fetchMetadata(session) {
  return request("metadata " + session.entry.id).then(result => {
    if (current !== session) return;
    session.entry.title = short(result.title);
    session.entry.author = short(result.author);
    renderWatch();
    if (session.remembered || library.saved.some(video => video.id === session.entry.id)) persist();
  }).catch(() => {});
}

function failed(session, code, missingResolver = false) {
  if (current !== session || session.failed) return;
  if (session.display.currentTime > 0) rememberPosition(session, true);
  else storePosition(session, true);
  session.failed = true;
  renderQuality(session);
  session.display.pause();
  leaveFullscreen();
  if (Number.isInteger(code)) {
    const context = playerIsVisible() ? "visible" : "hidden";
    request("error " + code + " " + context + " " + session.position).catch(console.error);
  }
  byId("player").dataset.state = "error";
  byId("player").dataset.error = code ?? "";
  const message = !videoCodecsAvailable ? labels.playbackCodecs
    : missingResolver ? labels.resolver : session.remembered ? labels.interrupted : labels.unavailable;
  status(message, true, true);
}

function playerIsVisible() {
  return visible && !document.hidden && !byId("watch").hidden;
}

function rememberPosition(session, flush = false) {
  if (!session.loaded || session.display.ended) return;
  const position = session.display.currentTime;
  if (Number.isFinite(position) && position >= 0 && position <= 86400) {
    session.entry.position = session.position = Math.floor(position);
    storePosition(session, flush);
  }
}

function storePosition(session, flush) {
  const offset = Math.abs(session.savedPosition - session.position);
  if (!session.remembered || !offset || (!flush && offset < 15)) return;
  session.savedPosition = session.position;
  persist();
}

function pausePlayer(session) {
  rememberPosition(session, true);
  session.display.pause();
}

function focusLink() {
  showWatch(false);
  byId("video-link").select();
}

function setup(response) {
  const settings = response?.settings;
  if (settings) {
    labels = settings.language?.startsWith("ru") ? copy.ru : copy.en;
    document.documentElement.lang = labels === copy.ru ? "ru" : "en";
    for (const key of ["base", "panel", "raised", "ink", "muted", "focus"]) {
      if (/^#[0-9a-f]{6}$/.test(settings[key])) document.documentElement.style.setProperty("--" + key, settings[key]);
    }
  }
  library = { recent: cleanList(response?.library?.recent), saved: cleanList(response?.library?.saved) };
  playbackTools = response?.tools;
  renderPlaybackSetup();
  for (const element of document.querySelectorAll("[data-label]")) element.textContent = labels[element.dataset.label];
  byId("video-link").placeholder = labels.searchHint;
  byId("clear-search").ariaLabel = labels.clear;
  for (const id of ["back", "minimize"]) {
    byId(id).ariaLabel = labels[id];
    byId(id).title = labels[id];
  }
  for (const [id, label] of [["previous-short", "previousShort"], ["next-short", "nextShort"]]) {
    byId(id).ariaLabel = byId(id).title = labels[label];
  }
  byId("open-youtube").ariaLabel = byId("open-youtube").title = labels.onYoutube;
  byId("phone-home").ariaLabel = byId("phone-home").title = labels.phoneHome;
  renderLibrary();
}

byId("open-video").onsubmit = event => {
  event.preventDefault();
  const link = byId("video-link");
  const value = link.value.trim();
  const entry = parseVideo(value);
  const error = byId("link-error");
  error.hidden = true;
  if (entry) {
    returnFocus = undefined;
    openVideo(entry);
    return;
  }
  if (/^(?:https?:\/\/|(?:www\.)?(?:youtube\.com|youtu\.be)(?:\/|$))/i.test(value)) {
    error.textContent = labels.invalid;
    error.hidden = false;
    link.focus();
    return;
  }
  if (value) void findVideos(value.slice(0, maxQuery), tab === "search" && search.onlyShorts);
};
byId("video-link").oninput = () => {
  byId("link-error").hidden = true;
  byId("clear-search").hidden = !byId("video-link").value;
};
byId("clear-search").onclick = () => {
  const input = byId("video-link");
  input.value = "";
  input.oninput();
  if (tab === "search") selectTab("home");
  input.focus();
};
byId("search-web").onclick = () => { if (search.query) request("search-web " + search.query).catch(console.error); };
byId("channel-web").onclick = () => {
  if (channelPage) request((channelPage.shorts ? "channel-shorts-web " : "channel-web ") + channelPage.id).catch(console.error);
};
byId("channel-videos").onclick = () => { if (channelPage) void openChannel(channelPage, false); };
byId("channel-shorts").onclick = () => { if (channelPage) void openChannel(channelPage, true); };
async function fillShortQueue(session) {
  if (current !== session || !session.entry.shorts || session.queue.length >= 2) return;
  const entry = session.entry;
  const channel = validChannel(entry.channel);
  try {
    const reply = await request(channel ? "channel-shorts " + entry.channel
      : "search " + (entry.author || "#shorts").slice(0, maxQuery));
    if (current !== session) return;
    const entries = cleanList(channel ? reply.videos : reply.shorts).filter(video => video.shorts);
    if (!entries.length) return;
    session.queue = entries.some(video => video.id === entry.id) ? entries : [entry, ...entries];
    if (!byId("watch").hidden) renderWatch();
  } catch {
    // The current Short remains playable without a queue.
  }
}

function activeShortQueue() {
  return !byId("watch").hidden && current?.entry.shorts && current.queue.length > 1;
}

function moveShort(offset) {
  if (!activeShortQueue()) return false;
  const index = current.queue.findIndex(entry => entry.id === current.entry.id);
  const next = index >= 0 ? current.queue[index + offset] : undefined;
  if (!next) return false;
  returnFocus = next.id;
  openVideo({ ...next, queue: current.queue });
  return true;
}

byId("previous-short").onclick = () => moveShort(-1);
byId("next-short").onclick = () => moveShort(1);

const shortPlayer = byId("player");
let lastShortWheel = -Infinity;
let shortWheelDelta = 0;
let shortWheelHandled = false;
shortPlayer.addEventListener("wheel", event => {
  if (!activeShortQueue() || event.ctrlKey || !event.deltaY || Math.abs(event.deltaX) > Math.abs(event.deltaY)) return;
  event.preventDefault();
  const now = performance.now();
  if (now - lastShortWheel > 180) {
    shortWheelDelta = 0;
    shortWheelHandled = false;
  }
  lastShortWheel = now;
  if (shortWheelHandled) return;

  const delta = event.deltaY * (event.deltaMode === 1 ? 16 : event.deltaMode === 2 ? shortPlayer.clientHeight : 1);
  if (Math.sign(delta) !== Math.sign(shortWheelDelta)) shortWheelDelta = 0;
  shortWheelDelta += delta;
  if (Math.abs(shortWheelDelta) >= 30) {
    shortWheelHandled = true;
    moveShort(Math.sign(shortWheelDelta));
  }
}, { passive: false, capture: true });

let shortDrag;
let suppressShortClickUntil = 0;
shortPlayer.addEventListener("pointerdown", event => {
  if (!activeShortQueue() || !event.isPrimary || event.button !== 0 || event.target !== current.display) return;
  const videoBounds = current.display.getBoundingClientRect();
  // Native controls live inside the video element's shadow DOM. Keep its bottom strip available for seeking.
  if (event.clientY >= videoBounds.bottom - 56) return;
  shortDrag = { pointerId: event.pointerId, session: current, x: event.clientX, y: event.clientY };
}, true);

document.addEventListener("pointercancel", event => {
  if (shortDrag?.pointerId === event.pointerId) shortDrag = undefined;
}, true);

document.addEventListener("pointerup", event => {
  if (shortDrag?.pointerId !== event.pointerId) return;
  const drag = shortDrag;
  shortDrag = undefined;
  if (current !== drag.session || !activeShortQueue()) return;

  const dy = event.clientY - drag.y;
  const dx = event.clientX - drag.x;
  if (Math.abs(dy) < 44 || Math.abs(dy) < 1.4 * Math.abs(dx)) return;
  event.preventDefault();
  event.stopPropagation();
  suppressShortClickUntil = performance.now() + 260;
  moveShort(dy < 0 ? 1 : -1);
}, true);

document.addEventListener("click", event => {
  if (performance.now() > suppressShortClickUntil || !shortPlayer.contains(event.target)) return;
  suppressShortClickUntil = 0;
  event.preventDefault();
  event.stopPropagation();
}, true);
byId("back").onclick = () => {
  if (!byId("watch").hidden) {
    showWatch(false);
  } else if (tab === "channel") {
    const previous = channelPage.previous;
    tab = previous.tab;
    renderLibrary();
    byId("library").scrollTop = previous.scroll;
    byId("channels").querySelector('[data-channel="' + previous.id + '"]')?.focus({ preventScroll: true });
  }
};
byId("video-author").onclick = () => {
  if (validChannel(current?.entry.channel)) {
    void openChannel({ id: current.entry.channel, name: current.entry.author });
  }
};
byId("minimize").onclick = () => request("minimize").catch(console.error);
byId("phone-home").onclick = () => request("home").catch(console.error);
byId("retry").onclick = () => openVideo({ ...current.entry, start: current.position }, true);
function openOnYouTube() {
  if (!current) return;
  pausePlayer(current);
  request((current.entry.shorts ? "open-short " : "open ") + current.entry.id + " " + time(current.position)).catch(console.error);
}
byId("open-youtube").onclick = openOnYouTube;
byId("open-youtube-from-error").onclick = openOnYouTube;
byId("save").onclick = () => {
  const entry = current.entry;
  const remaining = library.saved.filter(video => video.id !== entry.id);
  library.saved = remaining.length === library.saved.length ? [entry, ...remaining].slice(0, limit) : remaining;
  persist();
  renderWatch();
};
for (const name of ["home", "recent", "saved"]) byId(name).onclick = () => selectTab(name);
byId("shorts").onclick = () => {
  const value = byId("video-link").value.trim();
  const query = value && !/^(?:https?:\/\/|(?:www\.)?(?:youtube\.com|youtu\.be)(?:\/|$))/i.test(value)
    ? value : "#shorts";
  void findVideos(query.slice(0, maxQuery), true);
};

window.addEventListener("phone-focus-search", focusLink);
window.addEventListener("phone-paste", event => {
  const link = byId("video-link");
  if (document.activeElement !== link) return;
  const start = link.selectionStart;
  const end = link.selectionEnd;
  const value = String(event.detail).replace(/[\r\n]/g, " ").slice(0, link.maxLength - link.value.length + end - start);
  link.setRangeText(value, start, end, "end");
  link.oninput();
  byId("link-error").hidden = true;
});
window.addEventListener("phone-visibility", event => {
  visible = Boolean(event.detail);
  if (current && !playerIsVisible()) pausePlayer(current);
});
window.addEventListener("phone-held-display", event => {
  document.body.classList.toggle("held-display", Boolean(event.detail));
});
document.addEventListener("visibilitychange", () => {
  if (current && !playerIsVisible()) pausePlayer(current);
});
request("setup").then(setup).catch(() => {
  setup();
  toast(labels.persistError);
});
