"use strict";

const byId = id => document.getElementById(id);
const copy = {
  en: {
    add: "Add link", minimize: "Minimize into the world", library: "Your library", saved: "Saved", recent: "Recently played",
    search: "Search your library", firstTitle: "Start listening", firstCaption: "Add a public track or playlist from SoundCloud.",
    sample: "Try a track", continue: "Recently played", playAgain: "Play again",
    emptySaved: "Save a track or playlist with the heart to find it here.", emptyRecent: "Tracks you play appear here.",
    noResults: "Nothing matches your search.", back: "Back to library", addCancel: "Close", importHint: "Public track or playlist link",
    open: "Open player", invalid: "Paste a direct soundcloud.com link to a track or playlist.", loading: "Loading from SoundCloud…",
    play: "Play", pause: "Pause", previous: "Previous track", next: "Next track", seek: "Playback position", volume: "Volume",
    save: "Save to library", unsave: "Remove from library", queue: "Playlist",
    unavailable: "SoundCloud could not load this track or playlist.", stalled: "Playback did not start. Try the SoundCloud player below.",
    persistError: "Could not save your library.", track: "Track", playlist: "Playlist", provider: "SoundCloud player"
  },
  ru: {
    add: "Добавить", minimize: "Свернуть и вернуться в игру", library: "Моя музыка", saved: "Сохранённое", recent: "Недавнее",
    search: "Поиск по библиотеке", firstTitle: "Включи музыку", firstCaption: "Добавь публичный трек или плейлист с SoundCloud.",
    sample: "Попробовать трек", continue: "Слушали недавно", playAgain: "Слушать снова",
    emptySaved: "Нажми на сердечко в плеере, чтобы сохранить трек или плейлист.", emptyRecent: "Здесь появятся треки, которые ты слушал.",
    noResults: "Ничего не нашлось.", back: "Назад в библиотеку", addCancel: "Закрыть", importHint: "Ссылка на публичный трек или плейлист",
    open: "Открыть плеер", invalid: "Вставь прямую ссылку soundcloud.com на трек или плейлист.", loading: "Загружаем с SoundCloud…",
    play: "Воспроизвести", pause: "Пауза", previous: "Предыдущий трек", next: "Следующий трек", seek: "Позиция воспроизведения", volume: "Громкость",
    save: "Сохранить в библиотеку", unsave: "Убрать из библиотеки", queue: "Плейлист",
    unavailable: "SoundCloud не смог загрузить трек или плейлист.", stalled: "Трек не запустился. Попробуй нажать Play в плеере SoundCloud ниже.",
    persistError: "Не удалось сохранить библиотеку.", track: "Трек", playlist: "Плейлист", provider: "Плеер SoundCloud"
  }
};

const example = { url: "https://soundcloud.com/forss/flickermood", title: "Flickermood", author: "Forss", art: "" };
const widgetOrigin = "https://w.soundcloud.com";
const recordLimit = 45;
let labels = copy.en;
let library = { saved: [], recent: [], volume: 100 };
let tab = "saved";
let current = null;
let widgetScript;
let toastTimer;
let saves = Promise.resolve();

function request(value) {
  return new Promise((resolve, reject) => {
    if (typeof window.inlayQuery !== "function") {
      reject(new Error("Missing Inlay Web bridge"));
      return;
    }
    window.inlayQuery({
      request: value,
      onSuccess: response => {
        try {
          const result = JSON.parse(response);
          if (!result.ok) throw new Error("SoundCloud library request failed");
          resolve(result);
        } catch (error) {
          reject(error);
        }
      },
      onFailure: reject
    });
  });
}

function trackUrl(value) {
  try {
    const input = value.trim();
    const url = new URL(input.includes("://") ? input : "https://" + input);
    if (url.protocol !== "https:" || url.port || url.username || url.password
        || !["soundcloud.com", "www.soundcloud.com", "m.soundcloud.com"].includes(url.hostname)
        || !/^\/[\w-]+\/(?:sets\/)?[\w-]+\/?$/.test(url.pathname)) return "";
    return "https://soundcloud.com" + url.pathname.replace(/\/$/, "");
  } catch {
    return "";
  }
}

function artworkUrl(value) {
  if (typeof value !== "string" || !/^https:\/\/i1\.sndcdn\.com\/[a-z0-9_-]+\.(jpg|png)$/i.test(value)) return "";
  return value.replace(/-(?:large|t\d+x\d+)\./, "-t500x500.");
}

function short(value) {
  return typeof value === "string" ? value.trim().slice(0, 170) : "";
}

function cleanEntry(value) {
  const url = trackUrl(short(value?.url));
  if (!url) return null;
  const slug = url.split("/").at(-1).replaceAll("-", " ");
  return { url, title: short(value.title) || slug, author: short(value.author), art: artworkUrl(value.art) };
}

function cleanList(value) {
  if (!Array.isArray(value)) return [];
  const entries = new Map();
  for (const raw of value.slice(0, recordLimit)) {
    const entry = cleanEntry(raw);
    if (entry && !entries.has(entry.url)) entries.set(entry.url, entry);
  }
  return [...entries.values()];
}

function persist() {
  const data = "save " + JSON.stringify(library);
  saves = saves.then(() => request(data)).catch(() => toast(labels.persistError));
}

function toast(message) {
  const element = byId("toast");
  clearTimeout(toastTimer);
  element.textContent = message;
  element.hidden = false;
  toastTimer = setTimeout(() => { element.hidden = true; }, 2800);
}

function picture(image, url, placeholder = "soundcloud.png") {
  const source = url || placeholder;
  if (image.getAttribute("src") === source) return;
  image.onerror = url ? () => { image.onerror = null; image.src = placeholder; } : null;
  image.src = source;
}

function isPlaylist(entry) {
  return entry.url.includes("/sets/");
}

function subtitle(entry) {
  return entry.author || (isPlaylist(entry) ? labels.playlist : labels.track);
}

function row(entry, callback) {
  const button = document.createElement("button");
  button.type = "button";
  button.className = "row";
  const thumb = document.createElement("span");
  thumb.className = "thumb";
  const image = document.createElement("img");
  image.alt = "";
  image.loading = "lazy";
  picture(image, entry.art);
  thumb.append(image);
  const title = document.createElement("strong");
  title.textContent = entry.title;
  const detail = document.createElement("small");
  detail.textContent = subtitle(entry);
  const text = document.createElement("span");
  text.className = "row-copy";
  text.append(title, detail);
  const right = document.createElement("span");
  right.className = "chevron";
  right.ariaHidden = "true";
  button.append(thumb, text, right);
  button.addEventListener("click", callback);
  return button;
}

function renderLibrary() {
  const last = library.recent[0];
  const featured = last || example;
  byId("feature-title").textContent = last ? last.title : labels.firstTitle;
  byId("feature-caption").textContent = last ? subtitle(last) : labels.firstCaption;
  byId("feature-action").textContent = last ? labels.playAgain : labels.sample;
  byId("feature-action").onclick = () => openPlayer(featured);
  picture(byId("feature").querySelector("img"), last?.art);
  byId("saved-tab").ariaPressed = String(tab === "saved");
  byId("recent-tab").ariaPressed = String(tab === "recent");

  const query = byId("search").value.trim().toLocaleLowerCase();
  const sources = query ? new Map([...library.recent, ...library.saved].map(entry => [entry.url, entry])).values() : library[tab];
  const matches = [...sources].filter(entry => (entry.title + " " + entry.author).toLocaleLowerCase().includes(query));
  const rows = matches.map(entry => row(entry, () => openPlayer(entry)));
  byId("entries").replaceChildren(...rows);
  const empty = byId("empty");
  empty.hidden = rows.length > 0;
  empty.textContent = query ? labels.noResults : tab === "saved" ? labels.emptySaved : labels.emptyRecent;
}

function showPlayer(visible) {
  byId("library-view").hidden = visible;
  byId("player-view").hidden = !visible;
  byId("back").hidden = !visible;
  byId("mini").hidden = visible || !current;
  if (visible) byId("player-view").scrollTop = 0;
  else renderLibrary();
}

function loadWidgetScript() {
  if (window.SC?.Widget) return Promise.resolve();
  if (widgetScript) return widgetScript;
  widgetScript = new Promise((resolve, reject) => {
    const script = document.createElement("script");
    script.src = widgetOrigin + "/player/api.js";
    script.onload = resolve;
    script.onerror = () => {
      script.remove();
      reject(new Error("Could not load SoundCloud Widget API"));
    };
    document.head.append(script);
  }).catch(error => {
    widgetScript = null;
    throw error;
  });
  return widgetScript;
}

function openPlayer(entry) {
  if (current?.entry.url === entry.url && !current.failed) {
    showPlayer(true);
    return;
  }
  disposePlayer();
  const session = {
    entry, track: entry, queue: [], index: 0, position: 0, duration: 0, ready: false,
    playing: false, failed: false, timeout: 0, startTimer: 0
  };
  current = session;
  showPlayer(true);
  renderPlayer();
  renderQueue();
  status(labels.loading);
  session.timeout = setTimeout(() => fail(session), 18000);
  loadWidgetScript().then(() => {
    if (session !== current || session.failed) return;
    const iframe = document.createElement("iframe");
    iframe.title = "SoundCloud";
    iframe.allow = "autoplay";
    iframe.referrerPolicy = "no-referrer";
    iframe.sandbox = "allow-scripts allow-same-origin allow-popups";
    const params = new URLSearchParams({
      url: entry.url, auto_play: "false", visual: "false", show_artwork: "true", show_comments: "false"
    });
    iframe.src = widgetOrigin + "/player/?" + params;
    byId("widget-slot").replaceChildren(iframe);
    byId("provider").hidden = false;
    const widget = window.SC.Widget(iframe);
    const events = window.SC.Widget.Events;
    session.widget = widget;
    session.handlers = [events.READY, events.PLAY, events.PAUSE, events.PLAY_PROGRESS, events.SEEK, events.FINISH, events.ERROR];
    widget.bind(events.READY, () => {
      if (session !== current) return;
      clearTimeout(session.timeout);
      session.failed = false;
      session.ready = true;
      widget.setVolume(library.volume);
      status("");
      refreshTrack(session);
      widget.getSounds(sounds => {
        if (session !== current || !Array.isArray(sounds)) return;
        session.queue = sounds.slice(0, 100).map((sound, index) => soundEntry(sound, entry, index));
        renderQueue();
        renderTransport();
      });
      renderPlayer();
    });
    widget.bind(events.PLAY, () => {
      if (session !== current) return;
      clearTimeout(session.startTimer);
      session.playing = true;
      status("");
      renderTransport();
      refreshTrack(session, true);
    });
    widget.bind(events.PAUSE, () => {
      if (session !== current) return;
      clearTimeout(session.startTimer);
      session.playing = false;
      renderTransport();
    });
    widget.bind(events.PLAY_PROGRESS, event => {
      if (session !== current) return;
      session.position = Number(event.currentPosition) || 0;
      renderTime();
    });
    widget.bind(events.SEEK, event => {
      if (session !== current) return;
      session.position = Number(event.currentPosition) || 0;
      renderTime();
    });
    widget.bind(events.FINISH, () => {
      if (session !== current) return;
      session.playing = false;
      renderTransport();
    });
    widget.bind(events.ERROR, () => fail(session));
  }).catch(() => fail(session));
}

function disposePlayer() {
  if (!current) return;
  clearTimeout(current.timeout);
  clearTimeout(current.startTimer);
  if (current.widget) {
    for (const event of current.handlers) current.widget.unbind(event);
  }
  byId("widget-slot").replaceChildren();
  byId("provider").hidden = true;
  byId("provider").open = false;
}

function status(message) { byId("player-status").textContent = message; }

function fail(session) {
  if (session !== current) return;
  clearTimeout(session.timeout);
  clearTimeout(session.startTimer);
  session.failed = true;
  session.ready = false;
  session.playing = false;
  status(labels.unavailable);
  renderTransport();
}

function soundEntry(sound, fallback, index = -1) {
  const title = short(sound?.title);
  return {
    url: trackUrl(short(sound?.permalink_url)) || fallback.url,
    title: title || (index < 0 ? fallback.title : labels.track + " " + (index + 1)),
    author: short(sound?.user?.username) || fallback.author,
    art: artworkUrl(sound?.artwork_url || sound?.user?.avatar_url) || fallback.art
  };
}

function refreshTrack(session, remember = false) {
  const widget = session.widget;
  widget.getDuration(duration => {
    if (session !== current) return;
    session.duration = Number(duration) || 0;
    renderTime();
  });
  widget.getCurrentSoundIndex(index => {
    if (session !== current) return;
    session.index = Number(index) || 0;
    renderQueue();
    renderTransport();
  });
  widget.getCurrentSound(sound => {
    if (session !== current) return;
    session.track = soundEntry(sound, session.entry);
    if (!isPlaylist(session.entry)) {
      session.entry = { ...session.track, url: session.entry.url };
    } else {
      session.entry = { ...session.entry, art: session.entry.art || session.track.art };
    }
    if (remember) {
      library.recent = [session.entry, ...library.recent.filter(item => item.url !== session.entry.url)].slice(0, recordLimit);
      persist();
    }
    renderPlayer();
  });
}

function formatTime(ms) {
  const seconds = Math.max(0, Math.floor(ms / 1000));
  return Math.floor(seconds / 60) + ":" + String(seconds % 60).padStart(2, "0");
}

function renderTime() {
  const seek = byId("seek");
  seek.disabled = !current.ready || !current.duration;
  if (Number(seek.max) !== current.duration) seek.max = current.duration;
  if (document.activeElement !== seek || !seek.matches(":active")) seek.value = current.position;
  previewSeek(seek);
  byId("duration").textContent = formatTime(current.duration);
}

function paintSlider(slider) {
  const maximum = Number(slider.max);
  const progress = maximum > 0 ? 100 * Number(slider.value) / maximum : 0;
  slider.style.setProperty("--progress", progress + "%");
}

function previewSeek(seek) {
  paintSlider(seek);
  const time = formatTime(Number(seek.value));
  byId("elapsed").textContent = time;
  seek.setAttribute("aria-valuetext", time);
}

function renderVolume() {
  const slider = byId("volume");
  slider.value = library.volume;
  paintSlider(slider);
  const percent = library.volume + "%";
  byId("volume-value").textContent = percent;
  slider.setAttribute("aria-valuetext", percent);
}

function renderQueue() {
  byId("queue-section").hidden = current.queue.length < 2;
  const entries = current.queue.map((track, index) => {
    const button = row(track, () => current.widget.skip(index));
    button.disabled = !current.ready;
    button.setAttribute("aria-current", String(index === current.index));
    return button;
  });
  byId("queue").replaceChildren(...entries);
}

function renderTransport() {
  for (const key of ["play", "mini-play"]) {
    const button = byId(key);
    button.disabled = !current.ready;
    button.classList.toggle("is-playing", current.playing);
    button.ariaLabel = current.playing ? labels.pause : labels.play;
    button.title = button.ariaLabel;
  }
  byId("previous").disabled = !current.ready || current.index <= 0;
  byId("next").disabled = !current.ready || current.index >= current.queue.length - 1;
}

function renderPlayer() {
  const { entry, track } = current;
  const artwork = byId("artwork");
  if (artwork.dataset.source !== track.art) {
    artwork.dataset.source = track.art;
    const placeholder = byId("cover-placeholder");
    artwork.hidden = true;
    placeholder.hidden = false;
    artwork.onload = () => {
      artwork.hidden = false;
      placeholder.hidden = true;
    };
    if (track.art) artwork.src = track.art;
    else artwork.removeAttribute("src");
  }
  byId("track-title").textContent = track.title;
  byId("track-author").textContent = subtitle(track);
  byId("mini-title").textContent = track.title;
  byId("mini-author").textContent = subtitle(track);
  picture(byId("mini-artwork"), track.art);

  const save = byId("save");
  const saved = library.saved.some(item => item.url === entry.url);
  save.disabled = !current.ready && !saved;
  save.ariaPressed = String(saved);
  save.ariaLabel = saved ? labels.unsave : labels.save;
  save.title = save.ariaLabel;
  save.firstElementChild.textContent = saved ? "♥" : "♡";
  renderTime();
  renderTransport();
}

function togglePlayback() {
  const session = current;
  if (!session?.ready) return;
  clearTimeout(session.startTimer);
  if (session.playing) {
    session.widget.pause();
    return;
  }
  session.widget.play();
  session.startTimer = setTimeout(() => {
    if (current === session && !session.playing && !session.failed) {
      status(labels.stalled);
      byId("provider").open = true;
    }
  }, 6500);
}

function openImport() {
  byId("import-error").hidden = true;
  byId("import").showModal();
  byId("link").focus();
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
  const volume = response?.library?.volume;
  library = {
    saved: cleanList(response?.library?.saved),
    recent: cleanList(response?.library?.recent),
    volume: Number.isInteger(volume) && volume >= 0 && volume <= 100 ? volume : 100
  };
  renderVolume();
  for (const element of document.querySelectorAll("[data-label]")) element.textContent = labels[element.dataset.label];
  for (const [id, key] of Object.entries({ search: "search", add: "add", cancel: "addCancel", back: "back", minimize: "minimize", previous: "previous", next: "next", seek: "seek" })) {
    byId(id).ariaLabel = labels[key];
    byId(id).title = labels[key];
  }
  byId("search").placeholder = labels.search;
  renderLibrary();
}

byId("add").onclick = openImport;
byId("minimize").onclick = () => request("minimize").catch(console.error);
byId("cancel").onclick = () => byId("import").close();
byId("back").onclick = () => showPlayer(false);
byId("mini-track").onclick = () => showPlayer(true);
byId("play").onclick = togglePlayback;
byId("mini-play").onclick = togglePlayback;
byId("previous").onclick = () => current.widget.prev();
byId("next").onclick = () => current.widget.next();
byId("search").oninput = renderLibrary;
for (const name of ["saved", "recent"]) byId(name + "-tab").onclick = () => { tab = name; renderLibrary(); };
byId("seek").oninput = event => previewSeek(event.target);
byId("seek").onchange = event => {
  if (!current?.ready) return;
  current.position = Number(event.target.value);
  current.widget.seekTo(current.position);
};
byId("volume").oninput = event => {
  library.volume = Number(event.target.value);
  renderVolume();
  if (current?.ready) current.widget.setVolume(library.volume);
};
byId("volume").onchange = persist;
byId("save").onclick = () => {
  const entry = current.entry;
  const remaining = library.saved.filter(item => item.url !== entry.url);
  library.saved = remaining.length === library.saved.length ? [entry, ...remaining].slice(0, recordLimit) : remaining;
  persist();
  renderPlayer();
};
byId("import-form").onsubmit = event => {
  event.preventDefault();
  const input = byId("link");
  const entry = cleanEntry({ url: trackUrl(input.value) });
  if (!entry) {
    const error = byId("import-error");
    error.textContent = labels.invalid;
    error.hidden = false;
    input.focus();
    return;
  }
  input.value = "";
  byId("import").close();
  openPlayer(library.saved.find(item => item.url === entry.url) || library.recent.find(item => item.url === entry.url) || entry);
};
window.addEventListener("phone-focus-search", () => {
  if (byId("import").open) byId("link").select();
  else {
    showPlayer(false);
    byId("search").focus();
    byId("search").select();
  }
});
window.addEventListener("phone-paste", event => {
  const field = document.activeElement;
  if (!(field instanceof HTMLInputElement) || !["search", "text"].includes(field.type)) return;
  const start = field.selectionStart ?? field.value.length;
  const end = field.selectionEnd ?? start;
  const value = String(event.detail).replace(/[\r\n]/g, " ").slice(0, field.maxLength - field.value.length + end - start);
  if (field.type === "search") {
    field.value = (field.value.slice(0, start) + value + field.value.slice(end)).slice(0, field.maxLength);
  } else field.setRangeText(value, start, end, "end");
  field.dispatchEvent(new Event("input", { bubbles: true }));
});
request("setup").then(setup).catch(() => {
  setup();
  toast(labels.persistError);
});
