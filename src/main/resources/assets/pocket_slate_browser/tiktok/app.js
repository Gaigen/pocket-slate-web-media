"use strict";

const origin = "https://www.tiktok.com";
const allText = {
  en: {
    hint: "Search or paste a link", search: "Search", open: "Open", feed: "Feed", recent: "Recent", saved: "Saved",
    discover: "Explore TikTok", playFeed: "My clips", noFeed: "Your feed", feedHint: "Open a public playlist or save clips to watch them in a row.",
    noRecent: "No clips yet", recentHint: "Paste a public video link to start watching.",
    noSaved: "No saved clips", savedHint: "Tap the heart while watching to save a clip here.",
    invalid: "Paste a link to a public TikTok video or playlist.",
    searchError: "Could not open TikTok search. Try a shorter query.",
    loading: "Opening video…", failed: "TikTok could not play this clip here.",
    unavailable: "This clip is unavailable or private.", retry: "Try again", onTikTok: "Open on TikTok",
    back: "Back to clips", minimize: "Keep on phone", favorite: "Save clip",
    previous: "Previous clip", next: "Next clip", phoneHome: "Phone home", player: "TikTok video"
  },
  ru: {
    hint: "Поиск или ссылка", search: "Найти", open: "Открыть", feed: "Лента", recent: "Недавние", saved: "Сохранённые",
    discover: "Интересное в TikTok", playFeed: "Мои ролики", noFeed: "Твоя лента", feedHint: "Открой публичный плейлист или сохрани ролики, чтобы смотреть их подряд.",
    noRecent: "Здесь пока пусто", recentHint: "Вставьте ссылку на публичный ролик, чтобы его посмотреть.",
    noSaved: "Нет сохранённых роликов", savedHint: "Нажмите на сердечко во время просмотра, чтобы сохранить ролик.",
    invalid: "Вставьте ссылку на публичный ролик или плейлист TikTok.",
    searchError: "Не удалось открыть поиск TikTok. Попробуйте сократить запрос.",
    loading: "Открываем ролик…", failed: "TikTok не смог воспроизвести этот ролик в телефоне.",
    unavailable: "Ролик недоступен или закрыт.", retry: "Повторить", onTikTok: "Открыть в TikTok",
    back: "Назад к роликам", minimize: "Свернуть телефон", favorite: "Сохранить ролик",
    previous: "Предыдущий ролик", next: "Следующий ролик", phoneHome: "Домой", player: "Ролик TikTok"
  }
};

const byId = id => document.getElementById(id);
const postPath = /^https:\/\/www\.tiktok\.com\/(@[a-z0-9._]{1,30})\/(video\/|playlist\/([a-z0-9._%~-]{0,200})-)([0-9]{16,23})$/i;
const maxEntries = 50;
let locale = "en";
let library = {recent: [], saved: []};
let tab = "feed";
let current = null;
let queue = [];
let continuous = false;
let frame;
let timeout;
let state = -1;
let position = 0;
let duration = 0;
let visible = true;
let wheel = 0;
let wheelClock = 0;
let lastWheelChange = 0;
let pointer = null;
let saveQueue = Promise.resolve();
const t = key => allText[locale][key];

function request(value) {
  return new Promise((resolve, reject) => {
    window.inlayQuery({
      request: value,
      onSuccess(raw) {
        try {
          const result = JSON.parse(raw);
          if (!result.ok) throw new Error("TikTok request failed");
          resolve(result);
        } catch (error) {
          reject(error);
        }
      },
      onFailure: reject
    });
  });
}

function updateLibrary() {
  const snapshot = JSON.stringify(library);
  saveQueue = saveQueue.then(() => request("save " + snapshot)).catch(console.error);
}

function cleanEntry(entry) {
  if (!entry || typeof entry.url !== "string") return null;
  const match = postPath.exec(entry.url);
  if (!match || match[4] !== entry.id) return null;
  const playlist = match[2].startsWith("playlist/");
  let playlistTitle = "";
  if (playlist) {
    try { playlistTitle = decodeURIComponent(match[3]).replaceAll("-", " "); } catch {}
  }
  return {id: entry.id, url: entry.url, author: match[1], playlist,
    title: typeof entry.title === "string" && entry.title ? entry.title.slice(0, 200) : playlistTitle,
    name: typeof entry.name === "string" ? entry.name.slice(0, 200) : ""};
}

function isSaved(clip) {
  return library.saved.some(entry => entry.id === clip.id);
}

function combinedLibrary() {
  const clips = new Map(library.saved.map(clip => [clip.id, clip]));
  for (const clip of library.recent) if (!clips.has(clip.id)) clips.set(clip.id, clip);
  return [...clips.values()];
}

function libraryEntries() {
  return tab === "feed" ? combinedLibrary().filter(clip => clip.playlist) : library[tab];
}

function renderLibrary() {
  for (const name of ["feed", "recent", "saved"]) byId(name).setAttribute("aria-pressed", String(tab === name));
  const clips = libraryEntries();
  const canPlayFeed = tab === "feed" && combinedLibrary().some(clip => !clip.playlist);
  byId("discover").hidden = tab !== "feed";
  byId("play-feed").hidden = !canPlayFeed;
  byId("empty").hidden = clips.length > 0 || canPlayFeed;
  byId("empty-title").textContent = t(tab === "feed" ? "noFeed" : tab === "saved" ? "noSaved" : "noRecent");
  byId("empty-body").textContent = t(tab === "feed" ? "feedHint" : tab === "saved" ? "savedHint" : "recentHint");
  byId("entries").replaceChildren(...clips.map(clip => {
    const button = document.createElement("button");
    button.type = "button";
    button.className = "entry";
    const badge = document.createElement("span");
    badge.className = "badge";
    badge.textContent = clip.playlist ? "≡" : "▶";
    badge.setAttribute("aria-hidden", "true");
    const copy = document.createElement("span");
    copy.className = "clip-copy";
    const title = document.createElement("strong");
    title.textContent = clip.title || clip.author;
    const author = document.createElement("small");
    author.textContent = clip.name || clip.author;
    author.hidden = author.textContent === title.textContent;
    copy.append(title, author);
    button.append(badge, copy);
    button.onclick = () => {
      continuous = false;
      queue = clip.playlist ? [clip] : clips.filter(entry => !entry.playlist);
      openClip(clip);
    };
    return button;
  }));
}

function updateClipBar() {
  if (!current) return;
  const saved = isSaved(current);
  const favorite = byId("favorite");
  favorite.textContent = saved ? "♥" : "♡";
  favorite.setAttribute("aria-pressed", String(saved));
  byId("clip-title").textContent = current.title || current.author;
  const author = byId("clip-author");
  author.textContent = current.name || current.author;
  author.hidden = author.textContent === byId("clip-title").textContent;
  const index = queue.findIndex(clip => clip.id === current.id);
  byId("clip-steps").hidden = queue.length < 2;
  byId("previous").disabled = index <= 0;
  byId("next").disabled = index + 1 >= queue.length;
}

function setNotice(label) {
  byId("player-notice").hidden = !label;
  byId("player-status").textContent = label ? t(label) : "";
  byId("retry").hidden = byId("open-web").hidden = !label || label === "loading";
  const phase = byId("player").dataset.state;
  byId("gestures").hidden = !!label || queue.length < 2 || phase === "loaded";
}

function send(type) {
  frame?.contentWindow?.postMessage({type, "x-tiktok-player": true}, origin);
}

function closePlayer() {
  clearTimeout(timeout);
  send("pause");
  frame?.remove();
  frame = null;
  state = -1;
  position = duration = 0;
  wheel = 0;
  pointer = null;
}

function openClip(clip, autoplay = false) {
  closePlayer();
  current = clip;
  document.body.classList.add("watching");
  byId("library").hidden = true;
  byId("watch").hidden = byId("back").hidden = byId("favorite").hidden = byId("now-playing").hidden = false;
  byId("player").dataset.state = "loading";
  delete byId("player").dataset.error;
  byId("player").dataset.position = "0";
  updateClipBar();
  setNotice("loading");
  const player = document.createElement("iframe");
  frame = player;
  player.title = t("player");
  player.referrerPolicy = "strict-origin";
  player.allow = "autoplay";
  player.addEventListener("load", () => {
    if (frame !== player || byId("player").dataset.state !== "loading") return;
    // TikTok can display its cookie choice before it sends its player-ready message.
    clearTimeout(timeout);
    byId("player").dataset.state = "loaded";
    setNotice("");
  });
  const address = clip.playlist ? "/player/v1?listType=playlist&list=" + clip.id : "/player/v1/" + clip.id + "?";
  const loop = !clip.playlist && (!continuous || queue.length === 1);
  player.src = origin + address + (clip.playlist ? "&" : "") + "autoplay=" + Number(autoplay)
    + "&loop=" + Number(loop) + "&rel=0&description=0&music_info=0&fullscreen_button=0";
  byId("player").replaceChildren(player);
  timeout = setTimeout(() => playerError("failed"), 13000);
  if (!clip.playlist && !clip.title) {
    request("metadata-tiktok " + clip.url).then(result => {
      const match = entry => entry.id === clip.id;
      const entries = [clip, ...queue.filter(match), ...library.recent.filter(match), ...library.saved.filter(match)];
      for (const entry of entries) {
        entry.title = result.title || "";
        entry.name = result.name || "";
      }
      if (current?.id === clip.id) updateClipBar();
      if (library.saved.some(match) || library.recent.some(match)) {
        updateLibrary();
        if (!current) renderLibrary();
      }
    }).catch(() => {});
  }
}

function playerError(label, code) {
  clearTimeout(timeout);
  byId("player").dataset.state = "error";
  byId("player").dataset.error = code || "";
  setNotice(label);
}

function remember(clip) {
  if (library.recent[0]?.id === clip.id) return;
  library.recent = [clip, ...library.recent.filter(item => item.id !== clip.id)].slice(0, maxEntries);
  updateLibrary();
}

window.addEventListener("message", event => {
  const data = event.data;
  if (!current || event.origin !== origin || event.source !== frame?.contentWindow || data?.["x-tiktok-player"] !== true) return;
  switch (data.type) {
    case "onPlayerReady":
      clearTimeout(timeout);
      byId("player").dataset.state = "ready";
      setNotice("");
      break;
    case "onStateChange":
      const wasPlaying = state === 1;
      state = data.value;
      if (state === 1) {
        clearTimeout(timeout);
        byId("player").dataset.state = "playing";
        setNotice("");
        if (!visible || document.hidden) send("pause");
        else remember(current);
      } else if (state === 2) {
        byId("player").dataset.state = "paused";
        if (wasPlaying && duration > 0 && duration - position < 0.25) advanceFeed();
      } else if (state === 0) {
        byId("player").dataset.state = "ended";
        advanceFeed();
      }
      break;
    case "onCurrentTime": {
      const time = data.value?.currentTime;
      if (!Number.isFinite(time)) break;
      position = time;
      duration = Number(data.value?.duration) || 0;
      byId("player").dataset.position = String(position);
      if (state === 1 && duration > 0 && duration - position < 0.08) advanceFeed();
      break;
    }
    case "onPlayerError": {
      const code = Number(data.value?.errorCode ?? data.value);
      if (code === 3002) break;
      playerError(code === 1001 ? "unavailable" : "failed", code);
      break;
    }
  }
});

function showLibrary() {
  closePlayer();
  current = null;
  document.body.classList.remove("watching");
  byId("library").hidden = false;
  byId("watch").hidden = byId("back").hidden = byId("favorite").hidden =
    byId("now-playing").hidden = byId("clip-steps").hidden = true;
  renderLibrary();
}

function step(direction) {
  const index = queue.findIndex(clip => clip.id === current?.id);
  if (index >= 0 && queue[index + direction]) openClip(queue[index + direction], true);
}

function advanceFeed() {
  if (continuous && visible && !document.hidden) step(1);
}

const form = byId("open-clip");
const field = byId("clip-link");
const submit = form.querySelector("button");
const looksLikeLink = value => /^[a-z][a-z0-9+.-]*:\/\/|^(?:[a-z]+\.)*tiktok\.com\//i.test(value);
form.addEventListener("submit", async event => {
  event.preventDefault();
  const input = field.value.trim();
  if (submit.disabled || !input) return;
  const link = looksLikeLink(input);
  const status = byId("link-status");
  submit.disabled = true;
  status.hidden = true;
  try {
    if (!link) {
      await request("tiktok-search " + input);
      return;
    }
    const url = input.includes("://") ? input : "https://" + input;
    let clip = cleanEntry(await request("resolve-tiktok " + url));
    if (!clip) throw new Error("Invalid clip");
    clip = [...library.recent, ...library.saved].find(entry => entry.id === clip.id) || clip;
    continuous = false;
    const source = tab === "feed" ? combinedLibrary() : library[tab];
    queue = clip.playlist ? [clip] : [clip, ...source.filter(entry => !entry.playlist && entry.id !== clip.id)];
    field.value = "";
    openClip(clip);
  } catch {
    status.textContent = t(link ? "invalid" : "searchError");
    status.hidden = false;
  } finally {
    submit.disabled = false;
  }
});
field.oninput = () => {
  byId("link-status").hidden = true;
  submit.textContent = t(looksLikeLink(field.value.trim()) ? "open" : "search");
};

for (const name of ["feed", "recent", "saved"]) byId(name).onclick = () => {
  tab = name;
  renderLibrary();
};
byId("discover").onclick = () => { void request("tiktok-discover").catch(console.error); };
byId("play-feed").onclick = () => {
  queue = combinedLibrary().filter(clip => !clip.playlist);
  if (!queue.length) return;
  continuous = true;
  openClip(queue[0], true);
};
byId("back").onclick = showLibrary;
byId("minimize").onclick = () => { void request("minimize").catch(console.error); };
byId("phone-home").onclick = () => { void request("home").catch(console.error); };
byId("retry").onclick = () => { if (current) openClip(current); };
byId("open-web").onclick = () => { if (current) void request("open-tiktok " + current.url).catch(console.error); };
byId("favorite").onclick = () => {
  if (!current) return;
  library.saved = isSaved(current) ? library.saved.filter(clip => clip.id !== current.id)
    : [current, ...library.saved].slice(0, maxEntries);
  updateClipBar();
  updateLibrary();
};
byId("previous").onclick = () => step(-1);
byId("next").onclick = () => step(1);

// The native phone forwards wheel steps even when a cross-origin player owns focus.
window.addEventListener("phone-wheel", event => {
  const delta = -Number(event.detail) * 36;
  if (!current || queue.length < 2 || !delta) return;
  const now = performance.now();
  if (now - lastWheelChange < 330) return;
  if (now - wheelClock > 160 || Math.sign(wheel) !== Math.sign(delta)) wheel = 0;
  wheelClock = now;
  wheel += delta;
  if (Math.abs(wheel) >= 30) {
    lastWheelChange = now;
    step(Math.sign(wheel));
    wheel = 0;
  }
});
const gestures = byId("gestures");
gestures.addEventListener("pointerdown", event => {
  if (event.button !== 0) return;
  pointer = {id: event.pointerId, x: event.clientX, y: event.clientY};
  gestures.setPointerCapture(event.pointerId);
});
gestures.addEventListener("pointerup", event => {
  if (event.pointerId !== pointer?.id) return;
  const dy = pointer.y - event.clientY;
  const dx = pointer.x - event.clientX;
  pointer = null;
  if (Math.abs(dy) >= 42 && Math.abs(dy) > Math.abs(dx)) step(Math.sign(dy));
  else if (Math.hypot(dx, dy) < 8) send(state === 1 ? "pause" : "play");
});
gestures.addEventListener("pointercancel", () => { pointer = null; });
document.addEventListener("keydown", event => {
  if (!current || event.altKey || event.ctrlKey || event.metaKey) return;
  if (event.key === "ArrowUp" || event.key === "ArrowDown") {
    event.preventDefault();
    step(event.key === "ArrowDown" ? 1 : -1);
  }
});
document.addEventListener("visibilitychange", () => { if (document.hidden) send("pause"); });
window.addEventListener("phone-visibility", event => {
  visible = Boolean(event.detail);
  if (!visible) send("pause");
});
window.addEventListener("phone-held-display", event => document.documentElement.classList.toggle("held", Boolean(event.detail)));
window.addEventListener("phone-focus-search", () => {
  if (current) showLibrary();
  field.focus();
});
window.addEventListener("phone-paste", event => {
  if (document.activeElement !== field) return;
  const length = field.maxLength - field.value.length + field.selectionEnd - field.selectionStart;
  field.setRangeText(String(event.detail).replace(/[\r\n]/g, " ").slice(0, length), field.selectionStart, field.selectionEnd, "end");
  field.oninput();
});

request("setup").then(({settings, library: stored}) => {
  locale = settings?.language?.startsWith("ru") ? "ru" : "en";
  for (const name of ["base", "panel", "raised", "ink", "muted", "focus"]) {
    if (/^#[0-9a-f]{6}$/i.test(settings?.[name])) document.documentElement.style.setProperty("--" + name, settings[name]);
  }
  for (const name of ["recent", "saved"]) {
    const entries = stored?.[name];
    if (Array.isArray(entries)) library[name] = entries.slice(0, maxEntries).map(cleanEntry).filter(Boolean);
  }
}).catch(console.error).finally(() => {
  document.documentElement.lang = locale;
  field.placeholder = t("hint");
  document.querySelectorAll("[data-label]").forEach(node => { node.textContent = t(node.dataset.label); });
  for (const [id, label] of Object.entries({back: "back", minimize: "minimize", favorite: "favorite",
    previous: "previous", next: "next", "phone-home": "phoneHome"})) {
    byId(id).setAttribute("aria-label", t(label));
  }
  renderLibrary();
});
