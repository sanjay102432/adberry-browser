(function () {
  'use strict';
  if (window.__mtYt) return;
  window.__mtYt = true;

  // ---------------------------------------------------------------- pruning
  // Only top-level player ad keys are removed. The old script also patched
  // JSON.stringify, setTimeout, fetch/XHR bodies and walked whole feed trees,
  // which made starting a video wait on re-serialisation and broke some player
  // requests. Deep walking is intentionally gone.
  function stripAds(value) {
    if (!value || typeof value !== 'object') return value;
    try { delete value.adPlacements; } catch (e) { value.adPlacements = null; }
    try { delete value.adSlots; } catch (e) { value.adSlots = null; }
    try { delete value.playerAds; } catch (e) { value.playerAds = null; }
    return value;
  }

  function hasAdKey(text) {
    return typeof text === 'string' && text.length > 40 && (
      text.indexOf('"adPlacements"') >= 0 ||
      text.indexOf('"playerAds"') >= 0 ||
      text.indexOf('"adSlots"') >= 0
    );
  }

  // set-constant: strip player ad keys as soon as inline data is assigned.
  try {
    var storedPlayerResponse;
    Object.defineProperty(window, 'ytInitialPlayerResponse', {
      configurable: true,
      get: function () { return storedPlayerResponse; },
      set: function (value) {
        storedPlayerResponse = stripAds(value);
      }
    });
  } catch (e) {}

  // Fast string test before parsing; only the top level is touched.
  var nativeParse = JSON.parse;
  JSON.parse = function (text, reviver) {
    var result = nativeParse.call(this, text, reviver);
    try {
      if (hasAdKey(text)) {
        stripAds(result);
        if (result && result.playerResponse) stripAds(result.playerResponse);
      }
    } catch (e) {}
    return result;
  };

  // set-constant google_ad_status = 1
  try {
    Object.defineProperty(window, 'google_ad_status', {
      configurable: true,
      get: function () { return 1; },
      set: function () {}
    });
  } catch (e) {}

  // Player API .json(): prune in the same tick, no body re-serialisation.
  var nativeResponseJson = window.Response && Response.prototype.json;
  if (typeof nativeResponseJson === 'function') {
    try {
      Object.defineProperty(Response.prototype, 'json', {
        configurable: true,
        writable: true,
        value: function () {
          return nativeResponseJson.call(this).then(function (data) {
            try {
              stripAds(data);
              if (data && data.playerResponse) stripAds(data.playerResponse);
            } catch (e) {}
            return data;
          });
        }
      });
    } catch (e) {}
  }

  // --------------------------------------------------------------- constants
  var lockedFlags = null;
  function constants() {
    try {
      var flags = window.ytcfg && window.ytcfg.data_
        && window.ytcfg.data_.EXPERIMENT_FLAGS;
      if (!flags || flags === lockedFlags) return;
      try {
        Object.defineProperty(flags, 'web_streaming_watch', {
          configurable: true,
          get: function () { return false; },
          set: function () {}
        });
        lockedFlags = flags;
      } catch (e) {
        flags.web_streaming_watch = false;
      }
    } catch (e) {}
  }
  constants();
  window.addEventListener('yt-navigate-finish', constants);
  window.addEventListener('yt-page-data-updated', constants);
  setTimeout(constants, 0);
  setTimeout(constants, 1000);

  // ------------------------------------------------------------------- CSS
  function addCss(text) {
    try {
      var style = document.createElement('style');
      style.textContent = text;
      (document.head || document.documentElement).appendChild(style);
    } catch (e) {}
  }

  // No :has() rules: they forced expensive style recalculation on every feed
  // update and were a large part of the slow "tap a video" feeling.
  addCss(
    '#player-ads,.ytp-ad-module,.ytp-ad-overlay-slot,.ytp-ad-overlay-container,' +
    '.ytp-ad-image-overlay,.ytp-ad-text-overlay,.ytp-ad-progress-list,' +
    '.ytp-ad-player-overlay,.ytp-ad-player-overlay-layout,' +
    '.ytp-ad-player-overlay-layout__ad-info-container,' +
    '.ytp-ad-player-overlay-layout__skip-or-preview-container,' +
    '.ytp-ad-persistent-progress-bar-container,.ytp-ad-badge,' +
    '.ytp-skip-ad-button,.ytp-suggested-action>.ytp-suggested-action-badge,' +
    'ytd-ad-slot-renderer,ytd-display-ad-renderer,ytd-promoted-sparkles-web-renderer,' +
    'ytd-companion-slot-renderer,ytd-in-feed-ad-layout-renderer,ytd-banner-promo-renderer,' +
    'ytm-promoted-sparkles-web-renderer,ytm-companion-slot,ytm-promoted-video-renderer,' +
    'ytm-mealbar-promo-renderer,ytd-mealbar-promo-renderer,ytd-statement-banner-renderer,' +
    'ytd-enforcement-message-view-model,ytd-popup-container,' +
    '#masthead-ad,#offer-module,#sticker-layer,#promotion-shelf,' +
    '#description-inner>ytd-merch-shelf-renderer>#main.ytd-merch-shelf-renderer,' +
    '.ytd-watch-flexy>ytd-merch-shelf-renderer>#main.ytd-merch-shelf-renderer,' +
    '.ytd-watch-flexy>.ytd-watch-next-secondary-results-renderer>' +
    'ytd-ad-slot-renderer.ytd-watch-next-secondary-results-renderer,' +
    '.ytd-two-column-browse-results-renderer>ytd-rich-grid-renderer>' +
    '#masthead-ad.ytd-rich-grid-renderer,' +
    '.ytd-section-list-renderer>.ytd-item-section-renderer>' +
    'ytd-search-pyv-renderer.ytd-item-section-renderer,' +
    '.ytReelMetapanelViewModelHost>.ytReelMetapanelViewModelMetapanelItem>' +
    '.ytShortsSuggestedActionViewModelStaticHost,' +
    '.yt-badge-shape--ad,ad-badge-view-model' +
    '{display:none!important}'
  );

  // --------------------------------------- skip buttons / anti-adblock wall
  // Click only controls that are actually visible. Never seek or change
  // playbackRate: a misdetected ad would fast-forward the real video.
  setInterval(function () {
    try {
      var selectors = [
        '.ytp-ad-skip-button',
        '.ytp-ad-skip-button-modern',
        '.ytp-skip-ad-button',
        '.ytp-ad-overlay-close-button',
        '#dismiss-button'
      ];
      for (var i = 0; i < selectors.length; i++) {
        var el = document.querySelector(selectors[i]);
        if (el && el.getClientRects().length) el.click();
      }
    } catch (e) {}
  }, 1000);
})();
