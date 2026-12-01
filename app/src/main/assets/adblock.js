(function () {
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
        || host === 'youtu.be' || /(^|\.)youtu\.be$/.test(host)
        || /(^|\.)youtube\.com$/.test(host)
        || /(^|\.)youtube-nocookie\.com$/.test(host)
        || /(^|\.)google\.[a-z.]+$/.test(host)
        || /(^|\.)googleusercontent\.com$/.test(host)
        || /(^|\.)gstatic\.com$/.test(host)) return;
  } catch (e) {}
  var css = "ins.adsbygoogle,[data-ad-slot],[data-ad-client],[data-ad-format],[id^=\"google_ads\"],[id^=\"div-gpt-ad\"],[id^=\"dfp-ad\"],[id^=\"aswift\"],[id^=\"ad-slot\"],[id^=\"ad_unit\"],[id^=\"ad-banner\"],[id^=\"ad-container\"],[class^=\"ad-slot\"],[class^=\"ad_unit\"],[class^=\"ad-banner\"],[class^=\"ad-container\"],[class*=\" ad-slot\"],[class*=\" ad_unit\"],[class*=\"-ad-slot\"],[class*=\"-ad-unit\"],[id*=\"taboola\"],[class*=\"taboola\"],[id*=\"outbrain\"],[class*=\"outbrain\"],iframe[src*=\"doubleclick.net\"],iframe[src*=\"googlesyndication.com\"],iframe[src*=\"googleadservices.com\"],iframe[src*=\"adservice.google.\"],iframe[src*=\"amazon-adsystem.com\"],iframe[src*=\"taboola.com\"],iframe[src*=\"outbrain.com\"],iframe[src*=\"criteo.com\"],iframe[src*=\"criteo.net\"],iframe[src*=\"adnxs.com\"],iframe[src*=\"rubiconproject.com\"],iframe[src*=\"pubmatic.com\"],iframe[src*=\"openx.net\"]{display:none!important}\n#AdSense1,#AdSense2,#AdSense3,#AdServer,#AdZone1,#AdZone2,#Adbanner,#Adlabel,#AdsenseBottom,#AdsenseTop,#AdvertMid1,#AdvertMid2,#AdvertMpu,#AdvertPanel,#AdvertText,#Advertisements,#Advertorial,#SponsoredAd,#SponsoredAds,#SponsorsAds,#adBanner1,#adBannerTable,#adBannerTop,#adBlock01,#adBlockBanner,#adBlocks,#adChoices,#adChoicesIcon,#adChoicesLogo,#adContainer,#adContainer_1,#adContainer_2,#adContainer_3,#adLabel,#adSenseBox,#adSenseModule,#adSlot-dmpu,#adSlot-leader,#adSlot1,#adSlot2,#adSlot3,#adSlot4,#adSpace,#adSpaceBottom,#adSpaceHeight,#adSpacer,#adUnit,#adWrapper,#adWrapperSky,#adblock-big,#adblock-small,#adchoicesBtn,#adcontainer,#adcontainer_ad_content_top,#adlabel,#adlabelFooter,#adsense-2,#adsense-area,#adsense-link,#adsense-links,#adsense-post,#adsense-right,#adsense-tag,#adsense-text,#adsense-top,#adsense-wrap,#adsenseArea,#adsenseHeader,#adsenseLeft,#adsenseWrap,#adsense_block,#adsense_bottom_ad,#adsense_box,#adsense_box2,#adsense_image,#adsense_top,#adslot_1,#adslot_2,#adslot_left,#adslot_rect,#adslot_top,#adspace-1,#adspace-2,#adspace-728,#adspace-one,#adspace-top,#adspaceBox,#adspaceRow,#adspace_top,#adspot,#adspot-bottom,#adspot-top,#adunit,#adunit_video,#advert-1,#advert-120,#advert-2,#advert-ahead,#advert-banner,#advert-banner-container,#advert-block,#advert-boomer,#advert-box,#advert-column,#advert-footer,#advert-header,#advert-island,#advert-left,#advert-mpu,#advert-right,#advert-sky,#advert-text,#advert-top,#advertBanner,#advertBox,#advertColumn,#advertDB,#advertOverlay,#advertRight,#advertSection,#advertTop,#advertTower,#advertWrapper,#advert_1,#advert_banner,#advert_box,#advert_header,#advert_mid,#advert_mpu,#advert_right1,#advert_sky,#advert_top,#advertisementTop,#advertorial,#adverts,#adverts_base,#adverts_right,#adwrapper,#adzone,#adzone-right,#adzone-top,#adzone_wall,#mobile-ads-ad,#outbrain,#outbrain-id,#prerollAd,#preroll_ads,#sponsor-links,#sponsorAd,#sponsorAd1,#sponsorAd2,#sponsorAdDiv,#sponsorBar,#sponsorBorder,#sponsorFooter,#sponsorLinks,#sponsorSpot,#sponsorTab,#sponsorText,#sponsor_ad,#sponsor_ads,#sponsor_bar,#sponsor_box,#sponsor_deals,#sponsor_div,#sponsor_link,#sponsor_no,#sponsor_posts,#sponsor_right,#sponsored-ads,#sponsoredAd,#sponsoredBox1,#sponsoredBox2,#sponsoredHoz,#sponsoredList,#sponsoredTop,#sponsored_ads,#sponsored_native_ad,#sponsors-home,#sponsorsBox,#taboola,#taboola-ad,#taboola-below,#taboola-div,#taboola_side,.ADServer,.AdContainer,.AdPlaceHolder,.AdPlaceholder,.AdSense,.AdSenseLeft,.AdSlot,.AdSpace,.AdUnit,.Adsense,.AdsenseBox,.Advert-label,.AdvertWrapper,.OUTBRAIN,.Outbrain,.SponsorHeader,.SponsorIsland,.SponsorLink,.adBlockSpot,.adContainer1,.adLabel,.adLabelLine,.adLabels,.adOverlay,.adPlaceholder,.adSense,.adServer,.adSlot,.adSlotCnt,.adSpace,.adSpacer,.adSpot,.adSpot-mrec,.adSpotBlock,.adSpotIsland,.adUnit,.adUnitHorz,.adUnitVert,.adVertical,.adWrapper,.adWrapper1,.adZone,.adZoneRight,.adblock-main,.adblock-top,.adblock-wide,.adchoices,.adlabel-horz,.adlabel-vert,.adplaceholder,.adsense-250,.adsense-336,.adsense-468,.adsense-ad-results,.adsense-ads,.adsense-area,.adsense-box,.adsense-code,.adsense-div,.adsense-left,.adsense-post,.adsense-slot,.adsense-top,.adsense-unit,.adsenseAds,.adsenseBlock,.adsenseList,.adsenseRow,.adsenseSky,.adsense_200,.adsense_ad,.adsense_block,.adsense_menu,.adsense_mpu,.adsense_top,.adsense_top_ad,.adsense_unit,.adserverBox,.adslot,.adslot-area,.adslot-mpu,.adslotMid,.adslot_1,.adslot_1m,.adslot_2,.adslot_2m,.adslot_3,.adslot_300,.adslot_3d,.adslot_3m,.adslot_4,.adslot_728,.adslot_popup,.adslot_side1,.adspace,.adspace-MR,.adspace-lb,.adspace-lr,.adspace-mpu,.adspace-mtb,.adspace-top,.adspace_2,.adspace_top,.adspot,.adspot-desk,.adspot-title,.adunit,.adunit-lazy,.adunit-purch,.adunit-side,.adunit-title,.adunit-top,.adunit-wrap,.advert-100,.advert-300,.advert-728,.advert-bar,.advert-block,.advert-box,.advert-btm,.advert-card,.advert-col,.advert-dfp,.advert-gold,.advert-group,.advert-head,.advert-image,.advert-info,.advert-inner,.advert-label,.advert-mini,.advert-mpu,.advert-mrec,.advert-note,.advert-pane,.advert-panel,.advert-right,.advert-row,.advert-sky,.advert-stub,.advert-text,.advert-three,.advert-title,.advert-top,.advert-txt,.advert-unit,.advert-wide,.advert-wrap,.advert-wrap1,.advert-wrap2,.advertBanner,.advertBar,.advertBlock,.advertBottom,.advertBox,.advertColumn,.advertCont,.advertHeader,.advertLink,.advertLink1,.advertMPU,.advertMiddle,.advertMpu,.advertRight,.advertSign,.advertSlider,.advertSlot,.advertText,.advert_336,.advert__mpu,.advert_area,.advert_block,.advert_box,.advert_cont,.advert_div,.advert_foot,.advert_img,.advert_label,.advert_line,.advert_list,.advert_main,.advert_mpu,.advert_nav,.advert_note,.advert_pos,.advert_small,.advert_span,.advert_text,.advert_title,.advert_top,.advert_txt,.advertise_ads,.advertorial,.adverts,.adverts-125,.adverts_RHS,.adverts_footer_advert,.adverts_header_advert,.adverts_side_advert,.adzone,.artnet-ads-ad,.c-sidebar-ad-stream__ad,.components-Ad-___Ad__ad,.mm-ads-adhesive-ad,.outbrain,.outbrain-ad-slot,.outbrain-ad-units,.outbrain-ads,.outbrain-bg,.sponsor-ads,.sponsor-area,.sponsor-box,.sponsor-btns,.sponsor-left,.sponsor-link,.sponsor-post,.sponsor-spot,.sponsor-text,.sponsor-wrap,.sponsorAd,.sponsorArea,.sponsorBlock,.sponsorBox,.sponsorLabel,.sponsorLink,.sponsorLinks,.sponsorPanel,.sponsorPost,.sponsorStrip,.sponsorText,.sponsorTitle,.sponsorTxt,.sponsor_ad,.sponsor_ad1,.sponsor_ad2,.sponsor_ad_area,.sponsor_ad_section,.sponsor_area,.sponsor_bar,.sponsor_div,.sponsor_line,.sponsor_post,.sponsored-ad,.sponsored-ad-container,.sponsored-ad-label,.sponsored-ads,.sponsored-display-ad,.sponsoredAd,.sponsoredAds,.sponsoredBar,.sponsoredBox,.sponsoredTop,.sponsored_ad,.sponsored_ads,.sponsored_by,.sponsored_ss,.sponsors-box,.sponsorship_ad,.taboola,.taboola-ad,.taboola-item,.taboolaDiv,.taboola_blk,.taboola_body_ad,.taboola_lhs{display:none!important}\n";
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
