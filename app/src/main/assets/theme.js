(function () {
  function apply() {
    var t = window.MiniTheme;
    if (!t) return;
    var mode = 0;
    try { mode = t.mode(); } catch (e) { return; }
    var body = document.body;
    if (!body) return;
    if (mode === 1) {
      body.style.background = '#000';
    } else if (mode >= 2 && mode <= 5) {
      body.style.background =
        'linear-gradient(135deg,' + t.start() + ',' + t.end() + ')';
    } else if (mode === 6) {
      var image = '';
      try { image = t.image(); } catch (e) {}
      body.style.background = image
        ? 'linear-gradient(rgba(8,10,14,.62),rgba(8,10,14,.84)),url("'
          + image + '") center/cover no-repeat'
        : '';
    } else {
      body.style.background = '';
    }
  }
  window.applyMiniTheme = apply;
  apply();
})();
