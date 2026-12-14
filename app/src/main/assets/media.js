(function () {
  if (window.__adberryMediaDetector) return;
  window.__adberryMediaDetector = true;

  var reported = {};

  function send(src, poster) {
    try {
      if (!window.MiniMedia || typeof window.MiniMedia.detect !== 'function') return;
      var key = location.href + '|' + (src || '') + '|' + (poster || '');
      if (reported[key]) return;
      reported[key] = true;
      window.MiniMedia.detect(location.href, src || '', poster || '');
    } catch (e) {}
  }

  function inspect(video) {
    try {
      var src = video.currentSrc || video.src || '';
      var poster = video.poster || '';
      var source = video.querySelector && video.querySelector('source');
      if (!src && source) src = source.src || '';
      var ready = (video.readyState && video.readyState > 0)
        || (video.duration && video.duration > 0)
        || !!src;
      if (!ready) return;
      if (video.__adberryHooked) return;
      video.__adberryHooked = true;
      video.addEventListener('loadedmetadata', function () { send(this.currentSrc || this.src, this.poster); });
      video.addEventListener('play', function () { send(this.currentSrc || this.src, this.poster); });
      send(src, poster);
    } catch (e) {}
  }

  function scan() {
    try {
      var videos = document.querySelectorAll('video');
      for (var i = 0; i < videos.length; i++) inspect(videos[i]);
      var meta = document.querySelector('meta[property="og:video"], meta[property="og:video:url"], meta[name="twitter:player:stream"]');
      if (meta) send(meta.getAttribute('content') || '', '');
    } catch (e) {}
  }

  scan();
  try {
    var observer = new MutationObserver(function () { scan(); });
    observer.observe(document.documentElement, { childList: true, subtree: true });
  } catch (e) {}
  document.addEventListener('click', function () { setTimeout(scan, 900); }, true);
  document.addEventListener('loadedmetadata', function () { scan(); }, true);
  setInterval(scan, 5000);
})();
