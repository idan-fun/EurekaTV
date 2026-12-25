const SCENES = {
  interstellar: {
    appTag: 'Plex · Vision + Metadata',
    title: 'Interstellar (2014)',
    meta: '01:14:22 · Gargantua Approach',
    scrubber: '52%',
    source: 'VISION + META',
    appName: 'Plex',
    insights: [
      {
        category: 'SCIENCE FACT',
        headline: 'Real Astrophysics Rendered Gargantua',
        body: 'Physicist Kip Thorne supplied Einstein field equations to the VFX team; rendering the black hole revealed light-bending visuals that yielded two published scientific papers.'
      },
      {
        category: 'BEHIND THE SCENES',
        headline: '500 Acres of Real Corn in Alberta',
        body: 'Instead of using CGI for Cooper’s farm, Christopher Nolan had production plant 500 acres of actual corn—and sold the harvest afterward at a profit.'
      },
      {
        category: 'EASTER EGG',
        headline: 'Miller’s Planet Ticking Clock',
        body: 'Listen closely to Hans Zimmer’s score on the water planet: each loud tick arrives every 1.25 seconds, marking one entire day passing back on Earth.'
      }
    ]
  },
  dune: {
    appTag: 'Netflix · DRM Metadata Mode',
    title: 'Dune: Part Two (2024)',
    meta: '01:36:10 · Giedi Prime Arena',
    scrubber: '61%',
    source: 'METADATA',
    appName: 'Netflix',
    insights: [
      {
        category: 'BEHIND THE SCENES',
        headline: 'Filmed With Real Infrared Cameras',
        body: 'The monochrome Giedi Prime arena wasn’t just desaturated in post—cinematographer Greig Fraser shot it with custom infrared-modified lenses under direct desert sunlight.'
      },
      {
        category: 'CAST TRIVIA',
        headline: '44 Days Riding the Sandworm Rig',
        body: 'Filming Paul’s sandworm sequence took 44 days on a rotating mechanical rig in Abu Dhabi with industrial fans blasting real sand across the set.'
      }
    ]
  },
  spirited: {
    appTag: 'Max · DRM Metadata Mode',
    title: 'Spirited Away (2001)',
    meta: '00:42:18 · The Spirit Bathhouse',
    scrubber: '34%',
    source: 'METADATA',
    appName: 'Max',
    insights: [
      {
        category: 'BEHIND THE SCENES',
        headline: 'Animated Without a Finished Script',
        body: 'Hayao Miyazaki began animation before the screenplay was complete, drawing storyboards as production rolled so the story evolved organically around Chihiro.'
      },
      {
        category: 'FILMING LOCATION',
        headline: 'Inspired by a 1894 Wooden Bathhouse',
        body: 'The glowing spirit bathhouse draws heavily from Dogo Onsen Honkan in Ehime, Japan—a historic wooden hot spring that still welcomes visitors today.'
      }
    ]
  },
  planet: {
    appTag: 'YouTube · Vision + Metadata',
    title: 'Planet Earth III — Coasts',
    meta: '00:18:45 · BBC Earth 4K',
    scrubber: '31%',
    source: 'VISION + META',
    appName: 'YouTube',
    insights: [
      {
        category: 'BEHIND THE SCENES',
        headline: '1,904 Days in the Field',
        body: 'Filming spanned 43 countries across six continents using thermal and stabilized low-light cameras to record nocturnal behavior without artificial lights.'
      },
      {
        category: 'FILMING LOCATION',
        headline: 'Deep-Sea Octopus Nursery',
        body: 'Footage of thousands of brooding pearl octopuses was captured two miles underwater near Monterey Canyon using remotely operated research submersibles.'
      }
    ]
  },
  kurzgesagt: {
    appTag: 'YouTube · Vision + Metadata',
    title: 'The Largest Black Hole in the Universe',
    meta: '00:06:12 · Kurzgesagt – In a Nutshell',
    scrubber: '58%',
    source: 'VISION + META',
    appName: 'YouTube',
    insights: [
      {
        category: 'FUN FACT',
        headline: '1,200 Hours Per 10-Minute Episode',
        body: 'Each Kurzgesagt video averages roughly 1,200 hours of research, astrophysicist script review, custom vector animation, and original soundtrack production.'
      },
      {
        category: 'SCIENCE FACT',
        headline: 'TON 618 Dwarfs Our Solar System',
        body: 'Ultramassive black hole TON 618 holds roughly 66 billion solar masses—its event horizon could fit more than 40 entire solar systems side by side.'
      }
    ]
  }
};

const SCENE_ORDER = Object.keys(SCENES);
let currentSceneKey = 'interstellar';
const insightIndexByScene = Object.fromEntries(SCENE_ORDER.map((k) => [k, 0]));
let autoTimer = null;

const screenEl = document.getElementById('tv-screen');
const appTagEl = document.getElementById('tv-app-tag');
const showTitleEl = document.getElementById('tv-show-title');
const showMetaEl = document.getElementById('tv-show-meta');
const scrubberFillEl = document.getElementById('tv-scrubber-fill');

const overlayEl = document.getElementById('eureka-overlay');
const categoryEl = document.getElementById('overlay-category');
const sourceEl = document.getElementById('overlay-source');
const titleEl = document.getElementById('overlay-title');
const headlineEl = document.getElementById('overlay-headline');
const bodyEl = document.getElementById('overlay-body');
const timerFillEl = document.getElementById('overlay-timer-fill');
const autoCycleBtn = document.getElementById('auto-cycle-btn');

function restartCountdown() {
  timerFillEl.classList.remove('is-counting');
  void timerFillEl.offsetWidth;
  timerFillEl.classList.add('is-counting');
}

function renderScene(sceneKey, advanceInsight = false) {
  const scene = SCENES[sceneKey];
  if (!scene) return;

  currentSceneKey = sceneKey;
  if (advanceInsight) {
    insightIndexByScene[sceneKey] =
      (insightIndexByScene[sceneKey] + 1) % scene.insights.length;
  }

  const insight = scene.insights[insightIndexByScene[sceneKey]];

  screenEl.dataset.scene = sceneKey;
  appTagEl.textContent = scene.appTag;
  showTitleEl.textContent = scene.title;
  showMetaEl.textContent = scene.meta;
  scrubberFillEl.style.inlineSize = scene.scrubber;

  document.querySelectorAll('[data-scene-btn]').forEach((btn) => {
    btn.classList.toggle('is-active', btn.dataset.sceneBtn === sceneKey);
  });

  overlayEl.classList.add('is-refreshing');
  window.setTimeout(() => {
    categoryEl.textContent = insight.category;
    sourceEl.textContent = scene.source;
    titleEl.textContent = `${scene.title} · ${scene.appName}`;
    headlineEl.textContent = insight.headline;
    bodyEl.textContent = insight.body;
    overlayEl.classList.remove('is-refreshing');
    restartCountdown();
  }, 140);
}

document.getElementById('scene-selector')?.addEventListener('click', (event) => {
  const button = event.target.closest('[data-scene-btn]');
  if (!button) return;
  renderScene(button.dataset.sceneBtn, false);
});

document.getElementById('corner-selector')?.addEventListener('click', (event) => {
  const button = event.target.closest('[data-corner-btn]');
  if (!button) return;
  const corner = button.dataset.cornerBtn;
  overlayEl.dataset.corner = corner;
  document.querySelectorAll('[data-corner-btn]').forEach((btn) => {
    btn.classList.toggle('is-active', btn.dataset.cornerBtn === corner);
  });
});

document.getElementById('remote-trigger-btn')?.addEventListener('click', () => {
  renderScene(currentSceneKey, true);
});

function setAutoCycle(running) {
  if (autoTimer) {
    window.clearInterval(autoTimer);
    autoTimer = null;
  }
  if (running) {
    autoCycleBtn.textContent = 'Pause Periodic Demo';
    autoTimer = window.setInterval(() => {
      const nextIdx = (SCENE_ORDER.indexOf(currentSceneKey) + 1) % SCENE_ORDER.length;
      renderScene(SCENE_ORDER[nextIdx], false);
    }, 8000);
  } else {
    autoCycleBtn.textContent = 'Play Periodic Demo';
  }
}

autoCycleBtn?.addEventListener('click', () => {
  setAutoCycle(autoTimer === null);
});

restartCountdown();

// Copy buttons using Invoker Commands with progressive fallback + accessible live status
const copyTimers = new WeakMap();
let lastAnnouncement = '';

function reportCopy(button, ok) {
  const tip = button.nextElementSibling;
  clearTimeout(copyTimers.get(button));
  button.removeAttribute('data-copied');
  button.removeAttribute('data-failed');

  let message = ok ? 'Copied' : 'Copy failed';
  if (message === lastAnnouncement) message += '\u00A0';
  lastAnnouncement = message;

  if (tip) tip.textContent = '';
  void button.offsetWidth;
  button.setAttribute(ok ? 'data-copied' : 'data-failed', '');
  const label = button.querySelector('.copy-label');
  if (label) label.textContent = ok ? 'Copied' : 'Failed';

  requestAnimationFrame(() => {
    if (tip) tip.textContent = message;
  });

  copyTimers.set(
    button,
    window.setTimeout(() => {
      button.removeAttribute('data-copied');
      button.removeAttribute('data-failed');
      if (label) label.textContent = 'Copy';
      if (tip) tip.textContent = '';
    }, 2000)
  );
}

async function copyTarget(button, target) {
  const text = target.innerText.trim();
  if (!text) return;
  try {
    await navigator.clipboard.writeText(text);
    reportCopy(button, true);
  } catch {
    reportCopy(button, false);
  }
}

if ('CommandEvent' in window) {
  document.addEventListener(
    'command',
    (event) => {
      if (event.command === '--copy') {
        copyTarget(event.source, event.target);
      }
    },
    true
  );
} else {
  document.addEventListener('click', (event) => {
    if (event.defaultPrevented) return;
    const button = event.target.closest('button[command="--copy"]');
    if (!button) return;
    const target = document.getElementById(button.getAttribute('commandfor'));
    if (target) copyTarget(button, target);
  });
}
