/* Discord Fast — allègement du rendu via JS */

(() => {
  "use strict";

  let pausedOffscreen = true;

  chrome.storage.sync.get({ pausedOffscreen: true }, (s) => {
    pausedOffscreen = s.pausedOffscreen !== false;
  });

  chrome.storage.onChanged.addListener((changes) => {
    if (changes.pausedOffscreen) pausedOffscreen = changes.pausedOffscreen.newValue !== false;
  });

  /* Les vidéos (GIFs, clips, sons épinglés) consomment décodeur + GPU même hors écran.
     On les met en pause dès qu'elles sortent du viewport. */
  const visible = new WeakMap();

  const io = new IntersectionObserver(
    (entries) => {
      for (const e of entries) {
        const v = e.target;
        visible.set(v, e.isIntersecting);
        if (!e.isIntersecting && pausedOffscreen && !v.paused) v.pause();
      }
    },
    { rootMargin: "200px" }
  );

  const watchVideo = (v) => {
    if (v.dataset.dfWatched) return;
    v.dataset.dfWatched = "1";
    v.preload = "metadata";
    io.observe(v);
  };

  const scan = (root) => {
    root.querySelectorAll?.("video").forEach(watchVideo);
  };

  new MutationObserver((muts) => {
    for (const m of muts) {
      for (const n of m.addedNodes) {
        if (n.nodeType !== 1) continue;
        if (n.tagName === "VIDEO") watchVideo(n);
        else scan(n);
      }
    }
  }).observe(document.documentElement, { childList: true, subtree: true });

  document.addEventListener("play", (e) => {
    const v = e.target;
    if (v.tagName === "VIDEO" && pausedOffscreen && visible.get(v) === false) v.pause();
  }, true);

  if (document.readyState === "loading") {
    document.addEventListener("DOMContentLoaded", () => scan(document));
  } else {
    scan(document);
  }
})();
