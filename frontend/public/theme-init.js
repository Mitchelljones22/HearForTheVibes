// Runs before the page draws, so a dark-mode user never sees a white flash on load.
// Must match the storage key and rules in src/theme/theme.ts.
(function () {
  var stored = null;
  try { stored = localStorage.getItem('theme'); } catch (e) { /* storage blocked: follow the device */ }
  var dark = stored === 'dark' ||
    (stored !== 'light' && window.matchMedia('(prefers-color-scheme: dark)').matches);
  document.documentElement.classList.toggle('dark', dark);
})();
