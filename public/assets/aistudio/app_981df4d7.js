/**
 * RainyFocus Official Launch Website
 * - Falling Sakura Flower Petals Canvas
 * - Continuous Automatic Neon-Sakura Theme Cycling
 * - Background Song (looping MP3)
 * - Scroll-Aware Automated Live Multiplayer Cursors & Live Line/Text Updates (Read-Only)
 * Zero-build vanilla ES module ready for GitHub Pages (./app.js)
 */

// ============================================================================
// 1. Configurable Release Constants & Theme Palettes
// ============================================================================
const RELEASE_APK_URL =
  'https://github.com/ChamiduHarshana/RainyFocus/releases/download/v1.0.0/app-release.apk';

// Replace with your preferred Ko-fi, Buy Me a Coffee, Stripe, or supporter page URL
const DONATE_URL =
  'https://wa.me/94741773522?text=Hi%20Chamidu%2C%20I%20would%20like%20to%20support%20RainyFocus%20and%20xCHAMi%20STUDIO.';

const CYCLE_THEMES = [
  { id: 'sakura-twilight', label: 'Sakura Twilight' },
  { id: 'neon-rain', label: 'Neon Rain' },
  { id: 'zen-lantern', label: 'Zen Temple' },
  { id: 'hima-cyan', label: 'Hima Mist' },
  { id: 'forest-aurora', label: 'Forest Canopy' },
];

// ============================================================================
// 2. Utilities
// ============================================================================
function $(selector, scope = document) {
  return scope.querySelector(selector);
}

function $$(selector, scope = document) {
  return Array.from(scope.querySelectorAll(selector));
}

function escapeHtml(str) {
  return String(str)
    .replaceAll('&', '&amp;')
    .replaceAll('<', '&lt;')
    .replaceAll('>', '&gt;')
    .replaceAll('"', '&quot;')
    .replaceAll("'", '&#39;');
}

function syncApkDownloadLinks() {
  $$('[data-apk-link]').forEach((anchor) => {
    anchor.setAttribute('href', RELEASE_APK_URL);
  });
  const display = $('#apk-url-display');
  if (display) display.textContent = RELEASE_APK_URL;
}

function syncDonateLinks() {
  $$('[data-donate-link]').forEach((anchor) => {
    anchor.setAttribute('href', DONATE_URL);
  });
  const display = $('#donate-url-display');
  if (display) display.textContent = DONATE_URL;
}

function initPagePhotoFallback() {
  const frame = $('#page-photo-frame');
  const img = $('#page-photo-img');
  if (!frame || !img) return;

  const showFallback = () => frame.classList.add('is-fallback');
  const showPhoto = () => frame.classList.remove('is-fallback');

  img.addEventListener('error', showFallback);
  img.addEventListener('load', showPhoto);

  if (img.complete && img.naturalWidth === 0) {
    showFallback();
  }
}

// ============================================================================
// 3. Falling Sakura Flower Petals Canvas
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
  window.addEventListener('resize', resize);

  const petalColors = ['#ff85b3', '#ffb3d1', '#ffd6e7', '#ff4d9d'];
  const prefersReduced = window.matchMedia('(prefers-reduced-motion: reduce)').matches;
  const count = prefersReduced ? 12 : 36;

  const petals = Array.from({ length: count }, () => ({
    x: Math.random() * window.innerWidth,
    y: Math.random() * window.innerHeight,
    size: 5 + Math.random() * 7,
    speedY: 0.55 + Math.random() * 1.15,
    speedX: -0.35 + Math.random() * 0.7,
    swayAmp: 0.35 + Math.random() * 0.75,
    swayPhase: Math.random() * Math.PI * 2,
    rot: Math.random() * Math.PI * 2,
    rotSpeed: (Math.random() - 0.5) * 0.025,
    alpha: 0.32 + Math.random() * 0.48,
    color: petalColors[Math.floor(Math.random() * petalColors.length)],
  }));

  function drawPetal(p) {
    ctx.save();
    ctx.translate(p.x, p.y);
    ctx.rotate(p.rot);
    ctx.scale(1, 0.72 + Math.sin(p.swayPhase) * 0.25);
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
      requestAnimationFrame(frame);
    }
  }

  frame();
}

// ============================================================================
// 4. Background Song (GitHub ekata dapu MP3 eka)
// ============================================================================
// Song eka index.html thiyena thanama thiyenna one
const SONG_URL = './song.mp3';

function initBackgroundSong() {
  const song = new Audio(SONG_URL);
  song.loop = true;
  song.preload = 'auto';

  const widget = $('#right-audio-widget');
  const btn = $('#audio-mute-btn');
  const slider = $('#audio-volume-slider');
  const pct = $('#audio-volume-pct');

  let volume = 0.3;
  let userStopped = false;
  let ctx = null;
  let gain = null;

  const applyVolume = () => {
    if (gain) {
      gain.gain.value = volume;
      song.volume = 1;
    } else {
      song.volume = volume;
    }
  };

  // iPhone wala audio.volume wada karanne na, e nisa Web Audio gain eka use karanawa
  const connectGain = () => {
    // audio.volume wada karana devices (Android, computer) walata Web Audio ona na
    const probe = new Audio();
    probe.volume = 0.5;
    if (probe.volume === 0.5 && !/iPad|iPhone|iPod/.test(navigator.userAgent) && !(navigator.maxTouchPoints > 1 && /Mac/.test(navigator.userAgent))) return;
    if (location.protocol === 'file:') return;
    const AudioCtx = window.AudioContext || window.webkitAudioContext;
    if (!AudioCtx) return;
    if (!ctx) {
      // iPhone silent switch eka on unath song eka ahenna
      if (navigator.audioSession) navigator.audioSession.type = 'playback';
      ctx = new AudioCtx();
      gain = ctx.createGain();
      ctx.createMediaElementSource(song).connect(gain);
      gain.connect(ctx.destination);
      applyVolume();
    }
    if (ctx.state !== 'running') ctx.resume().catch(() => {});
  };

  const syncUI = () => {
    const playing = !song.paused;
    const shown = playing ? Math.round(volume * 100) : 0;
    widget?.classList.toggle('is-playing', playing);
    btn?.setAttribute('aria-pressed', String(playing));
    btn?.setAttribute('aria-label', playing ? 'Stop background song' : 'Play background song');
    $('#icon-sound-off')?.toggleAttribute('hidden', playing);
    $('#icon-sound-on')?.toggleAttribute('hidden', !playing);
    if (slider) {
      slider.value = String(Math.round(volume * 100));
      slider.style.setProperty('--vol-fill', `${Math.round(volume * 100)}%`);
    }
    if (pct) pct.textContent = `${shown}%`;
  };

  const play = () => song.play().catch(() => {});

  // Palaweni click/tap/key eken song eka patan gannawa
  const events = ['click', 'touchend', 'keydown'];
  const unlock = (e) => {
    if (e.target?.closest?.('#audio-mute-btn')) return;
    if (!userStopped) {
      connectGain();
      play();
    }
  };
  events.forEach((e) => document.addEventListener(e, unlock, { passive: true }));

  btn?.addEventListener('click', () => {
    connectGain();
    userStopped = !song.paused;
    if (userStopped) song.pause();
    else play();
  });

  slider?.addEventListener('input', () => {
    volume = Number(slider.value) / 100;
    applyVolume();
    syncUI();
  });

  song.addEventListener('play', syncUI);
  song.addEventListener('pause', syncUI);

  applyVolume();
  syncUI();
  play();
}

// ============================================================================
// 5. Continuous Automatic Theme Cycling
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

  setInterval(() => {
    applyTheme(index + 1);
  }, 6500);

  applyTheme(0);
}

// ============================================================================
// 6. Scroll-Aware Automated Live Multiplayer Cursors & Auto Line Updates
//    Tracks window.scrollY & visible viewport; strictly non-editable by user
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
    this.step = 0;

    // Live rotating captions & status variations across every section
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
      'suite.card1Meta': [
        'Again · Hard · Good · Easy',
        'Next review: 10m · 1d · 4d',
      ],
      'suite.card2Meta': [
        'Daily Blocks · Exam Countdowns',
        'A/L & O/L Exam Timelines',
      ],
      'suite.card3Meta': [
        'Zero Harsh Loops · Offline Ready',
        'Rain · Stream · Chimes · Breeze',
      ],
      'files.cat1Cue': [
        '2024 A/L Physics · Marking Schemes',
        '2023 O/L Science · Sinhala & English',
      ],
      'files.cat2Cue': [
        'Provincial & Target Mock Sets',
        'Western Province Term Model Papers',
      ],
      'files.cat3Cue': [
        'Offline PDFs · AI Tutor Context',
        'Organic Chemistry & Formula Tutes',
      ],
      'release.tag': [
        'v1.0.0 · Stable',
        'v1.0.0 · Android APK Ready',
      ],
      'creator.badge': [
        'xCHAMi STUDIO',
        'Combined Maths · Physics · ICT',
      ],
      'donate.status': [
        'xCHAMi STUDIO Fund',
        'Support Student Releases',
      ],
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

    // Fallback: pick targets closest to current viewport center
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

    this.step++;
    const activePeer = this.peers[this.step % this.peers.length];
    const targetEl = visibleTargets[this.step % visibleTargets.length];
    const targetId = targetEl.dataset.liveId;

    // Keep secondary peers gently positioned on other visible targets in the current viewport
    this.peers.forEach((peer, idx) => {
      const peerTarget = visibleTargets[(this.step + idx) % visibleTargets.length];
      if (!peerTarget) return;
      const isPrimary = peer.id === activePeer.id;
      this.positionPeerOnElement(peer, peerTarget, isPrimary ? 'Updating' : 'Reviewing');
    });

    // Update a visible live line if it has rotating variations
    if (triggerLineUpdate) {
      const updatableVisible = visibleTargets.filter(
        (el) => this.liveVariations[el.dataset.liveId]
      );
      const chosenEl =
        this.liveVariations[targetId]
          ? targetEl
          : updatableVisible[this.step % Math.max(1, updatableVisible.length)];

      if (chosenEl) {
        const id = chosenEl.dataset.liveId;
        const list = this.liveVariations[id];
        if (list && list.length > 0) {
          const nextIdx = ((this.variationIndexMap.get(id) ?? 0) + 1) % list.length;
          this.variationIndexMap.set(id, nextIdx);
          chosenEl.textContent = list[nextIdx];
          chosenEl.classList.remove('live-line-updated');
          void chosenEl.offsetWidth;
          chosenEl.classList.add('live-line-updated');
          this.positionPeerOnElement(activePeer, chosenEl, 'Updated');
        }
      }
    }

    this.render();
  }

  followUserScroll() {
    const visibleTargets = this.getVisibleLiveTargets();
    if (visibleTargets.length === 0) return;

    // Immediately bring all multiplayer cursors smoothly into the user's current scroll viewport
    this.peers.forEach((peer, idx) => {
      const el = visibleTargets[idx % visibleTargets.length];
      if (el) {
        this.positionPeerOnElement(peer, el, idx === 0 ? 'Following' : 'Reading');
      }
    });
    this.render();
  }

  init() {
    this.followUserScroll();

    // Update viewport positions seamlessly while scrolling & retarget cursors onto newly scrolled-into cards
    window.addEventListener(
      'scroll',
      () => {
        this.render();
        clearTimeout(this.scrollFollowTimer);
        this.scrollFollowTimer = setTimeout(() => {
          this.followUserScroll();
        }, 140);
      },
      { passive: true }
    );

    window.addEventListener('resize', () => this.followUserScroll(), { passive: true });

    const prefersReduced = window.matchMedia('(prefers-reduced-motion: reduce)').matches;
    if (prefersReduced) return;

    setInterval(() => {
      this.advanceVisibleTargets(true);
    }, 2400);
  }

  updateLiveLineFromTheme(theme) {
    const el = $('[data-live-id="hero.liveLine"]');
    if (!el) return;
    el.textContent = `${theme.label} atmosphere flowing live`;
    el.classList.remove('live-line-updated');
    void el.offsetWidth;
    el.classList.add('live-line-updated');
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

      let cursorEl = $(`#cursor-${CSS.escape(id)}`, layer);
      if (!cursorEl) {
        cursorEl = document.createElement('div');
        cursorEl.id = `cursor-${id}`;
        cursorEl.className = 'remote-cursor';
        cursorEl.innerHTML = `
          <svg class="remote-cursor-arrow" viewBox="0 0 24 24" fill="none">
            <path d="M4 3L20 11.5L12.5 13.8L9.5 21L4 3Z" fill="${user.color}" stroke="#090512" stroke-width="1.5" stroke-linejoin="round"/>
          </svg>
          <div class="remote-cursor-tag" style="background:${user.color}">
            <span class="remote-cursor-name">${escapeHtml(user.name)}</span>
            <span class="remote-cursor-action"></span>
          </div>
        `;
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

      let badgeEl = $(`#focus-badge-${CSS.escape(id)}`);
      if (activeLiveId) {
        const target = $(`[data-live-id="${CSS.escape(activeLiveId)}"]`);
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
          } else if (badgeEl) {
            badgeEl.remove();
          }
        }
      } else if (badgeEl) {
        badgeEl.remove();
      }
    }
  }
}

// ============================================================================
// 7. Bootstrap Application
// ============================================================================
function bootstrap() {
  syncApkDownloadLinks();
  syncDonateLinks();
  initPagePhotoFallback();
  initSakuraPetals();

  initBackgroundSong();

  const liveCursors = new ScrollAwareLiveCursorsEngine();
  liveCursors.init();

  initContinuousThemeCycle((theme) => {
    liveCursors.updateLiveLineFromTheme(theme);
  });
}

if (document.readyState === 'loading') {
  document.addEventListener('DOMContentLoaded', bootstrap);
} else {
  bootstrap();
}
