const DEFAULT_DATABASE_ID = "ai-studio-android-rainyfoc-84b59ee1-4936-40d1-9aa9-9a9add711048";
const ADMIN_EMAIL = "chamiduharshana613@gmail.com";
const CREATOR_WHATSAPP = "94741773522";
const STORAGE_CONFIG_KEY = "xchami_firebase_config_v1";
const STORAGE_DB_ID_KEY = "xchami_firebase_db_id_v1";
const STORAGE_LOCAL_APPS_KEY = "xchami_local_apps_v1";

const DEFAULT_APPS = [
  {
    appId: "rainyfocus-v2",
    appName: "RainyFocus v2",
    tagline: "Calm Japanese Sakura, Twilight Sunset & Frosted Glass Study Sanctuary for Students.",
    studioName: "xCHAMi STUDIO",
    platform: "Android",
    versionName: "2.4.0",
    versionCode: 20400,
    downloadUrl: "https://github.com/xchami-studio/rainyfocus/releases",
    changelog: "Horizon Sun/Moon Pomodoro Dial • 10+ Multi-Theme Atmosphere Mixer • Procedural Offline Soundscape Engine • 3D Spaced-Repetition Flashcards • Multilingual Gemini AI Tutor (Sinhala / English / Singlish) • Live 6-Code Collaborative Study Rooms.",
    forceUpdate: false,
    maintenanceMode: false,
    maintenanceMessage: "",
    announcementActive: true,
    announcementText: "RainyFocus v2.4.0 Sakura Sunset Edition is live — synced with xCHAMi STUDIO Firebase Cloud.",
    activeThemePreset: "SAKURA_SUNSET",
    featureFlags: {
      horizonDial: true,
      atmosphereMixer: true,
      soundscapeEngine: true,
      flashcardSrs: true,
      aiStudyTutor: true,
      studyRooms: true
    },
    remoteConfig: {
      minSupportedVersionCode: 20000,
      defaultFocusMinutes: 25,
      defaultBreakMinutes: 5,
      syncIntervalSec: 30
    },
    updatedBy: ADMIN_EMAIL,
    updatedAtMs: Date.now()
  },
  {
    appId: "xchami-pastpapers-hub",
    appName: "xCHAMi PastPapers Hub",
    tagline: "Organized A/L Combined Maths, Physics & ICT paper vault & quick revision companion.",
    studioName: "xCHAMi STUDIO",
    platform: "Android",
    versionName: "1.2.0",
    versionCode: 10200,
    downloadUrl: "https://github.com/xchami-studio",
    changelog: "Streamlined PDF past-paper viewer, formula quick-cards, and RainyFocus timer handoff.",
    forceUpdate: false,
    maintenanceMode: false,
    maintenanceMessage: "",
    announcementActive: false,
    announcementText: "",
    activeThemePreset: "RIVER_TWILIGHT",
    featureFlags: {
      offlineCache: true,
      markingSchemes: true,
      formulaCards: true
    },
    remoteConfig: {
      streamFocus: "A/L Science Stream",
      maxOfflineMb: 512
    },
    updatedBy: ADMIN_EMAIL,
    updatedAtMs: Date.now()
  }
];

const state = {
  apps: loadLocalAppsFallback(),
  selectedEditorAppId: "rainyfocus-v2",
  firebaseConnected: false,
  firebaseSdk: null,
  firebaseApp: null,
  auth: null,
  db: null,
  unsubscribeApps: null,
  currentUser: null,
  selectedTier: "Sakura Matcha Boost (LKR 500 / $2)",
  dialRunning: true,
  dialMoon: false,
  dialTotalSec: 25 * 60,
  dialRemainingSec: 25 * 60
};

// =========================================
// Safe Utilities (Strict URL & DOM Hygiene)
// =========================================
function sanitizeHttpUrl(raw) {
  if (typeof raw !== "string") return null;
  const trimmed = raw.trim();
  if (!trimmed) return null;
  try {
    const parsed = new URL(trimmed);
    if (parsed.protocol === "https:" || parsed.protocol === "http:") {
      return parsed.href;
    }
    return null;
  } catch {
    return null;
  }
}

function isValidAppId(id) {
  return typeof id === "string" && /^[a-zA-Z0-9_-]{2,80}$/.test(id);
}

function formatTimestamp(msOrObj) {
  let ms = Date.now();
  if (typeof msOrObj === "number" && Number.isFinite(msOrObj)) {
    ms = msOrObj;
  } else if (msOrObj && typeof msOrObj.toMillis === "function") {
    ms = msOrObj.toMillis();
  }
  try {
    return new Intl.DateTimeFormat(undefined, {
      month: "short",
      day: "numeric",
      hour: "2-digit",
      minute: "2-digit"
    }).format(new Date(ms));
  } catch {
    return "Just now";
  }
}

function showToast(message, isError = false) {
  const container = document.getElementById("toast-container");
  if (!container) return;
  const toast = document.createElement("div");
  toast.className = isError ? "toast is-error" : "toast";
  toast.textContent = message;
  container.appendChild(toast);
  window.setTimeout(() => {
    toast.remove();
  }, 4200);
}

function loadLocalAppsFallback() {
  try {
    const raw = localStorage.getItem(STORAGE_LOCAL_APPS_KEY);
    if (raw) {
      const parsed = JSON.parse(raw);
      if (Array.isArray(parsed) && parsed.length > 0) {
        return parsed;
      }
    }
  } catch {
    // Ignore storage parse error
  }
  return DEFAULT_APPS.map((item) => ({ ...item }));
}

function saveLocalAppsFallback(apps) {
  try {
    localStorage.setItem(STORAGE_LOCAL_APPS_KEY, JSON.stringify(apps));
  } catch {
    // Ignore storage quota error
  }
}

function normalizeAppRecord(raw, docId) {
  const appId = isValidAppId(raw?.appId) ? raw.appId : docId;
  return {
    appId,
    appName: typeof raw?.appName === "string" && raw.appName.trim() ? raw.appName.trim() : appId,
    tagline: typeof raw?.tagline === "string" ? raw.tagline : "",
    studioName: typeof raw?.studioName === "string" && raw.studioName.trim() ? raw.studioName.trim() : "xCHAMi STUDIO",
    platform: typeof raw?.platform === "string" && raw.platform.trim() ? raw.platform.trim() : "Android",
    versionName: typeof raw?.versionName === "string" && raw.versionName.trim() ? raw.versionName.trim() : "1.0.0",
    versionCode: Number.isInteger(raw?.versionCode) && raw.versionCode >= 1 ? raw.versionCode : 10000,
    downloadUrl: sanitizeHttpUrl(raw?.downloadUrl) || "",
    changelog: typeof raw?.changelog === "string" ? raw.changelog : "",
    forceUpdate: Boolean(raw?.forceUpdate),
    maintenanceMode: Boolean(raw?.maintenanceMode),
    maintenanceMessage: typeof raw?.maintenanceMessage === "string" ? raw.maintenanceMessage : "",
    announcementActive: Boolean(raw?.announcementActive),
    announcementText: typeof raw?.announcementText === "string" ? raw.announcementText : "",
    activeThemePreset: typeof raw?.activeThemePreset === "string" && raw.activeThemePreset.trim() ? raw.activeThemePreset.trim() : "SAKURA_SUNSET",
    featureFlags: raw?.featureFlags && typeof raw.featureFlags === "object" && !Array.isArray(raw.featureFlags) ? raw.featureFlags : {},
    remoteConfig: raw?.remoteConfig && typeof raw.remoteConfig === "object" && !Array.isArray(raw.remoteConfig) ? raw.remoteConfig : {},
    updatedBy: typeof raw?.updatedBy === "string" ? raw.updatedBy : ADMIN_EMAIL,
    updatedAtMs: raw?.updatedAt && typeof raw.updatedAt.toMillis === "function"
      ? raw.updatedAt.toMillis()
      : (typeof raw?.updatedAtMs === "number" ? raw.updatedAtMs : Date.now())
  };
}

// =========================================
// Preloader Lifecycle
// =========================================
function initPreloader() {
  const preloader = document.getElementById("preloader");
  const bar = document.getElementById("preloader-bar");
  const percentEl = document.getElementById("preloader-percent");
  const statusEl = document.getElementById("preloader-status");
  const skipBtn = document.getElementById("preloader-skip");

  if (!preloader) return { finish: () => {} };

  let progress = 0;
  let dismissed = false;

  const stages = [
    [25, "Awakening sakura horizon..."],
    [55, "Syncing twilight river reflections..."],
    [82, "Connecting xCHAMi STUDIO registry..."],
    [100, "Ready for deep focus"]
  ];

  const timer = window.setInterval(() => {
    if (dismissed) return;
    progress = Math.min(progress + 6, 94);
    if (bar) bar.style.width = `${progress}%`;
    if (percentEl) percentEl.textContent = `${progress}%`;
    const activeStage = stages.find(([threshold]) => progress <= threshold) || stages[stages.length - 1];
    if (statusEl) statusEl.textContent = activeStage[1];
  }, 55);

  const finish = () => {
    if (dismissed) return;
    dismissed = true;
    window.clearInterval(timer);
    if (bar) bar.style.width = "100%";
    if (percentEl) percentEl.textContent = "100%";
    if (statusEl) statusEl.textContent = "Ready for deep focus";
    window.setTimeout(() => {
      preloader.classList.add("is-hidden");
    }, 220);
  };

  if (skipBtn) {
    skipBtn.addEventListener("click", finish);
  }

  // Absolute fallback timeout so preloader never hangs
  window.setTimeout(finish, 1750);

  return { finish };
}

// =========================================
// Atmospheric Canvas: Falling Sakura & River
// =========================================
function initAtmosphereCanvases() {
  const prefersReduced = window.matchMedia && window.matchMedia("(prefers-reduced-motion: reduce)").matches;
  const sakuraCanvas = document.getElementById("sakura-canvas");
  const riverCanvas = document.getElementById("river-canvas");

  if (!sakuraCanvas || !riverCanvas) return;

  const sCtx = sakuraCanvas.getContext("2d");
  const rCtx = riverCanvas.getContext("2d");
  if (!sCtx || !rCtx) return;

  let width = window.innerWidth;
  let height = window.innerHeight;
  let riverHeight = riverCanvas.parentElement ? riverCanvas.parentElement.clientHeight : 220;

  function resize() {
    width = window.innerWidth;
    height = window.innerHeight;
    riverHeight = riverCanvas.parentElement ? riverCanvas.parentElement.clientHeight : 220;

    const dpr = Math.min(window.devicePixelRatio || 1, 2);
    sakuraCanvas.width = Math.floor(width * dpr);
    sakuraCanvas.height = Math.floor(height * dpr);
    sCtx.setTransform(dpr, 0, 0, dpr, 0, 0);

    riverCanvas.width = Math.floor(width * dpr);
    riverCanvas.height = Math.floor(riverHeight * dpr);
    rCtx.setTransform(dpr, 0, 0, dpr, 0, 0);
  }

  resize();
  window.addEventListener("resize", resize);

  const petalCount = prefersReduced ? 12 : Math.min(38, Math.max(18, Math.floor(width / 36)));
  const petals = Array.from({ length: petalCount }, () => ({
    x: Math.random() * width,
    y: Math.random() * height,
    size: 5 + Math.random() * 7,
    speedY: 0.45 + Math.random() * 0.85,
    speedX: -0.35 + Math.random() * 0.85,
    angle: Math.random() * Math.PI * 2,
    spin: (Math.random() - 0.5) * 0.025,
    swayOffset: Math.random() * Math.PI * 2,
    alpha: 0.38 + Math.random() * 0.48,
    tint: Math.random() > 0.35 ? "#ff85b3" : "#ffc6de"
  }));

  let t = 0;

  function drawFrame() {
    t += 0.015;

    // 1. Falling Sakura Petals
    sCtx.clearRect(0, 0, width, height);
    for (const p of petals) {
      if (!prefersReduced) {
        p.y += p.speedY;
        p.x += p.speedX + Math.sin(t + p.swayOffset) * 0.45;
        p.angle += p.spin;
        if (p.y > height + 20) {
          p.y = -20;
          p.x = Math.random() * width;
        }
        if (p.x > width + 20) p.x = -20;
        if (p.x < -20) p.x = width + 20;
      }

      sCtx.save();
      sCtx.translate(p.x, p.y);
      sCtx.rotate(p.angle);
      sCtx.globalAlpha = p.alpha;
      sCtx.fillStyle = p.tint;
      sCtx.beginPath();
      sCtx.moveTo(0, -p.size * 0.6);
      sCtx.bezierCurveTo(p.size * 0.85, -p.size * 0.4, p.size * 0.85, p.size * 0.6, 0, p.size);
      sCtx.bezierCurveTo(-p.size * 0.85, p.size * 0.6, -p.size * 0.85, -p.size * 0.4, 0, -p.size * 0.6);
      sCtx.fill();
      sCtx.restore();
    }

    // 2. Flowing Twilight River Shimmer
    rCtx.clearRect(0, 0, width, riverHeight);
    const waveBands = 6;
    for (let i = 0; i < waveBands; i++) {
      const yBase = riverHeight * (0.28 + i * 0.12);
      const amp = 3 + i * 1.4;
      const freq = 0.008 - i * 0.0007;
      const phase = t * (0.9 + i * 0.22);

      rCtx.beginPath();
      rCtx.moveTo(0, yBase);
      for (let x = 0; x <= width; x += 24) {
        const y = yBase + Math.sin(x * freq + phase) * amp + Math.cos(x * freq * 0.5 - phase * 0.7) * (amp * 0.4);
        rCtx.lineTo(x, y);
      }
      rCtx.strokeStyle = i % 2 === 0
        ? `rgba(0, 247, 255, ${0.14 - i * 0.015})`
        : `rgba(255, 133, 179, ${0.15 - i * 0.016})`;
      rCtx.lineWidth = 1.4;
      rCtx.stroke();
    }

    // Sunset river reflection glints near right horizon
    const sunX = width * 0.82;
    for (let j = 0; j < 7; j++) {
      const gy = riverHeight * (0.28 + j * 0.1);
      const gw = Math.max(24, 92 - j * 8 + Math.sin(t * 2 + j) * 14);
      const gx = sunX - gw / 2 + Math.sin(t * 1.4 + j * 1.3) * 10;
      const grad = rCtx.createLinearGradient(gx, gy, gx + gw, gy);
      grad.addColorStop(0, "rgba(255, 158, 100, 0)");
      grad.addColorStop(0.5, "rgba(255, 196, 130, 0.34)");
      grad.addColorStop(1, "rgba(255, 77, 157, 0)");
      rCtx.fillStyle = grad;
      rCtx.fillRect(gx, gy, gw, 2.5);
    }

    if (!prefersReduced) {
      window.requestAnimationFrame(drawFrame);
    }
  }

  drawFrame();
}

// =========================================
// Interactive Hero Dial Preview
// =========================================
function initHeroDialPreview() {
  const stage = document.getElementById("preview-dial-stage");
  const circle = document.getElementById("dial-progress-circle");
  const orb = document.getElementById("dial-celestial-orb");
  const timerText = document.getElementById("preview-timer-text");
  const phaseLabel = document.getElementById("preview-phase-label");
  const celestialBtn = document.getElementById("preview-celestial-toggle");
  const celestialLabel = document.getElementById("preview-celestial-label");
  const toggleBtn = document.getElementById("preview-timer-toggle");
  const resetBtn = document.getElementById("preview-timer-reset");
  const previewCard = document.querySelector(".hero-preview");
  const themeChips = document.querySelectorAll("[data-preview-theme]");

  const circumference = 2 * Math.PI * 96;

  function renderDial() {
    const mins = Math.floor(state.dialRemainingSec / 60);
    const secs = state.dialRemainingSec % 60;
    if (timerText) {
      timerText.textContent = `${String(mins).padStart(2, "0")}:${String(secs).padStart(2, "0")}`;
    }

    const progress = 1 - state.dialRemainingSec / state.dialTotalSec;
    if (circle) {
      circle.style.strokeDasharray = String(circumference);
      circle.style.strokeDashoffset = String(circumference * (1 - progress));
    }

    // Descend sun/moon smoothly toward the horizon (26% -> 62%)
    if (orb) {
      const topPct = 26 + progress * 36;
      orb.style.top = `${topPct}%`;
    }

    if (stage) {
      stage.classList.toggle("is-moon", state.dialMoon);
      stage.classList.toggle("is-sun", !state.dialMoon);
    }
    if (celestialLabel) {
      celestialLabel.textContent = state.dialMoon ? "Moon Mode" : "Sun Mode";
    }
    if (celestialBtn) {
      celestialBtn.setAttribute("aria-pressed", String(state.dialMoon));
    }
    if (phaseLabel) {
      phaseLabel.textContent = state.dialMoon ? "Midnight Focus" : "Sunset Focus";
    }
    if (toggleBtn) {
      toggleBtn.textContent = state.dialRunning ? "Pause Demo" : "Resume Demo";
    }
  }

  window.setInterval(() => {
    if (!state.dialRunning) return;
    state.dialRemainingSec = state.dialRemainingSec > 1 ? state.dialRemainingSec - 1 : state.dialTotalSec;
    renderDial();
  }, 1000);

  if (celestialBtn) {
    celestialBtn.addEventListener("click", () => {
      state.dialMoon = !state.dialMoon;
      renderDial();
    });
  }

  if (toggleBtn) {
    toggleBtn.addEventListener("click", () => {
      state.dialRunning = !state.dialRunning;
      renderDial();
    });
  }

  if (resetBtn) {
    resetBtn.addEventListener("click", () => {
      state.dialRemainingSec = state.dialTotalSec;
      state.dialRunning = true;
      renderDial();
    });
  }

  themeChips.forEach((chip) => {
    chip.addEventListener("click", () => {
      themeChips.forEach((item) => item.classList.remove("is-active"));
      chip.classList.add("is-active");
      if (previewCard) {
        previewCard.setAttribute("data-theme", chip.getAttribute("data-preview-theme") || "sakura");
      }
    });
  });

  renderDial();
}

// =========================================
// Public UI Rendering (XSS-Safe DOM API)
// =========================================
function renderWebsiteFromRegistry() {
  const apps = state.apps.length > 0 ? state.apps : DEFAULT_APPS;
  const flagship = apps.find((a) => a.appId === "rainyfocus-v2") || apps[0];

  // Connection badge
  const connPill = document.getElementById("connection-pill");
  const connLabel = document.getElementById("connection-label");
  if (connPill && connLabel) {
    connPill.classList.toggle("status-live", state.firebaseConnected);
    connPill.classList.toggle("status-local", !state.firebaseConnected);
    connLabel.textContent = state.firebaseConnected ? "Live Firebase" : "Local Preview";
  }

  // Live announcement / maintenance banner
  const bannerWrap = document.getElementById("live-banner-wrap");
  const bannerEl = document.getElementById("live-banner");
  const bannerBadge = document.getElementById("live-banner-badge");
  const bannerText = document.getElementById("live-banner-text");

  if (bannerWrap && bannerEl && bannerBadge && bannerText) {
    if (flagship.maintenanceMode) {
      bannerWrap.classList.remove("hidden");
      bannerEl.classList.add("is-maintenance");
      bannerBadge.textContent = "MAINTENANCE";
      bannerText.textContent = flagship.maintenanceMessage || `${flagship.appName} is currently undergoing scheduled cloud maintenance.`;
    } else if (flagship.announcementActive && flagship.announcementText.trim()) {
      bannerWrap.classList.remove("hidden");
      bannerEl.classList.remove("is-maintenance");
      bannerBadge.textContent = flagship.forceUpdate ? "UPDATE REQUIRED" : "ANNOUNCEMENT";
      bannerText.textContent = flagship.announcementText;
    } else {
      bannerWrap.classList.add("hidden");
    }
  }

  // Hero showcase bindings
  const heroVersionPill = document.getElementById("hero-version-pill");
  const heroTagline = document.getElementById("hero-tagline");
  const heroAppName = document.getElementById("hero-app-name");
  const heroThemePreset = document.getElementById("hero-theme-preset");
  const heroReleaseStatus = document.getElementById("hero-release-status");
  const heroUpdatedAt = document.getElementById("hero-updated-at");
  const heroDownloadBtn = document.getElementById("hero-download-btn");
  const heroDownloadLabel = document.getElementById("hero-download-label");

  if (heroVersionPill) heroVersionPill.textContent = `v${flagship.versionName} • Build ${flagship.versionCode}`;
  if (heroTagline && flagship.tagline) heroTagline.textContent = flagship.tagline;
  if (heroAppName) heroAppName.textContent = flagship.appName;
  if (heroThemePreset) heroThemePreset.textContent = flagship.activeThemePreset;
  if (heroReleaseStatus) {
    heroReleaseStatus.textContent = flagship.maintenanceMode
      ? "Maintenance Mode"
      : (flagship.forceUpdate ? "Required Update" : "Live & Ready");
  }
  if (heroUpdatedAt) heroUpdatedAt.textContent = formatTimestamp(flagship.updatedAtMs);

  const safeHeroUrl = sanitizeHttpUrl(flagship.downloadUrl);
  if (heroDownloadBtn && heroDownloadLabel) {
    if (flagship.maintenanceMode || !safeHeroUrl) {
      heroDownloadBtn.setAttribute("href", "#apps");
      heroDownloadBtn.removeAttribute("target");
      heroDownloadBtn.classList.add("is-disabled");
      heroDownloadLabel.textContent = flagship.maintenanceMode ? "Paused for Maintenance" : "Release Link Pending";
    } else {
      heroDownloadBtn.setAttribute("href", safeHeroUrl);
      heroDownloadBtn.setAttribute("target", "_blank");
      heroDownloadBtn.classList.remove("is-disabled");
      heroDownloadLabel.textContent = `Download ${flagship.appName} v${flagship.versionName}`;
    }
  }

  // Multi-App Grid Rendering
  const appsGrid = document.getElementById("apps-grid");
  if (!appsGrid) return;
  appsGrid.replaceChildren();

  for (const app of apps) {
    const card = document.createElement("article");
    card.className = "glass-card app-registry-card";

    const top = document.createElement("div");
    top.className = "app-card-top";

    const titleWrap = document.createElement("div");
    const title = document.createElement("h3");
    title.className = "app-card-title";
    title.textContent = app.appName;
    const idLabel = document.createElement("span");
    idLabel.className = "app-card-id mono";
    idLabel.textContent = `apps/${app.appId}`;
    titleWrap.append(title, idLabel);

    const badges = document.createElement("div");
    badges.className = "app-badge-group";

    const statusBadge = document.createElement("span");
    statusBadge.className = app.maintenanceMode ? "badge-tag is-maint" : "badge-tag is-live";
    statusBadge.textContent = app.maintenanceMode ? "Maintenance" : "Live";
    badges.appendChild(statusBadge);

    if (app.forceUpdate) {
      const forceBadge = document.createElement("span");
      forceBadge.className = "badge-tag is-force";
      forceBadge.textContent = "Force Update";
      badges.appendChild(forceBadge);
    }

    top.append(titleWrap, badges);

    const tagline = document.createElement("p");
    tagline.className = "app-card-tagline";
    tagline.textContent = app.tagline || "Managed via xCHAMi STUDIO Firebase Central Control.";

    const metaRow = document.createElement("div");
    metaRow.className = "app-card-meta";

    const verChip = document.createElement("span");
    verChip.className = "badge-tag mono";
    verChip.textContent = `${app.platform} • v${app.versionName} (${app.versionCode})`;

    const themeChip = document.createElement("span");
    themeChip.className = "badge-tag mono";
    themeChip.textContent = `Theme: ${app.activeThemePreset}`;

    const updatedChip = document.createElement("span");
    updatedChip.className = "badge-tag";
    updatedChip.textContent = `Updated ${formatTimestamp(app.updatedAtMs)}`;

    metaRow.append(verChip, themeChip, updatedChip);

    const changelogBox = document.createElement("div");
    changelogBox.className = "app-changelog-box";
    changelogBox.textContent = app.maintenanceMode && app.maintenanceMessage
      ? `Maintenance Notice: ${app.maintenanceMessage}`
      : (app.changelog || "No changelog notes published yet.");

    const flagsWrap = document.createElement("div");
    flagsWrap.className = "app-flags-wrap";
    const flagEntries = Object.entries(app.featureFlags || {});
    if (flagEntries.length === 0) {
      const noFlag = document.createElement("span");
      noFlag.className = "flag-chip is-off mono";
      noFlag.textContent = "No feature flags";
      flagsWrap.appendChild(noFlag);
    } else {
      for (const [key, val] of flagEntries.slice(0, 8)) {
        const fChip = document.createElement("span");
        const enabled = Boolean(val);
        fChip.className = enabled ? "flag-chip mono" : "flag-chip is-off mono";
        fChip.textContent = `${key}: ${enabled ? "ON" : "OFF"}`;
        flagsWrap.appendChild(fChip);
      }
    }

    const actions = document.createElement("div");
    actions.className = "app-card-actions";

    const safeUrl = sanitizeHttpUrl(app.downloadUrl);
    if (safeUrl && !app.maintenanceMode) {
      const dlLink = document.createElement("a");
      dlLink.className = "btn-primary-neon";
      dlLink.href = safeUrl;
      dlLink.target = "_blank";
      dlLink.rel = "noopener noreferrer";
      dlLink.textContent = `Download v${app.versionName}`;
      actions.appendChild(dlLink);
    } else {
      const disabledBtn = document.createElement("span");
      disabledBtn.className = "btn-primary-neon is-disabled";
      disabledBtn.textContent = app.maintenanceMode ? "Paused (Maintenance)" : "No Direct URL";
      actions.appendChild(disabledBtn);
    }

    const inspectBtn = document.createElement("button");
    inspectBtn.type = "button";
    inspectBtn.className = "btn-glass-secondary";
    inspectBtn.textContent = "Inspect / Edit";
    inspectBtn.addEventListener("click", () => {
      state.selectedEditorAppId = app.appId;
      openAdminModal("editor");
    });
    actions.appendChild(inspectBtn);

    card.append(top, tagline, metaRow, changelogBox, flagsWrap, actions);
    appsGrid.appendChild(card);
  }

  populateAdminAppSelector();
}

// =========================================
// Creator Photo & Donate Interactions
// =========================================
function initCreatorAndDonate() {
  const photoImg = document.getElementById("page-photo-img");
  const photoFallback = document.getElementById("page-photo-fallback");
  if (photoImg && photoFallback) {
    photoImg.addEventListener("error", () => {
      photoImg.classList.add("hidden");
      photoFallback.classList.remove("hidden");
    });
  }

  const tierButtons = document.querySelectorAll(".donate-tier");
  const selectedLabel = document.getElementById("donate-selected-label");
  const waBtn = document.getElementById("donate-whatsapp-btn");
  const emailBtn = document.getElementById("donate-email-btn");

  function syncDonateLinks() {
    if (selectedLabel) selectedLabel.textContent = state.selectedTier;
    const msg = `Hi Chamidu! I would love to support xCHAMi STUDIO & RainyFocus with the ${state.selectedTier} tier. Could you share your preferred transfer details?`;
    if (waBtn) {
      waBtn.href = `https://wa.me/${CREATOR_WHATSAPP}?text=${encodeURIComponent(msg)}`;
    }
    if (emailBtn) {
      emailBtn.href = `mailto:${ADMIN_EMAIL}?subject=${encodeURIComponent("Supporting xCHAMi STUDIO — RainyFocus")}&body=${encodeURIComponent(msg)}`;
    }
  }

  tierButtons.forEach((btn) => {
    btn.addEventListener("click", () => {
      tierButtons.forEach((b) => b.classList.remove("is-selected"));
      btn.classList.add("is-selected");
      state.selectedTier = btn.getAttribute("data-tier") || state.selectedTier;
      syncDonateLinks();
    });
  });

  const copyWa = document.getElementById("copy-whatsapp-btn");
  const copyEmail = document.getElementById("copy-email-btn");

  if (copyWa) {
    copyWa.addEventListener("click", async () => {
      try {
        await navigator.clipboard.writeText("+94741773522");
        showToast("Copied WhatsApp number +94741773522");
      } catch {
        showToast("WhatsApp: +94741773522");
      }
    });
  }

  if (copyEmail) {
    copyEmail.addEventListener("click", async () => {
      try {
        await navigator.clipboard.writeText(ADMIN_EMAIL);
        showToast(`Copied ${ADMIN_EMAIL}`);
      } catch {
        showToast(`Email: ${ADMIN_EMAIL}`);
      }
    });
  }

  syncDonateLinks();
}

// =========================================
// Firebase Connection & Live Sync
// =========================================
async function resolveFirebaseInitConfig() {
  if (window.__RAINYFOCUS_FIREBASE_CONFIG__ && window.__RAINYFOCUS_FIREBASE_CONFIG__.apiKey) {
    return window.__RAINYFOCUS_FIREBASE_CONFIG__;
  }

  try {
    const saved = localStorage.getItem(STORAGE_CONFIG_KEY);
    if (saved) {
      const parsed = JSON.parse(saved);
      if (parsed && typeof parsed.apiKey === "string" && parsed.projectId) {
        return parsed;
      }
    }
  } catch {
    // Ignore local config parse failure
  }

  // Firebase Hosting auto-config endpoint (only returns 200 when deployed on Firebase Hosting)
  try {
    const res = await fetch("/__/firebase/init.json", { cache: "no-store" });
    if (res.ok) {
      const data = await res.json();
      if (data && data.apiKey && data.projectId) {
        return data;
      }
    }
  } catch {
    // Expected when running outside Firebase Hosting
  }

  return null;
}

async function initFirebaseConnection() {
  const config = await resolveFirebaseInitConfig();
  const dbIdInput = document.getElementById("fb-database-id");
  const savedDbId = localStorage.getItem(STORAGE_DB_ID_KEY) || DEFAULT_DATABASE_ID;
  if (dbIdInput) dbIdInput.value = savedDbId;

  if (!config) {
    state.firebaseConnected = false;
    renderWebsiteFromRegistry();
    return false;
  }

  try {
    const [appMod, authMod, fsMod] = await Promise.all([
      import("https://www.gstatic.com/firebasejs/11.6.0/firebase-app.js"),
      import("https://www.gstatic.com/firebasejs/11.6.0/firebase-auth.js"),
      import("https://www.gstatic.com/firebasejs/11.6.0/firebase-firestore.js")
    ]);

    state.firebaseSdk = { appMod, authMod, fsMod };

    if (state.unsubscribeApps) {
      state.unsubscribeApps();
      state.unsubscribeApps = null;
    }

    const existingApps = appMod.getApps();
    if (existingApps.length > 0) {
      await Promise.all(existingApps.map((a) => appMod.deleteApp(a)));
    }

    state.firebaseApp = appMod.initializeApp(config);
    state.auth = authMod.getAuth(state.firebaseApp);
    state.db = savedDbId && savedDbId !== "(default)"
      ? fsMod.getFirestore(state.firebaseApp, savedDbId)
      : fsMod.getFirestore(state.firebaseApp);

    authMod.onAuthStateChanged(state.auth, (user) => {
      state.currentUser = user;
      updateAuthUi();
    });

    const appsRef = fsMod.collection(state.db, "apps");
    state.unsubscribeApps = fsMod.onSnapshot(
      appsRef,
      (snapshot) => {
        state.firebaseConnected = true;
        if (!snapshot.empty) {
          const liveList = snapshot.docs.map((docSnap) => normalizeAppRecord(docSnap.data(), docSnap.id));
          liveList.sort((a, b) => (a.appId === "rainyfocus-v2" ? -1 : b.appId === "rainyfocus-v2" ? 1 : a.appName.localeCompare(b.appName)));
          state.apps = liveList;
          saveLocalAppsFallback(liveList);
        } else {
          // Database reachable, no apps seeded yet -> keep defaults ready for admin to publish
          state.apps = loadLocalAppsFallback();
        }
        renderWebsiteFromRegistry();
      },
      () => {
        state.firebaseConnected = false;
        renderWebsiteFromRegistry();
      }
    );

    return true;
  } catch {
    state.firebaseConnected = false;
    renderWebsiteFromRegistry();
    return false;
  }
}

// =========================================
// Admin Control Modal & Editor Logic
// =========================================
function isCurrentUserVerifiedAdmin() {
  return Boolean(
    state.currentUser &&
    state.currentUser.email === ADMIN_EMAIL &&
    state.currentUser.emailVerified
  );
}

function updateAuthUi() {
  const display = document.getElementById("auth-user-display");
  const hint = document.getElementById("auth-role-hint");
  const editorNotice = document.getElementById("editor-auth-notice");
  const loginBtn = document.getElementById("login-submit-btn");
  const logoutBtn = document.getElementById("logout-btn");

  if (!display || !hint || !editorNotice) return;

  if (!state.firebaseConnected) {
    display.textContent = "Firebase Web SDK not connected yet";
    hint.textContent = "Connect under Firebase Setup or deploy on Firebase Hosting to sign in.";
    editorNotice.classList.remove("is-ready");
    editorNotice.textContent = "Preview mode: edits save to this browser locally until Firebase is connected and signed in as admin.";
    if (logoutBtn) logoutBtn.classList.add("hidden");
    if (loginBtn) loginBtn.classList.remove("hidden");
    return;
  }

  if (state.currentUser) {
    const verified = isCurrentUserVerifiedAdmin();
    display.textContent = `${state.currentUser.email || state.currentUser.uid} (${state.currentUser.emailVerified ? "Verified" : "Unverified"})`;
    hint.textContent = verified
      ? "Verified studio admin active — ready to publish live updates."
      : "Signed in, but Firestore rules require verified chamiduharshana613@gmail.com (or an admins/{uid} document).";

    editorNotice.classList.toggle("is-ready", verified);
    editorNotice.textContent = verified
      ? `Signed in as ${state.currentUser.email}. Changes publish straight to Firestore.`
      : "Note: verify your email or add your UID under admins/{uid} in Firestore for write permission.";

    if (logoutBtn) logoutBtn.classList.remove("hidden");
    if (loginBtn) loginBtn.classList.add("hidden");
  } else {
    display.textContent = "Not signed in";
    hint.textContent = `Sign in with ${ADMIN_EMAIL} to push live changes.`;
    editorNotice.classList.remove("is-ready");
    editorNotice.textContent = `Sign in as ${ADMIN_EMAIL} in the Admin Sign-In tab to publish changes live to Firebase.`;
    if (logoutBtn) logoutBtn.classList.add("hidden");
    if (loginBtn) loginBtn.classList.remove("hidden");
  }
}

function populateAdminAppSelector() {
  const select = document.getElementById("admin-app-select");
  if (!select) return;

  const apps = state.apps.length > 0 ? state.apps : DEFAULT_APPS;
  if (!apps.some((a) => a.appId === state.selectedEditorAppId)) {
    state.selectedEditorAppId = apps[0].appId;
  }

  select.replaceChildren();
  for (const app of apps) {
    const opt = document.createElement("option");
    opt.value = app.appId;
    opt.textContent = `${app.appName} (${app.appId})`;
    select.appendChild(opt);
  }
  select.value = state.selectedEditorAppId;
  loadSelectedAppIntoEditorForm();
}

function loadSelectedAppIntoEditorForm() {
  const apps = state.apps.length > 0 ? state.apps : DEFAULT_APPS;
  const app = apps.find((a) => a.appId === state.selectedEditorAppId) || apps[0];
  if (!app) return;

  document.getElementById("ctrl-app-name").value = app.appName || "";
  document.getElementById("ctrl-platform").value = app.platform || "Android";
  document.getElementById("ctrl-version-name").value = app.versionName || "1.0.0";
  document.getElementById("ctrl-version-code").value = String(app.versionCode || 10000);
  document.getElementById("ctrl-tagline").value = app.tagline || "";
  document.getElementById("ctrl-download-url").value = app.downloadUrl || "";
  document.getElementById("ctrl-theme-preset").value = app.activeThemePreset || "SAKURA_SUNSET";
  document.getElementById("ctrl-force-update").checked = Boolean(app.forceUpdate);
  document.getElementById("ctrl-maintenance-mode").checked = Boolean(app.maintenanceMode);
  document.getElementById("ctrl-announcement-active").checked = Boolean(app.announcementActive);
  document.getElementById("ctrl-maintenance-msg").value = app.maintenanceMessage || "";
  document.getElementById("ctrl-announcement-text").value = app.announcementText || "";
  document.getElementById("ctrl-changelog").value = app.changelog || "";
  document.getElementById("ctrl-feature-flags").value = JSON.stringify(app.featureFlags || {}, null, 2);
  document.getElementById("ctrl-remote-config").value = JSON.stringify(app.remoteConfig || {}, null, 2);
}

function openAdminModal(initialTab = "editor") {
  const modal = document.getElementById("admin-modal");
  if (!modal) return;
  modal.classList.remove("hidden");
  switchAdminTab(initialTab);
  populateAdminAppSelector();
  updateAuthUi();
}

function closeAdminModal() {
  const modal = document.getElementById("admin-modal");
  if (modal) modal.classList.add("hidden");
}

function switchAdminTab(tabName) {
  const tabs = document.querySelectorAll(".modal-tab");
  const panels = {
    editor: document.getElementById("tab-editor"),
    auth: document.getElementById("tab-auth"),
    firebase: document.getElementById("tab-firebase")
  };

  tabs.forEach((t) => {
    const active = t.getAttribute("data-tab") === tabName;
    t.classList.toggle("is-active", active);
    t.setAttribute("aria-selected", String(active));
  });

  Object.entries(panels).forEach(([key, panel]) => {
    if (panel) panel.classList.toggle("hidden", key !== tabName);
  });
}

function initAdminModal() {
  const openBtn = document.getElementById("open-admin-btn");
  const footerBtn = document.getElementById("footer-admin-btn");
  const closeBtn = document.getElementById("close-admin-btn");
  const backdrop = document.getElementById("admin-modal-backdrop");
  const appSelect = document.getElementById("admin-app-select");
  const addAppBtn = document.getElementById("add-app-btn");
  const newAppInput = document.getElementById("new-app-id-input");
  const form = document.getElementById("app-control-form");
  const deleteBtn = document.getElementById("delete-app-btn");
  const loginForm = document.getElementById("admin-login-form");
  const logoutBtn = document.getElementById("logout-btn");
  const fbForm = document.getElementById("firebase-config-form");
  const fbResetBtn = document.getElementById("reset-fb-config-btn");

  if (openBtn) openBtn.addEventListener("click", () => openAdminModal("editor"));
  if (footerBtn) footerBtn.addEventListener("click", () => openAdminModal("editor"));
  if (closeBtn) closeBtn.addEventListener("click", closeAdminModal);
  if (backdrop) backdrop.addEventListener("click", closeAdminModal);

  document.addEventListener("keydown", (e) => {
    if (e.key === "Escape") closeAdminModal();
  });

  document.querySelectorAll(".modal-tab").forEach((tab) => {
    tab.addEventListener("click", () => {
      switchAdminTab(tab.getAttribute("data-tab") || "editor");
    });
  });

  if (appSelect) {
    appSelect.addEventListener("change", () => {
      state.selectedEditorAppId = appSelect.value;
      loadSelectedAppIntoEditorForm();
    });
  }

  if (addAppBtn && newAppInput) {
    addAppBtn.addEventListener("click", () => {
      const candidate = newAppInput.value.trim();
      if (!isValidAppId(candidate)) {
        showToast("Use 2-80 letters, numbers, hyphens, or underscores for App ID.", true);
        return;
      }
      if (state.apps.some((a) => a.appId === candidate)) {
        state.selectedEditorAppId = candidate;
        populateAdminAppSelector();
        showToast(`Switched to existing app ${candidate}`);
        return;
      }
      const created = normalizeAppRecord({
        appId: candidate,
        appName: candidate,
        tagline: "New xCHAMi STUDIO application",
        platform: "Android",
        versionName: "1.0.0",
        versionCode: 10000,
        downloadUrl: "",
        changelog: "Initial studio registration.",
        activeThemePreset: "SAKURA_SUNSET",
        featureFlags: { enabled: true },
        remoteConfig: {}
      }, candidate);
      state.apps.push(created);
      state.selectedEditorAppId = candidate;
      saveLocalAppsFallback(state.apps);
      newAppInput.value = "";
      renderWebsiteFromRegistry();
      showToast(`Drafted ${candidate}. Click Publish Live to sync to Firebase.`);
    });
  }

  if (form) {
    form.addEventListener("submit", async (e) => {
      e.preventDefault();
      const appId = state.selectedEditorAppId;
      if (!isValidAppId(appId)) {
        showToast("Invalid App ID selected.", true);
        return;
      }

      const rawUrl = document.getElementById("ctrl-download-url").value.trim();
      if (rawUrl && !sanitizeHttpUrl(rawUrl)) {
        showToast("Download URL must start with https:// or http://", true);
        return;
      }

      let featureFlags = {};
      let remoteConfig = {};
      try {
        featureFlags = JSON.parse(document.getElementById("ctrl-feature-flags").value || "{}");
        remoteConfig = JSON.parse(document.getElementById("ctrl-remote-config").value || "{}");
        if (typeof featureFlags !== "object" || Array.isArray(featureFlags) || typeof remoteConfig !== "object" || Array.isArray(remoteConfig)) {
          throw new Error("Must be JSON object");
        }
      } catch {
        showToast("Feature Flags and Remote Config must be valid JSON objects.", true);
        return;
      }

      const versionCode = Number.parseInt(document.getElementById("ctrl-version-code").value, 10);
      if (!Number.isInteger(versionCode) || versionCode < 1 || versionCode > 1000000) {
        showToast("Version code must be an integer between 1 and 1,000,000.", true);
        return;
      }

      const payload = {
        appId,
        appName: document.getElementById("ctrl-app-name").value.trim(),
        tagline: document.getElementById("ctrl-tagline").value.trim(),
        studioName: "xCHAMi STUDIO",
        platform: document.getElementById("ctrl-platform").value.trim() || "Android",
        versionName: document.getElementById("ctrl-version-name").value.trim(),
        versionCode,
        downloadUrl: rawUrl,
        changelog: document.getElementById("ctrl-changelog").value.trim(),
        forceUpdate: document.getElementById("ctrl-force-update").checked,
        maintenanceMode: document.getElementById("ctrl-maintenance-mode").checked,
        maintenanceMessage: document.getElementById("ctrl-maintenance-msg").value.trim(),
        announcementActive: document.getElementById("ctrl-announcement-active").checked,
        announcementText: document.getElementById("ctrl-announcement-text").value.trim(),
        activeThemePreset: document.getElementById("ctrl-theme-preset").value,
        featureFlags,
        remoteConfig,
        updatedBy: state.currentUser?.email || ADMIN_EMAIL
      };

      if (state.firebaseConnected && state.db && state.firebaseSdk) {
        if (!state.currentUser) {
          showToast("Please sign in under Admin Sign-In to publish to Firebase.", true);
          switchAdminTab("auth");
          return;
        }
        try {
          const { doc, setDoc, serverTimestamp } = state.firebaseSdk.fsMod;
          await setDoc(doc(state.db, "apps", appId), {
            ...payload,
            updatedAt: serverTimestamp()
          });
          showToast(`Published ${payload.appName} live to Firestore!`);
        } catch (err) {
          showToast(`Firestore publish failed: ${err?.message || "Permission denied"}`, true);
        }
      } else {
        const idx = state.apps.findIndex((a) => a.appId === appId);
        const localCopy = { ...payload, updatedAtMs: Date.now() };
        if (idx >= 0) {
          state.apps[idx] = localCopy;
        } else {
          state.apps.push(localCopy);
        }
        saveLocalAppsFallback(state.apps);
        renderWebsiteFromRegistry();
        showToast(`Saved ${payload.appName} locally. Connect Firebase to publish globally.`);
      }
    });
  }

  if (deleteBtn) {
    deleteBtn.addEventListener("click", async () => {
      const appId = state.selectedEditorAppId;
      if (appId === "rainyfocus-v2") {
        showToast("RainyFocus v2 is the primary launch app and cannot be deleted here.", true);
        return;
      }
      if (state.firebaseConnected && state.db && state.firebaseSdk && state.currentUser) {
        try {
          const { doc, deleteDoc } = state.firebaseSdk.fsMod;
          await deleteDoc(doc(state.db, "apps", appId));
          showToast(`Deleted apps/${appId} from Firestore.`);
        } catch (err) {
          showToast(`Delete failed: ${err?.message || "Permission denied"}`, true);
          return;
        }
      }
      state.apps = state.apps.filter((a) => a.appId !== appId);
      saveLocalAppsFallback(state.apps);
      state.selectedEditorAppId = state.apps[0]?.appId || "rainyfocus-v2";
      renderWebsiteFromRegistry();
    });
  }

  if (loginForm) {
    loginForm.addEventListener("submit", async (e) => {
      e.preventDefault();
      if (!state.firebaseConnected || !state.auth || !state.firebaseSdk) {
        showToast("Connect Firebase first under the Firebase Setup tab.", true);
        switchAdminTab("firebase");
        return;
      }
      const email = document.getElementById("login-email").value.trim();
      const password = document.getElementById("login-password").value;
      try {
        const { signInWithEmailAndPassword } = state.firebaseSdk.authMod;
        await signInWithEmailAndPassword(state.auth, email, password);
        document.getElementById("login-password").value = "";
        showToast(`Signed in as ${email}`);
        switchAdminTab("editor");
      } catch (err) {
        showToast(`Sign-in failed: ${err?.message || "Check credentials"}`, true);
      }
    });
  }

  if (logoutBtn) {
    logoutBtn.addEventListener("click", async () => {
      if (state.auth && state.firebaseSdk) {
        await state.firebaseSdk.authMod.signOut(state.auth);
        showToast("Signed out of studio control.");
      }
    });
  }

  if (fbForm) {
    const savedJson = localStorage.getItem(STORAGE_CONFIG_KEY);
    if (savedJson) {
      document.getElementById("fb-config-json").value = savedJson;
    }

    fbForm.addEventListener("submit", async (e) => {
      e.preventDefault();
      const dbId = document.getElementById("fb-database-id").value.trim() || DEFAULT_DATABASE_ID;
      const rawJson = document.getElementById("fb-config-json").value.trim();
      if (rawJson) {
        try {
          const parsed = JSON.parse(rawJson);
          if (!parsed.apiKey || !parsed.projectId) {
            throw new Error("Missing apiKey or projectId");
          }
          localStorage.setItem(STORAGE_CONFIG_KEY, JSON.stringify(parsed));
        } catch {
          showToast("Invalid Firebase Web SDK JSON config.", true);
          return;
        }
      }
      localStorage.setItem(STORAGE_DB_ID_KEY, dbId);
      const ok = await initFirebaseConnection();
      showToast(ok ? "Connected to Firebase live backend!" : "Saved settings (Hosting auto-init unavailable offline).", !ok);
    });
  }

  if (fbResetBtn) {
    fbResetBtn.addEventListener("click", async () => {
      localStorage.removeItem(STORAGE_CONFIG_KEY);
      localStorage.setItem(STORAGE_DB_ID_KEY, DEFAULT_DATABASE_ID);
      document.getElementById("fb-config-json").value = "";
      document.getElementById("fb-database-id").value = DEFAULT_DATABASE_ID;
      await initFirebaseConnection();
      showToast("Cleared local Firebase override.");
    });
  }
}

// =========================================
// Boot Application
// =========================================
async function bootstrap() {
  const preloader = initPreloader();
  initAtmosphereCanvases();
  initHeroDialPreview();
  initCreatorAndDonate();
  initAdminModal();
  renderWebsiteFromRegistry();

  const refreshBtn = document.getElementById("refresh-apps-btn");
  if (refreshBtn) {
    refreshBtn.addEventListener("click", async () => {
      const ok = await initFirebaseConnection();
      showToast(ok ? "Synced live registry with Firestore." : "Showing local studio preview (connect Firebase to sync live).");
    });
  }

  await initFirebaseConnection();
  preloader.finish();
}

document.addEventListener("DOMContentLoaded", bootstrap);
