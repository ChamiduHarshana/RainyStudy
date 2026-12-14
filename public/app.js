/**
 * RainyFocus Official Launch & Studio Control Script
 * - Frosted-glass Preloader with timeout safety
 * - Falling Sakura Flower Petals Canvas & Continuous Theme Cycling
 * - Background Audio (./song.mp3 + Web Audio gentle melody fallback, no title shown)
 * - XSS-safe, rAF-throttled Scroll-Aware Live Cursors
 * - Firebase Auth + Firestore Multi-App Control (apps/{appId})
 * - Hidden Admin Panel unlocked ONLY for chamiduharshana613@gmail.com
 */

(() => {
  'use strict';

// ============================================================================
// 1. Firebase Config Placeholder & Safe Defaults
// ============================================================================
// Optional: Paste your Firebase Web App config here if hosting outside Firebase
// Hosting (or leave blank when deployed on Firebase Hosting / using the modal).
const FIREBASE_CONFIG = {
  apiKey: '',
  authDomain: '',
  projectId: 'my-project-1693741678304',
  storageBucket: '',
  messagingSenderId: '',
  appId: '',
};

const AUTHORIZED_ADMIN_EMAIL = 'chamiduharshana613@gmail.com';
const DEFAULT_APP_ID = 'rainyfocus-v2';
const DEFAULT_FIRESTORE_DB_ID = 'ai-studio-android-rainyfoc-84b59ee1-4936-40d1-9aa9-9a9add711048';
const STORAGE_FB_CONFIG_KEY = 'rainyfocus_firebase_web_config_v1';
const STORAGE_FB_DB_KEY = 'rainyfocus_firebase_db_id_v1';

const DEFAULT_APK_URL =
  'https://github.com/ChamiduHarshana/RainyFocus/releases/download/v1.0.0/app-release.apk';
const DONATE_URL =
  'https://wa.me/94741773522?text=Hi%20Chamidu%2C%20I%20would%20like%20to%20support%20RainyFocus%20and%20xCHAMi%20STUDIO.';

const CYCLE_THEMES = [
  { id: 'sakura-twilight', label: 'Sakura Twilight' },
  { id: 'neon-rain', label: 'Neon Rain' },
  { id: 'zen-lantern', label: 'Zen Temple' },
  { id: 'hima-cyan', label: 'Hima Mist' },
  { id: 'forest-aurora', label: 'Forest Canopy' },
];

const DEFAULT_CATALOG = {
  [DEFAULT_APP_ID]: {
    appId: DEFAULT_APP_ID,
    appName: 'RainyFocus',
    studioName: 'xCHAMi STUDIO',
    platform: 'Android 9.0+',
    tagline: 'Serene sakura focus built for everyday student life.',
    versionName: '1.0.0',
    versionCode: 1,
    downloadUrl: DEFAULT_APK_URL,
    changelog:
      'Horizon Sun/Moon Pomodoro, 10 mixable nature atmospheres, Live Study Rooms, Multimodal Gemini AI Study Tutor (Sinhala/English/Singlish), flashcards, and Past/Model Paper storage.',
    forceUpdate: false,
    maintenanceMode: false,
    maintenanceMessage: '',
    announcementActive: false,
    announcementText: '',
    activeThemePreset: 'SAKURA_SUNSET',
    featureFlags: {
      aiTutorEnabled: true,
      liveRoomsEnabled: true,
      themeMixingEnabled: true,
      flashcardsEnabled: true,
    },
    remoteConfig: {
      defaultFocusMinutes: 25,
      defaultBreakMinutes: 5,
      minSupportedVersionCode: 1,
    },
  },
};

// ============================================================================
// 2. DOM, URL & Sanitization Helpers
// ============================================================================
const $ = (selector, scope = document) => {
  try {
    return scope ? scope.querySelector(selector) : null;
  } catch {
    return null;
  }
};

const $$ = (selector, scope = document) => {
  try {
    return scope ? Array.from(scope.querySelectorAll(selector)) : [];
  } catch {
    return [];
  }
};

function safeRun(label, fn) {
  try {
    return fn();
  } catch {
    return undefined;
  }
}

function safeClone(value) {
  try {
    if (typeof structuredClone === 'function') return structuredClone(value);
  } catch {
    // Fallback below
  }
  return JSON.parse(JSON.stringify(value));
}

function prefersReducedMotion() {
  try {
    return Boolean(window.matchMedia && window.matchMedia('(prefers-reduced-motion: reduce)').matches);
  } catch {
    return false;
  }
}

function safeStorageGet(key) {
  try {
    return window.localStorage.getItem(key);
  } catch {
    return null;
  }
}

function safeStorageSet(key, val) {
  try {
    window.localStorage.setItem(key, val);
    return true;
  } catch {
    return false;
  }
}

function safeStorageRemove(key) {
  try {
    window.localStorage.removeItem(key);
  } catch {
    // Ignore storage restriction
  }
}

function cssEscape(value) {
  try {
    if (typeof CSS !== 'undefined' && typeof CSS.escape === 'function') {
      return CSS.escape(String(value));
    }
  } catch {
    // Fallback below
  }
  return String(value).replace(/([^\w-])/g, '\\$1');
}

function sanitizeHttpUrl(rawUrl, fallback = '') {
  if (typeof rawUrl !== 'string') return fallback;
  const trimmed = rawUrl.trim();
  if (!trimmed) return fallback;
  try {
    const parsed = new URL(trimmed, window.location.origin);
    if (parsed.protocol === 'https:' || parsed.protocol === 'http:') {
      return parsed.href;
    }
  } catch {
    return fallback;
  }
  return fallback;
}

function isValidDocId(value) {
  return typeof value === 'string' && /^[a-zA-Z0-9_-]{2,80}$/.test(value.trim());
}

function isAuthorizedAdmin(user) {
  return Boolean(
    user &&
      typeof user.email === 'string' &&
      user.email.trim().toLowerCase() === AUTHORIZED_ADMIN_EMAIL
  );
}

function showToast(message, variant = 'info') {
  const container = $('#toast-container');
  if (!container || !message) return;
  const toast = document.createElement('div');
  toast.className = `toast${variant === 'error' ? ' is-error' : ''}`;
  toast.textContent = String(message);
  container.appendChild(toast);
  window.setTimeout(() => {
    toast.remove();
  }, 4200);
}

function triggerFlashClass(el, className) {
  if (!el) return;
  el.classList.remove(className);
  window.requestAnimationFrame(() => {
    window.requestAnimationFrame(() => {
      el.classList.add(className);
    });
  });
}

// ============================================================================
// 3. Preloader
// ============================================================================
function initPreloader() {
  const preloader = $('#preloader');
  const bar = $('#preloader-bar');
  const status = $('#preloader-status');
  const pct = $('#preloader-percent');
  const skipBtn = $('#preloader-skip');

  if (!preloader) return;

  let dismissed = false;
  let progress = 0;

  const stages = [
    { at: 20, text: 'Awakening sakura horizon...' },
    { at: 55, text: 'Preparing glassmorphic studio...' },
    { at: 85, text: 'Syncing live release registry...' },
    { at: 100, text: 'Ready.' },
  ];

  const dismiss = () => {
    if (dismissed) return;
    dismissed = true;
    if (bar) bar.style.width = '100%';
    if (pct) pct.textContent = '100%';
    if (status) status.textContent = 'Ready.';
    preloader.classList.add('is-hidden');
    window.setTimeout(() => {
      preloader.hidden = true;
    }, 560);
  };

  skipBtn?.addEventListener('click', dismiss);

  const stepTimer = window.setInterval(() => {
    if (dismissed) {
      window.clearInterval(stepTimer);
      return;
    }
    progress = Math.min(100, progress + (progress < 70 ? 18 : 10));
    if (bar) bar.style.width = `${progress}%`;
    if (pct) pct.textContent = `${progress}%`;
    const activeStage = stages.find((s) => progress <= s.at) || stages[stages.length - 1];
    if (status && activeStage) status.textContent = activeStage.text;

    if (progress >= 100) {
      window.clearInterval(stepTimer);
      window.setTimeout(dismiss, 220);
    }
  }, 110);

  window.addEventListener('load', () => {
    progress = 100;
    dismiss();
  });

  // Hard 2.5s failsafe timer so site always opens cleanly
  window.setTimeout(dismiss, 2500);
}

// ============================================================================
// 4. Static Asset & Donate Sync
// ============================================================================
function syncDonateLinks() {
  const safeDonate = sanitizeHttpUrl(DONATE_URL, '#donate');
  $$('[data-donate-link]').forEach((anchor) => {
    anchor.setAttribute('href', safeDonate);
  });
  const display = $('#donate-url-display');
  if (display) display.textContent = safeDonate;
}

function initPagePhotoFallback() {
  const frame = $('#page-photo-frame');
  const img = $('#page-photo-img');
  if (!frame || !img) return;

  let retried = false;

  const showFallback = () => {
    if (!retried) {
      retried = true;
      const currentSrc = img.getAttribute('src') || '';
      if (currentSrc.startsWith('./')) {
        img.setAttribute('src', currentSrc.slice(2));
        return;
      }
    }
    frame.classList.add('is-fallback');
  };

  const showPhoto = () => frame.classList.remove('is-fallback');

  img.addEventListener('error', showFallback);
  img.addEventListener('load', showPhoto);

  if (img.complete) {
    if (img.naturalWidth === 0) {
      showFallback();
    } else {
      showPhoto();
    }
  }
}

// ============================================================================
// 5. Falling Sakura Flower Petals Canvas
// ============================================================================
function initSakuraPetals() {
  const canvas = $('#sakura-canvas');
  if (!canvas) return;
  const ctx = canvas.getContext('2d');
  if (!ctx) return;

  const resize = () => {
    canvas.width = window.innerWidth;
    canvas.height = window.innerHeight;
  };
  resize();
  window.addEventListener('resize', resize, { passive: true });

  const petalColors = ['#ff85b3', '#ffb3d1', '#ffd6e7', '#ff4d9d'];
  const prefersReduced = prefersReducedMotion();
  const count = prefersReduced ? 12 : 34;

  const petals = Array.from({ length: count }, () => ({
    x: Math.random() * window.innerWidth,
    y: Math.random() * window.innerHeight,
    size: 5 + Math.random() * 7,
    speedY: 0.5 + Math.random() * 1.1,
    speedX: -0.3 + Math.random() * 0.6,
    swayAmp: 0.35 + Math.random() * 0.7,
    swayPhase: Math.random() * Math.PI * 2,
    rot: Math.random() * Math.PI * 2,
    rotSpeed: (Math.random() - 0.5) * 0.024,
    alpha: 0.3 + Math.random() * 0.45,
    color: petalColors[Math.floor(Math.random() * petalColors.length)],
  }));

  function drawPetal(p) {
    ctx.save();
    ctx.translate(p.x, p.y);
    ctx.rotate(p.rot);
    ctx.scale(1, 0.72 + Math.sin(p.swayPhase) * 0.24);
    ctx.globalAlpha = p.alpha;
    ctx.fillStyle = p.color;

    const s = p.size;
    ctx.beginPath();
    ctx.moveTo(0, -s);
    ctx.bezierCurveTo(s * 0.85, -s * 0.7, s * 0.9, s * 0.5, 0, s);
    ctx.bezierCurveTo(-s * 0.9, s * 0.5, -s * 0.85, -s * 0.7, 0, -s);
    ctx.fill();
    ctx.restore();
  }

  function frame() {
    ctx.clearRect(0, 0, canvas.width, canvas.height);

    for (const p of petals) {
      drawPetal(p);
      if (!prefersReduced) {
        p.swayPhase += 0.02;
        p.y += p.speedY;
        p.x += p.speedX + Math.sin(p.swayPhase) * p.swayAmp;
        p.rot += p.rotSpeed;

        if (p.y > canvas.height + 24) {
          p.y = -20;
          p.x = Math.random() * canvas.width;
        }
        if (p.x > canvas.width + 24) p.x = -20;
        if (p.x < -24) p.x = canvas.width + 20;
      }
    }

    if (!prefersReduced) {
      window.requestAnimationFrame(frame);
    }
  }

  frame();
}

// ============================================================================
// 6. Calm Web Audio Synthesized Melody Loop (Zero Song Title Shown in UI)
// ============================================================================
function initBackgroundAudio() {
  const widget = $('#right-audio-widget');
  const btn = $('#audio-mute-btn');
  const slider = $('#audio-volume-slider');
  const pct = $('#audio-volume-pct');
  const iconOff = $('#icon-sound-off');
  const iconOn = $('#icon-sound-on');

  if (!widget || !btn || !slider) return;

  let volume = Math.max(0, Math.min(1, Number(slider.value) / 100));
  let lastAudibleVolume = volume > 0 ? volume : 0.3;
  let userStopped = false;
  let isPlaying = false;

  let audioCtx = null;
  let masterGain = null;
  let synthTimer = null;
  let synthStep = 0;

  // Expressive calm 6/8 lyrical blossom melody loop (no titles shown anywhere)
  const melodyHz = [
    392.0, 440.0, 493.88, 587.33, 523.25, 493.88,
    440.0, 392.0, 329.63, 392.0, 440.0, 392.0,
    493.88, 523.25, 587.33, 659.25, 587.33, 523.25,
    493.88, 440.0, 392.0, 329.63, 293.66, 392.0,
    329.63, 392.0, 493.88, 440.0, 392.0, 329.63,
    293.66, 329.63, 392.0, 440.0, 392.0, null,
  ];
  const bassHz = [
    196.0, null, null, 246.94, null, null,
    220.0, null, null, 196.0, null, null,
    164.81, null, null, 261.63, null, null,
    246.94, null, null, 196.0, null, null,
    164.81, null, null, 220.0, null, null,
    146.83, null, null, 196.0, null, null,
  ];

  const ensureAudioContext = () => {
    try {
      const AudioCtx = window.AudioContext || window.webkitAudioContext;
      if (!AudioCtx) return null;
      if (!audioCtx) {
        try {
          if (navigator.audioSession) navigator.audioSession.type = 'playback';
        } catch {
          // Ignore unsupported audioSession
        }
        audioCtx = new AudioCtx();
        masterGain = audioCtx.createGain();
        masterGain.gain.value = 0;
        masterGain.connect(audioCtx.destination);
      }
      if (audioCtx.state === 'suspended') {
        audioCtx.resume().catch(() => {});
      }
      return audioCtx;
    } catch {
      return null;
    }
  };

  const applyVolume = () => {
    try {
      const effective = isPlaying ? volume : 0;
      if (masterGain && audioCtx) {
        masterGain.gain.setTargetAtTime(effective, audioCtx.currentTime, 0.05);
      }
    } catch {
      // Ignore Web Audio ramp error
    }
  };

  const scheduleVoice = (freq, durationSec, type, gainLevel, cutoffHz = 1550) => {
    try {
      if (!audioCtx || !masterGain || !freq || audioCtx.state !== 'running') return;
      const now = audioCtx.currentTime;
      const osc = audioCtx.createOscillator();
      const filter = audioCtx.createBiquadFilter();
      const env = audioCtx.createGain();

      osc.type = type;
      osc.frequency.setValueAtTime(freq, now);

      filter.type = 'lowpass';
      filter.frequency.setValueAtTime(cutoffHz, now);

      env.gain.setValueAtTime(0.0001, now);
      env.gain.exponentialRampToValueAtTime(gainLevel, now + 0.045);
      env.gain.exponentialRampToValueAtTime(0.0001, now + durationSec);

      osc.connect(filter);
      filter.connect(env);
      env.connect(masterGain);

      osc.start(now);
      osc.stop(now + durationSec + 0.06);
    } catch {
      // Ignore oscillator scheduling edge error
    }
  };

  const syncUI = () => {
    const active = isPlaying && volume > 0;
    const sliderPct = Math.round(volume * 100);
    const shownPct = active ? sliderPct : 0;

    widget.classList.toggle('is-playing', active);
    btn.setAttribute('aria-pressed', String(active));
    btn.setAttribute('aria-label', active ? 'Mute calm background audio' : 'Play calm background audio');
    iconOff?.toggleAttribute('hidden', active);
    iconOn?.toggleAttribute('hidden', !active);

    slider.value = String(sliderPct);
    slider.style.setProperty('--vol-fill', `${sliderPct}%`);
    if (pct) {
      pct.textContent = `${shownPct}%`;
    }
  };

  const stopSynthLoop = () => {
    if (synthTimer) {
      window.clearInterval(synthTimer);
      synthTimer = null;
    }
    isPlaying = false;
    applyVolume();
    syncUI();
  };

  const startSynthLoop = async () => {
    if (volume <= 0) {
      volume = lastAudibleVolume;
    }
    const ctx = ensureAudioContext();
    if (!ctx) {
      isPlaying = false;
      syncUI();
      return false;
    }
    try {
      if (ctx.state === 'suspended') {
        await ctx.resume();
      }
    } catch {
      // Autoplay still blocked until user gesture
    }

    if (ctx.state !== 'running') {
      isPlaying = false;
      syncUI();
      return false;
    }

    if (synthTimer) window.clearInterval(synthTimer);
    isPlaying = true;
    applyVolume();
    syncUI();

    const tick = () => {
      if (!isPlaying || volume <= 0) return;
      const idx = synthStep % melodyHz.length;
      if (melodyHz[idx]) {
        scheduleVoice(melodyHz[idx], 0.92, 'sine', 0.2, 1650);
        scheduleVoice(melodyHz[idx] * 2, 0.55, 'sine', 0.035, 1900);
      }
      if (bassHz[idx]) {
        scheduleVoice(bassHz[idx], 1.75, 'triangle', 0.13, 900);
      }
      synthStep += 1;
    };

    tick();
    synthTimer = window.setInterval(tick, 470);
    return true;
  };

  const unlockEvents = ['click', 'touchend', 'keydown'];
  const cleanupUnlock = () => {
    unlockEvents.forEach((evt) => document.removeEventListener(evt, handleUnlock));
  };

  async function handleUnlock(e) {
    if (e.target?.closest?.('#audio-mute-btn') || e.target?.closest?.('#audio-volume-slider')) {
      return;
    }
    if (userStopped) {
      cleanupUnlock();
      return;
    }
    const started = await startSynthLoop();
    if (started) {
      cleanupUnlock();
    }
  }

  unlockEvents.forEach((evt) => document.addEventListener(evt, handleUnlock, { passive: true }));

  btn.addEventListener('click', () => {
    if (isPlaying && volume > 0) {
      userStopped = true;
      stopSynthLoop();
    } else {
      userStopped = false;
      startSynthLoop();
    }
  });

  slider.addEventListener('input', () => {
    const next = Math.max(0, Math.min(1, Number(slider.value) / 100));
    volume = next;
    if (next > 0) {
      lastAudibleVolume = next;
      userStopped = false;
      if (!isPlaying) {
        startSynthLoop();
        return;
      }
    } else {
      userStopped = true;
      stopSynthLoop();
      return;
    }
    applyVolume();
    syncUI();
  });

  syncUI();
  startSynthLoop();
}

// ============================================================================
// 7. Continuous Automatic Theme Cycling
// ============================================================================
function initContinuousThemeCycle(onThemeChange) {
  let index = 0;

  const applyTheme = (idx) => {
    index = idx % CYCLE_THEMES.length;
    const theme = CYCLE_THEMES[index];
    document.body.dataset.cycleTheme = theme.id;
    if (typeof onThemeChange === 'function') {
      onThemeChange(theme);
    }
  };

  window.setInterval(() => {
    applyTheme(index + 1);
  }, 6500);

  applyTheme(0);
}

// ============================================================================
// 8. Scroll-Aware Live Cursors (Safe DOM APIs, Zero innerHTML)
// ============================================================================
class ScrollAwareLiveCursorsEngine {
  constructor() {
    this.peers = [
      { id: 'nethmi', name: 'Nethmi', color: '#ff85b3' },
      { id: 'kavindu', name: 'Kavindu', color: '#00f7ff' },
      { id: 'haruki', name: 'Haruki', color: '#a78bfa' },
    ];
    this.cursorStates = new Map();
    this.variationIndexMap = new Map();
    this.scrollFollowTimer = null;
    this.rafPending = false;
    this.step = 0;

    this.liveVariations = {
      'hero.liveLine': [
        'Sakura Twilight atmosphere flowing live',
        'Sinhala, English & Singlish supported across the AI Tutor',
        'Multi-theme mixing: Sakura Flower + Rainy + Zen Temple',
        '6-character Live Study Rooms keep peers in sync',
      ],
      'hero.cardStatus': [
        'Sakura Night · 25:00',
        'Horizon Sunset · 05:00 Break',
        'Room SAKU26 · Focusing',
        'Zen Temple · Calm Audio',
      ],
      'hero.tileTheme': [
        '10 Mixable Nature Themes',
        'Sakura + Rainy + Forest Mix',
        'Zen Temple + Hima Mist Mix',
      ],
      'timer.badge': [
        '25:00 Focus · 05:00 Break',
        '50:00 Past Paper · 10:00 Rest',
        'Sun Setting · Sea Horizon',
      ],
      'timer.checkinCue': [
        'Phone · Overthinking · Noise · Fatigue',
        '1-tap mindful check-in · Streak intact',
        'Track drift patterns across study sprints',
      ],
      'themes.mixCue': [
        'Layer favorite themes—such as Sakura Flower + Rainy + Zen Temple—into one custom acoustic and visual study sanctuary.',
        'Blend Rainy droplets with Forest canopy or Hima frost to match late-night past paper revision.',
      ],
      'rooms.code': ['SAKU26', 'RAIN24', 'KANDY7', 'AL2026'],
      'rooms.clock': ['24:18', '24:05', '18:52', '12:30'],
      'tutor.exEn': [
        '"Break down this 2024 Physics inclined-plane friction question step by step."',
        '"Explain how Le Chatelier\'s principle applies to this Chemistry equilibrium MCQ."',
      ],
      'tutor.exSinglish': [
        '"Meke normal reaction eka saha friction force eka hadana lesi widiya kiyala denna."',
        '"2024 A/L Physics paper eke me MCQ eka step-by-step explain karanna."',
      ],
      'suite.card1Meta': ['Again · Hard · Good · Easy', 'Next review: 10m · 1d · 4d'],
      'suite.card2Meta': ['Daily Blocks · Exam Countdowns', 'A/L & O/L Exam Timelines'],
      'suite.card3Meta': ['Zero Harsh Loops · Offline Ready', 'Rain · Stream · Chimes · Breeze'],
      'files.cat1Cue': ['2024 A/L Physics · Marking Schemes', '2023 O/L Science · Sinhala & English'],
      'files.cat2Cue': ['Provincial & Target Mock Sets', 'Western Province Term Model Papers'],
      'files.cat3Cue': ['Offline PDFs · AI Tutor Context', 'Organic Chemistry & Formula Tutes'],
      'creator.badge': ['xCHAMi STUDIO', 'Combined Maths · Physics · ICT'],
      'donate.status': ['xCHAMi STUDIO Fund', 'Support Student Releases'],
    };
  }

  getVisibleLiveTargets() {
    const vh = window.innerHeight || 800;
    const headerBottom = 72;
    const allTargets = $$('[data-live-id]');

    const inView = allTargets.filter((el) => {
      const r = el.getBoundingClientRect();
      return r.width > 0 && r.height > 0 && r.bottom > headerBottom && r.top < vh - 28;
    });

    if (inView.length > 0) return inView;

    const viewportCenterDocY = window.scrollY + vh * 0.5;
    return allTargets
      .map((el) => {
        const r = el.getBoundingClientRect();
        const elCenterDocY = r.top + window.scrollY + r.height * 0.5;
        return { el, dist: Math.abs(elCenterDocY - viewportCenterDocY) };
      })
      .sort((a, b) => a.dist - b.dist)
      .slice(0, 3)
      .map((item) => item.el);
  }

  positionPeerOnElement(peer, targetEl, actionLabel) {
    const r = targetEl.getBoundingClientRect();
    const docY = r.top + window.scrollY + Math.min(20, r.height * 0.5);
    const xRatio = Math.max(
      0.08,
      Math.min(0.86, (r.left + Math.min(115, r.width * 0.38)) / Math.max(1, window.innerWidth))
    );

    this.cursorStates.set(peer.id, {
      user: peer,
      xRatio,
      docY,
      activeLiveId: targetEl.dataset.liveId,
      actionLabel,
    });
  }

  advanceVisibleTargets(triggerLineUpdate = true) {
    const visibleTargets = this.getVisibleLiveTargets();
    if (visibleTargets.length === 0) return;

    this.step += 1;
    const activePeer = this.peers[this.step % this.peers.length];
    const targetEl = visibleTargets[this.step % visibleTargets.length];
    const targetId = targetEl.dataset.liveId;

    this.peers.forEach((peer, idx) => {
      const peerTarget = visibleTargets[(this.step + idx) % visibleTargets.length];
      if (!peerTarget) return;
      const isPrimary = peer.id === activePeer.id;
      this.positionPeerOnElement(peer, peerTarget, isPrimary ? 'Updating' : 'Reviewing');
    });

    if (triggerLineUpdate) {
      const updatableVisible = visibleTargets.filter(
        (el) => this.liveVariations[el.dataset.liveId]
      );
      const chosenEl = this.liveVariations[targetId]
        ? targetEl
        : updatableVisible[this.step % Math.max(1, updatableVisible.length)];

      if (chosenEl) {
        const id = chosenEl.dataset.liveId;
        const list = this.liveVariations[id];
        if (list && list.length > 0) {
          const nextIdx = ((this.variationIndexMap.get(id) ?? 0) + 1) % list.length;
          this.variationIndexMap.set(id, nextIdx);
          chosenEl.textContent = list[nextIdx];
          triggerFlashClass(chosenEl, 'live-line-updated');
          this.positionPeerOnElement(activePeer, chosenEl, 'Updated');
        }
      }
    }

    this.scheduleRender();
  }

  followUserScroll() {
    const visibleTargets = this.getVisibleLiveTargets();
    if (visibleTargets.length === 0) return;

    this.peers.forEach((peer, idx) => {
      const el = visibleTargets[idx % visibleTargets.length];
      if (el) {
        this.positionPeerOnElement(peer, el, idx === 0 ? 'Following' : 'Reading');
      }
    });
    this.scheduleRender();
  }

  scheduleRender() {
    if (this.rafPending) return;
    this.rafPending = true;
    window.requestAnimationFrame(() => {
      this.rafPending = false;
      this.render();
    });
  }

  createCursorElement(user) {
    const cursorEl = document.createElement('div');
    cursorEl.id = `cursor-${user.id}`;
    cursorEl.className = 'remote-cursor';

    const svgNS = 'http://www.w3.org/2000/svg';
    const svg = document.createElementNS(svgNS, 'svg');
    svg.setAttribute('class', 'remote-cursor-arrow');
    svg.setAttribute('viewBox', '0 0 24 24');
    svg.setAttribute('fill', 'none');

    const path = document.createElementNS(svgNS, 'path');
    path.setAttribute('d', 'M4 3L20 11.5L12.5 13.8L9.5 21L4 3Z');
    path.setAttribute('fill', user.color);
    path.setAttribute('stroke', '#090512');
    path.setAttribute('stroke-width', '1.5');
    path.setAttribute('stroke-linejoin', 'round');
    svg.appendChild(path);

    const tag = document.createElement('div');
    tag.className = 'remote-cursor-tag';
    tag.style.background = user.color;

    const nameSpan = document.createElement('span');
    nameSpan.className = 'remote-cursor-name';
    nameSpan.textContent = user.name;

    const actionSpan = document.createElement('span');
    actionSpan.className = 'remote-cursor-action';

    tag.append(nameSpan, actionSpan);
    cursorEl.append(svg, tag);
    return cursorEl;
  }

  init() {
    this.followUserScroll();

    window.addEventListener(
      'scroll',
      () => {
        this.scheduleRender();
        window.clearTimeout(this.scrollFollowTimer);
        this.scrollFollowTimer = window.setTimeout(() => {
          this.followUserScroll();
        }, 140);
      },
      { passive: true }
    );

    window.addEventListener('resize', () => this.followUserScroll(), { passive: true });

    if (prefersReducedMotion()) return;

    window.setInterval(() => {
      this.advanceVisibleTargets(true);
    }, 2600);
  }

  updateLiveLineFromTheme(theme) {
    const el = $('[data-live-id="hero.liveLine"]');
    if (!el) return;
    el.textContent = `${theme.label} atmosphere flowing live`;
    triggerFlashClass(el, 'live-line-updated');
  }

  render() {
    const layer = $('#live-cursors-layer');
    if (!layer) return;

    $$('[data-live-id][data-remote-focus]').forEach((el) => {
      el.removeAttribute('data-remote-focus');
      el.style.removeProperty('--remote-color');
    });

    for (const [id, state] of this.cursorStates.entries()) {
      const { user, xRatio, docY, activeLiveId, actionLabel } = state;

      let cursorEl = $(`#cursor-${cssEscape(id)}`, layer);
      if (!cursorEl) {
        cursorEl = this.createCursorElement(user);
        layer.appendChild(cursorEl);
      }

      const clientX = Math.max(8, Math.min(window.innerWidth - 155, xRatio * window.innerWidth));
      const clientY = docY - window.scrollY;
      const visible = clientY > -40 && clientY < window.innerHeight + 40;
      cursorEl.style.opacity = visible ? '1' : '0';
      cursorEl.style.transform = `translate3d(${clientX}px, ${clientY}px, 0)`;

      const actionEl = $('.remote-cursor-action', cursorEl);
      if (actionEl) {
        actionEl.textContent = actionLabel ? `· ${actionLabel}` : '';
      }

      let badgeEl = $(`#focus-badge-${cssEscape(id)}`);
      const target = activeLiveId
        ? $(`[data-live-id="${cssEscape(activeLiveId)}"]`)
        : null;

      if (target) {
        target.setAttribute('data-remote-focus', id);
        target.style.setProperty('--remote-color', user.color);
        const rect = target.getBoundingClientRect();
        if (rect.top > 66 && rect.top < window.innerHeight - 24) {
          if (!badgeEl) {
            badgeEl = document.createElement('div');
            badgeEl.id = `focus-badge-${id}`;
            badgeEl.className = 'remote-focus-badge';
            document.body.appendChild(badgeEl);
          }
          badgeEl.style.background = user.color;
          badgeEl.style.top = `${Math.max(66, rect.top - 24)}px`;
          badgeEl.style.left = `${Math.max(12, Math.min(window.innerWidth - 200, rect.left))}px`;
          badgeEl.textContent = `${user.name} · ${target.dataset.liveLabel || 'Live'}`;
        } else {
          badgeEl?.remove();
        }
      } else {
        badgeEl?.remove();
      }
    }
  }
}

// ============================================================================
// 9. Public Catalog Hydration (Safe Defaults + Live Firestore Sync)
// ============================================================================
const appCatalog = new Map(
  Object.entries(DEFAULT_CATALOG).map(([key, val]) => [key, safeClone(val)])
);

function renderPublicCatalog() {
  const primary = appCatalog.get(DEFAULT_APP_ID) || DEFAULT_CATALOG[DEFAULT_APP_ID];
  const safeApkUrl = sanitizeHttpUrl(primary.downloadUrl, DEFAULT_APK_URL);
  const versionName = primary.versionName || '1.0.0';

  $$('[data-apk-link]').forEach((anchor) => {
    anchor.setAttribute('href', safeApkUrl);
  });

  const urlDisplay = $('#apk-url-display');
  if (urlDisplay) urlDisplay.textContent = safeApkUrl;

  const kicker = $('#hero-version-kicker');
  if (kicker) {
    kicker.textContent = `v${versionName} · ${primary.platform || 'Android Release'} · Presented by ${primary.studioName || 'xCHAMi STUDIO'}`;
  }

  const releaseTag = $('#release-tag-badge');
  if (releaseTag) {
    releaseTag.textContent = primary.forceUpdate
      ? `v${versionName} · Required Update`
      : `v${versionName} · Stable`;
  }

  const changelogSummary = $('#live-changelog-summary');
  if (changelogSummary) {
    const notes = (primary.changelog || '').trim();
    if (notes && notes !== DEFAULT_CATALOG[DEFAULT_APP_ID].changelog) {
      changelogSummary.textContent = notes;
      changelogSummary.classList.remove('hidden');
      changelogSummary.hidden = false;
    } else {
      changelogSummary.textContent = '';
      changelogSummary.classList.add('hidden');
      changelogSummary.hidden = true;
    }
  }

  const bannerWrap = $('#live-banner-wrap');
  const banner = $('#live-banner');
  const bannerBadge = $('#live-banner-badge');
  const bannerText = $('#live-banner-text');

  if (bannerWrap && banner && bannerBadge && bannerText) {
    if (primary.maintenanceMode && primary.maintenanceMessage?.trim()) {
      banner.classList.add('is-maintenance');
      bannerBadge.textContent = 'MAINTENANCE';
      bannerText.textContent = primary.maintenanceMessage.trim();
      bannerWrap.classList.remove('hidden');
      bannerWrap.hidden = false;
    } else if (primary.announcementActive && primary.announcementText?.trim()) {
      banner.classList.remove('is-maintenance');
      bannerBadge.textContent = 'UPDATE';
      bannerText.textContent = primary.announcementText.trim();
      bannerWrap.classList.remove('hidden');
      bannerWrap.hidden = false;
    } else {
      banner.classList.remove('is-maintenance');
      bannerText.textContent = '';
      bannerWrap.classList.add('hidden');
      bannerWrap.hidden = true;
    }
  }
}

// ============================================================================
// 10. Firebase Auth + Hidden Studio Admin Panel (chamiduharshana613@gmail.com)
// ============================================================================
async function resolveFirebaseInit() {
  if (FIREBASE_CONFIG && FIREBASE_CONFIG.apiKey && FIREBASE_CONFIG.projectId) {
    return {
      config: FIREBASE_CONFIG,
      databaseId: safeStorageGet(STORAGE_FB_DB_KEY) || DEFAULT_FIRESTORE_DB_ID,
    };
  }

  try {
    const overrideRaw = safeStorageGet(STORAGE_FB_CONFIG_KEY);
    if (overrideRaw) {
      const parsed = JSON.parse(overrideRaw);
      if (parsed && parsed.apiKey && parsed.projectId) {
        return {
          config: parsed,
          databaseId: safeStorageGet(STORAGE_FB_DB_KEY) || DEFAULT_FIRESTORE_DB_ID,
        };
      }
    }
  } catch {
    // Ignore malformed local override
  }

  try {
    const response = await fetch('/__/firebase/init.json', { cache: 'no-store' });
    if (response.ok) {
      const config = await response.json();
      if (config && config.apiKey && config.projectId) {
        return {
          config,
          databaseId: safeStorageGet(STORAGE_FB_DB_KEY) || DEFAULT_FIRESTORE_DB_ID,
        };
      }
    }
  } catch {
    // Offline or non-Firebase-Hosting host
  }

  return null;
}

function initAuthAndControlLayer() {
  const loginModal = $('#login-modal');
  const openLoginBtn = $('#open-login-btn');
  const footerLoginBtn = $('#footer-login-btn');
  const closeLoginBtn = $('#close-login-btn');
  const loginBackdrop = $('#login-modal-backdrop');
  const loginForm = $('#site-login-form');
  const loginEmailInput = $('#login-email-input');
  const loginPasswordInput = $('#login-password-input');
  const loginSubmitBtn = $('#login-submit-btn');
  const siteLogoutBtn = $('#site-logout-btn');
  const accountStatusText = $('#account-status-text');

  const overrideForm = $('#firebase-override-form');
  const fbDbInput = $('#fb-db-id-input');
  const fbJsonInput = $('#fb-json-config-input');
  const fbClearBtn = $('#fb-clear-config-btn');

  // Strictly hidden Admin elements
  const adminTriggerBtn = $('#open-admin-drawer-btn');
  const adminPanel = $('#admin-panel');
  const adminBackdrop = $('#admin-panel-backdrop');
  const closeAdminBtn = $('#close-admin-btn');
  const adminSignOutBtn = $('#admin-signout-btn');
  const adminSelector = $('#admin-app-selector');
  const adminNewAppIdInput = $('#admin-new-app-id');
  const adminAddAppBtn = $('#admin-add-app-btn');
  const adminAppForm = $('#admin-app-form');
  const adminDeleteBtn = $('#admin-delete-app-btn');

  let fbContext = null;
  let currentUser = null;
  let selectedAppId = DEFAULT_APP_ID;
  let unsubApps = null;
  let syncChannel = null;

  try {
    if (typeof BroadcastChannel === 'function') {
      syncChannel = new BroadcastChannel('rainyfocus_catalog_sync');
      syncChannel.addEventListener('message', (event) => {
        try {
          const msg = event?.data;
          if (!msg || !isValidDocId(msg.appId)) return;
          if (msg.type === 'upsert' && msg.payload) {
            appCatalog.set(msg.appId, msg.payload);
            renderPublicCatalog();
          } else if (msg.type === 'delete' && msg.appId !== DEFAULT_APP_ID) {
            appCatalog.delete(msg.appId);
            renderPublicCatalog();
          }
        } catch {
          // Ignore malformed broadcast payload
        }
      });
    }
  } catch {
    syncChannel = null;
  }

  const setHiddenState = (el, shouldHide) => {
    if (!el) return;
    el.classList.toggle('hidden', shouldHide);
    el.hidden = shouldHide;
    el.setAttribute('aria-hidden', String(shouldHide));
  };

  const lockAdminUi = () => {
    setHiddenState(adminTriggerBtn, true);
    setHiddenState(adminPanel, true);
    if (adminSelector) adminSelector.replaceChildren();
    adminAppForm?.reset();
  };

  const unlockAdminUi = () => {
    if (!isAuthorizedAdmin(currentUser)) {
      lockAdminUi();
      return;
    }
    setHiddenState(adminTriggerBtn, false);
    populateAdminSelector();
  };

  const openLoginModal = () => {
    setHiddenState(loginModal, false);
    loginEmailInput?.focus();
  };

  const closeLoginModal = () => {
    setHiddenState(loginModal, true);
  };

  const openAdminPanel = () => {
    if (!isAuthorizedAdmin(currentUser)) {
      lockAdminUi();
      return;
    }
    populateAdminSelector();
    loadAppIntoAdminForm(selectedAppId);
    setHiddenState(adminPanel, false);
  };

  const closeAdminPanel = () => {
    setHiddenState(adminPanel, true);
  };

  function populateAdminSelector() {
    if (!adminSelector || !isAuthorizedAdmin(currentUser)) return;
    adminSelector.replaceChildren();
    for (const appId of appCatalog.keys()) {
      const opt = document.createElement('option');
      opt.value = appId;
      opt.textContent = `${appId} (${appCatalog.get(appId)?.appName || appId})`;
      adminSelector.appendChild(opt);
    }
    if (!appCatalog.has(selectedAppId)) {
      selectedAppId = DEFAULT_APP_ID;
    }
    adminSelector.value = selectedAppId;
    loadAppIntoAdminForm(selectedAppId);
  }

  const setInputValue = (selector, value) => {
    const el = $(selector);
    if (el) el.value = value;
  };

  const setCheckboxChecked = (selector, checked) => {
    const el = $(selector);
    if (el) el.checked = Boolean(checked);
  };

  const getInputValue = (selector) => $(selector)?.value ?? '';
  const isCheckboxChecked = (selector) => Boolean($(selector)?.checked);

  function loadAppIntoAdminForm(appId) {
    if (!isAuthorizedAdmin(currentUser)) return;
    const item = appCatalog.get(appId) || DEFAULT_CATALOG[DEFAULT_APP_ID];
    selectedAppId = appId;

    setInputValue('#ctrl-app-name', item.appName || '');
    setInputValue('#ctrl-platform', item.platform || 'Android 9.0+');
    setInputValue('#ctrl-version-name', item.versionName || '1.0.0');
    setInputValue('#ctrl-version-code', String(item.versionCode || 1));
    setInputValue('#ctrl-tagline', item.tagline || '');
    setInputValue('#ctrl-download-url', item.downloadUrl || '');
    setInputValue('#ctrl-theme-preset', item.activeThemePreset || 'SAKURA_SUNSET');
    setCheckboxChecked('#ctrl-force-update', item.forceUpdate);
    setCheckboxChecked('#ctrl-maintenance-mode', item.maintenanceMode);
    setCheckboxChecked('#ctrl-announcement-active', item.announcementActive);
    setInputValue('#ctrl-maintenance-msg', item.maintenanceMessage || '');
    setInputValue('#ctrl-announcement-text', item.announcementText || '');
    setInputValue('#ctrl-changelog', item.changelog || '');
    setInputValue('#ctrl-feature-flags', JSON.stringify(item.featureFlags || {}, null, 2));
    setInputValue('#ctrl-remote-config', JSON.stringify(item.remoteConfig || {}, null, 2));

    if (adminDeleteBtn) {
      adminDeleteBtn.disabled = appId === DEFAULT_APP_ID;
    }
  }

  const syncAccountUi = (user) => {
    currentUser = user || null;
    const signedIn = Boolean(currentUser);
    const adminAllowed = isAuthorizedAdmin(currentUser);

    if (accountStatusText) {
      accountStatusText.textContent = signedIn
        ? `Signed in as ${currentUser.email || 'user'}`
        : fbContext
          ? 'Not signed in'
          : 'Offline showcase mode (connect Firebase below to sign in)';
    }

    if (openLoginBtn) {
      openLoginBtn.textContent = signedIn ? 'Account' : 'Login';
    }
    if (footerLoginBtn) {
      footerLoginBtn.textContent = signedIn ? 'Account' : 'Login';
    }

    setHiddenState(siteLogoutBtn, !signedIn);
    if (loginSubmitBtn) {
      loginSubmitBtn.disabled = signedIn;
    }

    if (adminAllowed) {
      unlockAdminUi();
    } else {
      lockAdminUi();
    }
  };

  // Hydrate optional saved Firebase overrides and start strictly locked
  const savedDbId = safeStorageGet(STORAGE_FB_DB_KEY);
  if (fbDbInput && savedDbId) fbDbInput.value = savedDbId;
  const savedJson = safeStorageGet(STORAGE_FB_CONFIG_KEY);
  if (fbJsonInput && savedJson) fbJsonInput.value = savedJson;
  lockAdminUi();
  syncAccountUi(null);

  openLoginBtn?.addEventListener('click', openLoginModal);
  footerLoginBtn?.addEventListener('click', openLoginModal);
  closeLoginBtn?.addEventListener('click', closeLoginModal);
  loginBackdrop?.addEventListener('click', closeLoginModal);

  adminTriggerBtn?.addEventListener('click', openAdminPanel);
  closeAdminBtn?.addEventListener('click', closeAdminPanel);
  adminBackdrop?.addEventListener('click', closeAdminPanel);

  document.addEventListener('keydown', (e) => {
    if (e.key === 'Escape') {
      closeLoginModal();
      closeAdminPanel();
    }
  });

  async function handleSignOut() {
    if (!fbContext) return;
    try {
      await fbContext.signOut(fbContext.auth);
      lockAdminUi();
      showToast('Signed out.');
    } catch {
      showToast('Could not sign out cleanly.', 'error');
    }
  }

  siteLogoutBtn?.addEventListener('click', handleSignOut);
  adminSignOutBtn?.addEventListener('click', handleSignOut);

  loginForm?.addEventListener('submit', async (e) => {
    e.preventDefault();
    if (!fbContext) {
      showToast('Connect Firebase Hosting or paste your Web SDK JSON first.', 'error');
      return;
    }

    const email = loginEmailInput?.value?.trim() || '';
    const password = loginPasswordInput?.value || '';
    if (!email || !password) return;

    try {
      if (loginSubmitBtn) loginSubmitBtn.disabled = true;
      const cred = await fbContext.signInWithEmailAndPassword(fbContext.auth, email, password);
      if (loginPasswordInput) loginPasswordInput.value = '';
      closeLoginModal();

      if (isAuthorizedAdmin(cred.user)) {
        showToast('Welcome back. Studio Panel unlocked.');
      } else {
        showToast('Signed in.');
      }
    } catch (err) {
      const code = err?.code || '';
      if (code === 'auth/invalid-credential' || code === 'auth/wrong-password' || code === 'auth/user-not-found') {
        showToast('Invalid email or password.', 'error');
      } else {
        showToast('Sign-in failed. Check Firebase Authentication settings.', 'error');
      }
    } finally {
      if (loginSubmitBtn && !currentUser) loginSubmitBtn.disabled = false;
    }
  });

  overrideForm?.addEventListener('submit', async (e) => {
    e.preventDefault();
    const dbId = fbDbInput?.value?.trim() || DEFAULT_FIRESTORE_DB_ID;
    const rawJson = fbJsonInput?.value?.trim() || '';
    try {
      if (rawJson) {
        const parsed = JSON.parse(rawJson);
        if (!parsed.apiKey || !parsed.projectId) {
          throw new Error('Missing apiKey or projectId');
        }
        safeStorageSet(STORAGE_FB_CONFIG_KEY, JSON.stringify(parsed));
      }
      safeStorageSet(STORAGE_FB_DB_KEY, dbId);
      showToast('Firebase settings saved. Connecting...');
      await connectFirebase();
    } catch {
      showToast('Invalid Firebase Web SDK JSON.', 'error');
    }
  });

  fbClearBtn?.addEventListener('click', async () => {
    safeStorageRemove(STORAGE_FB_CONFIG_KEY);
    safeStorageRemove(STORAGE_FB_DB_KEY);
    if (fbJsonInput) fbJsonInput.value = '';
    if (fbDbInput) fbDbInput.value = DEFAULT_FIRESTORE_DB_ID;
    showToast('Local Firebase override cleared.');
    await connectFirebase();
  });

  adminSelector?.addEventListener('change', () => {
    if (!isAuthorizedAdmin(currentUser)) return;
    loadAppIntoAdminForm(adminSelector.value);
  });

  adminAddAppBtn?.addEventListener('click', () => {
    if (!isAuthorizedAdmin(currentUser)) {
      lockAdminUi();
      return;
    }
    const newId = adminNewAppIdInput?.value?.trim() || '';
    if (!isValidDocId(newId)) {
      showToast('App ID must be 2-80 chars using letters, numbers, _ or -.', 'error');
      return;
    }
    if (!appCatalog.has(newId)) {
      appCatalog.set(newId, {
        ...safeClone(DEFAULT_CATALOG[DEFAULT_APP_ID]),
        appId: newId,
        appName: newId,
        downloadUrl: '',
        changelog: '',
      });
    }
    if (adminNewAppIdInput) adminNewAppIdInput.value = '';
    selectedAppId = newId;
    populateAdminSelector();
    loadAppIntoAdminForm(newId);
  });

  adminAppForm?.addEventListener('submit', async (e) => {
    e.preventDefault();
    if (!fbContext || !isAuthorizedAdmin(currentUser)) {
      lockAdminUi();
      showToast('Authorized studio session required.', 'error');
      return;
    }

    const appId = selectedAppId;
    if (!isValidDocId(appId)) {
      showToast('Invalid appId.', 'error');
      return;
    }

    const rawUrl = getInputValue('#ctrl-download-url').trim();
    const safeUrl = rawUrl === '' ? '' : sanitizeHttpUrl(rawUrl, null);
    if (safeUrl === null) {
      showToast('Download URL must start with https:// or http://.', 'error');
      return;
    }

    let featureFlags = {};
    let remoteConfig = {};
    try {
      const ffText = getInputValue('#ctrl-feature-flags').trim();
      featureFlags = ffText ? JSON.parse(ffText) : {};
      const rcText = getInputValue('#ctrl-remote-config').trim();
      remoteConfig = rcText ? JSON.parse(rcText) : {};
      if (typeof featureFlags !== 'object' || Array.isArray(featureFlags) || featureFlags === null) {
        throw new Error('featureFlags');
      }
      if (typeof remoteConfig !== 'object' || Array.isArray(remoteConfig) || remoteConfig === null) {
        throw new Error('remoteConfig');
      }
    } catch {
      showToast('Feature Flags and Remote Config must be valid JSON objects.', 'error');
      return;
    }

    const versionCode = Number.parseInt(getInputValue('#ctrl-version-code'), 10);
    if (!Number.isInteger(versionCode) || versionCode < 1 || versionCode > 1000000) {
      showToast('Version code must be an integer between 1 and 1,000,000.', 'error');
      return;
    }

    const payload = {
      appId,
      appName: getInputValue('#ctrl-app-name').trim().slice(0, 80),
      studioName: 'xCHAMi STUDIO',
      platform: getInputValue('#ctrl-platform').trim().slice(0, 40) || 'Android 9.0+',
      tagline: getInputValue('#ctrl-tagline').trim().slice(0, 200),
      versionName: getInputValue('#ctrl-version-name').trim().slice(0, 40),
      versionCode,
      downloadUrl: safeUrl,
      changelog: getInputValue('#ctrl-changelog').trim().slice(0, 2500),
      forceUpdate: isCheckboxChecked('#ctrl-force-update'),
      maintenanceMode: isCheckboxChecked('#ctrl-maintenance-mode'),
      maintenanceMessage: getInputValue('#ctrl-maintenance-msg').trim().slice(0, 500),
      announcementActive: isCheckboxChecked('#ctrl-announcement-active'),
      announcementText: getInputValue('#ctrl-announcement-text').trim().slice(0, 500),
      activeThemePreset: getInputValue('#ctrl-theme-preset') || 'SAKURA_SUNSET',
      featureFlags,
      remoteConfig,
      updatedBy: currentUser.email,
      updatedAt: fbContext.serverTimestamp(),
    };

    try {
      const ref = fbContext.doc(fbContext.db, 'apps', appId);
      await fbContext.setDoc(ref, payload);
      const localRecord = { ...payload, updatedAt: Date.now() };
      appCatalog.set(appId, localRecord);
      renderPublicCatalog();
      try {
        syncChannel?.postMessage({ type: 'upsert', appId, payload: localRecord });
      } catch {
        // Ignore BroadcastChannel unavailability
      }
      showToast(`Published ${appId} live to Firebase.`);
    } catch {
      showToast(
        'Publish blocked by Firestore rules. Ensure chamiduharshana613@gmail.com is verified or listed in /admins/{uid}.',
        'error'
      );
    }
  });

  adminDeleteBtn?.addEventListener('click', async () => {
    if (!fbContext || !isAuthorizedAdmin(currentUser)) {
      lockAdminUi();
      return;
    }
    if (selectedAppId === DEFAULT_APP_ID) {
      showToast('Primary RainyFocus entry cannot be deleted.', 'error');
      return;
    }
    try {
      await fbContext.deleteDoc(fbContext.doc(fbContext.db, 'apps', selectedAppId));
      const deletedId = selectedAppId;
      appCatalog.delete(deletedId);
      selectedAppId = DEFAULT_APP_ID;
      renderPublicCatalog();
      populateAdminSelector();
      try {
        syncChannel?.postMessage({ type: 'delete', appId: deletedId });
      } catch {
        // Ignore BroadcastChannel unavailability
      }
      showToast('App removed from registry.');
    } catch {
      showToast('Could not delete app entry.', 'error');
    }
  });

  async function connectFirebase() {
    if (typeof unsubApps === 'function') {
      unsubApps();
      unsubApps = null;
    }

    const resolved = await resolveFirebaseInit();
    if (!resolved) {
      fbContext = null;
      syncAccountUi(null);
      return;
    }

    try {
      const [appMod, authMod, fsMod] = await Promise.all([
        import('https://www.gstatic.com/firebasejs/11.6.0/firebase-app.js'),
        import('https://www.gstatic.com/firebasejs/11.6.0/firebase-auth.js'),
        import('https://www.gstatic.com/firebasejs/11.6.0/firebase-firestore.js'),
      ]);

      const appName = `rf-${resolved.config.projectId}-${resolved.databaseId}`;
      const existing = appMod.getApps().find((a) => a.name === appName);
      const firebaseApp = existing || appMod.initializeApp(resolved.config, appName);
      const auth = authMod.getAuth(firebaseApp);
      const db = fsMod.getFirestore(firebaseApp, resolved.databaseId);

      fbContext = {
        auth,
        db,
        signInWithEmailAndPassword: authMod.signInWithEmailAndPassword,
        signOut: authMod.signOut,
        doc: fsMod.doc,
        setDoc: fsMod.setDoc,
        deleteDoc: fsMod.deleteDoc,
        serverTimestamp: fsMod.serverTimestamp,
      };

      authMod.onAuthStateChanged(auth, (user) => {
        syncAccountUi(user);
      });

      const appsCol = fsMod.collection(db, 'apps');
      unsubApps = fsMod.onSnapshot(
        appsCol,
        (snapshot) => {
          snapshot.forEach((docSnap) => {
            const data = docSnap.data();
            if (data && isValidDocId(docSnap.id)) {
              appCatalog.set(docSnap.id, { ...data, appId: docSnap.id });
            }
          });
          renderPublicCatalog();
          if (isAuthorizedAdmin(currentUser)) {
            populateAdminSelector();
          }
        },
        () => {
          // Silent fallback to DEFAULT_CATALOG if rules/network prevent snapshot
        }
      );
    } catch {
      fbContext = null;
      syncAccountUi(null);
    }
  }

  connectFirebase();
}

// ============================================================================
// 11. Bootstrap Application
// ============================================================================
function bootstrap() {
  safeRun('preloader', initPreloader);
  safeRun('donate', syncDonateLinks);
  safeRun('catalog', renderPublicCatalog);
  safeRun('photo', initPagePhotoFallback);
  safeRun('sakura', initSakuraPetals);
  safeRun('audio', initBackgroundAudio);

  const liveCursors = safeRun('cursors', () => {
    const engine = new ScrollAwareLiveCursorsEngine();
    engine.init();
    return engine;
  });

  safeRun('themeCycle', () => {
    initContinuousThemeCycle((theme) => {
      liveCursors?.updateLiveLineFromTheme(theme);
    });
  });

  safeRun('authAndControl', initAuthAndControlLayer);
}

if (document.readyState === 'loading') {
  document.addEventListener('DOMContentLoaded', bootstrap);
} else {
  bootstrap();
}
})();
