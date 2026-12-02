(function () {
  function apply() {
    var light = false;
    try {
      if (window.MiniTheme && window.MiniTheme.mode() === 1) {
        light = true;
      }
    } catch (e) {}
    var root = document.documentElement;
    if (!root) return;
    var mode = light ? 'light' : 'dark';
    root.setAttribute('data-theme', mode);
    root.style.colorScheme = mode;
    if (document.body) {
      document.body.setAttribute('data-theme', mode);
    }
    document.dispatchEvent(new CustomEvent('minithemechange', {
      detail: { mode: mode }
    }));
  }

  window.applyMiniTheme = apply;
  apply();
  if (document.readyState === 'loading') {
    document.addEventListener('DOMContentLoaded', apply);
  }
  window.addEventListener('load', apply);
})();
