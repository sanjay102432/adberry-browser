#!/usr/bin/env python3
"""Generate app/src/main/assets/adblock.js from cosmetic selectors.

Usage: python gen_adblock_js.py <cosmetic_selectors.txt> <out.js>
"""
import json
import sys

# Attribute and frame rules that generic class/id extraction cannot express.
CURATED = (
    "ins.adsbygoogle,"
    "[data-ad-slot],[data-ad-client],[data-ad-format],"
    '[id^="google_ads"],[id^="div-gpt-ad"],[id^="dfp-ad"],[id^="aswift"],'
    '[id^="ad-slot"],[id^="ad_unit"],[id^="ad-banner"],[id^="ad-container"],'
    '[class^="ad-slot"],[class^="ad_unit"],[class^="ad-banner"],'
    '[class^="ad-container"],[class*=" ad-slot"],[class*=" ad_unit"],'
    '[class*="-ad-slot"],[class*="-ad-unit"],'
    '[id*="taboola"],[class*="taboola"],'
    '[id*="outbrain"],[class*="outbrain"],'
    'iframe[src*="doubleclick.net"],iframe[src*="googlesyndication.com"],'
    'iframe[src*="googleadservices.com"],iframe[src*="adservice.google."],'
    'iframe[src*="amazon-adsystem.com"],iframe[src*="taboola.com"],'
    'iframe[src*="outbrain.com"],iframe[src*="criteo.com"],'
    'iframe[src*="criteo.net"],iframe[src*="adnxs.com"],'
    'iframe[src*="rubiconproject.com"],iframe[src*="pubmatic.com"],'
    'iframe[src*="openx.net"]'
)

TEMPLATE = """(function () {
  var enabled = true;
  try {
    if (window.MiniAdblock) enabled = window.MiniAdblock.enabled();
  } catch (e) {}
  if (!enabled) return;
  // Cosmetic rules only matter for the page itself; skip sub-frames so ad
  // iframes do not pay for parsing and style recalculation.
  try { if (window.top !== window) return; } catch (e) {}
  // YouTube and Google pages are handled by their own scripts and by the
  // network filter. Injecting hundreds of cosmetic rules there only costs
  // style-recalculation time.
  try {
    var host = (location.hostname || '').toLowerCase();
    if (!host || host === 'appassets.androidplatform.net'
        || host === 'youtu.be' || /(^|\\.)youtu\\.be$/.test(host)
        || /(^|\\.)youtube\\.com$/.test(host)
        || /(^|\\.)youtube-nocookie\\.com$/.test(host)
        || /(^|\\.)google\\.[a-z.]+$/.test(host)
        || /(^|\\.)googleusercontent\\.com$/.test(host)
        || /(^|\\.)gstatic\\.com$/.test(host)) return;
  } catch (e) {}
  var css = %s;
  function install() {
    if (document.__adberryCss) return true;
    try {
      if (window.CSSStyleSheet && "adoptedStyleSheets" in document) {
        var sheet = new CSSStyleSheet();
        sheet.replaceSync(css);
        document.adoptedStyleSheets = document.adoptedStyleSheets.concat([sheet]);
        document.__adberryCss = true;
        return true;
      }
    } catch (e) {}
    if (!document.documentElement) return false;
    var style = document.getElementById("__adberry_css");
    if (style) {
      document.__adberryCss = true;
      return true;
    }
    style = document.createElement("style");
    style.id = "__adberry_css";
    style.textContent = css;
    (document.head || document.documentElement).appendChild(style);
    document.__adberryCss = true;
    return true;
  }
  if (!install()) {
    var observer = new MutationObserver(function () {
      if (install()) observer.disconnect();
    });
    observer.observe(document, { childList: true, subtree: true });
  }
})();
"""


def main():
    if len(sys.argv) != 3:
        print(__doc__)
        return 1
    with open(sys.argv[1], "r", encoding="utf-8") as fh:
        selectors = [line.strip() for line in fh if line.strip()]
    css = CURATED + "{display:none!important}\n"
    if selectors:
        css += ",".join(selectors) + "{display:none!important}\n"
    js = TEMPLATE % json.dumps(css)
    with open(sys.argv[2], "w", encoding="utf-8", newline="\n") as out:
        out.write(js)
    print("selectors=%d css=%d bytes js=%d bytes"
          % (len(selectors), len(css), len(js)))
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
