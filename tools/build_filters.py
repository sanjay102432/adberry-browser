#!/usr/bin/env python3
"""Build a host blocklist and cosmetic CSS from Adblock-style filter lists.

Usage:
    python build_filters.py <out-dir> <filter.txt> [<filter.txt> ...]

Writes:
    <out-dir>/blocked_hosts.txt        hosts-file format (0.0.0.0 domain)
    <out-dir>/cosmetic_selectors.txt   one generic CSS selector per line
    <out-dir>/stats.txt                summary counts

Only rules that can be expressed safely as host blocks are kept. Rules that
depend on a site context ($domain=), path, popup, CSP, redirect, etc. are
skipped so a domain is never blocked more broadly than the list intended.
"""
import os
import re
import sys
from collections import Counter

VALID_HOST = re.compile(
    r"^[a-z0-9]([a-z0-9-]*[a-z0-9])?(\.[a-z0-9]([a-z0-9-]*[a-z0-9])?)+$")
IP_HOST = re.compile(r"^\d{1,3}(\.\d{1,3}){3}$")
SIMPLE_SELECTOR = re.compile(r"^[.#]([A-Za-z][A-Za-z0-9_-]*)$")

# Allow only these option values; anything else (resource types, $domain=,
# popup, CSP, redirect, first-party constraints) is context-specific and
# blocking the whole host globally would be broader than intended.
SAFE_OPTIONS = {"", "third-party", "3p", "important", "all"}

# These are essential for browsing/streaming and must never be blocked.
WHITELIST = {
    "google.com", "googleapis.com", "gstatic.com", "googleusercontent.com",
    "googlevideo.com", "youtube.com", "youtu.be", "ytimg.com", "ggpht.com",
    "google.co.in", "google.co.uk", "google.de", "google.fr", "google.ca",
    "gvt1.com", "gvt2.com", "gvt3.com", "android.com", "clients6.google.com",
    "jsdelivr.net", "unpkg.com", "jquery.com", "bootstrapcdn.com",
    "fontawesome.com", "recaptcha.net", "hcaptcha.com", "gstatic.cn",
}

# Class/id tokens that unambiguously mean advertising.
AD_TOKENS = {
    "ad", "ads", "adv", "advert", "adverts", "advertising", "advertisement",
    "advertisements", "advertorial", "adsense", "adslot", "adunit",
    "adserver", "adsbygoogle", "adcontainer", "adwrapper", "adblock",
    "adbanner", "adplaceholder", "adchoices", "adzone", "adspace", "adspot",
    "adlabel", "adoverlay", "adinterstitial", "preroll", "dfp", "gpt",
    "taboola", "outbrain", "doubleclick", "sponsor", "sponsors", "sponsored",
    "promoted", "promo",
}
AD_PREFIXES = (
    "advert", "adsense", "adslot", "adunit", "adserver", "adsbygoogle",
    "adcontainer", "adwrapper", "adblock", "adbanner", "adplaceholder",
    "adchoices", "adzone", "adspace", "adspot", "adlabel", "adoverlay",
    "adinterstitial", "preroll", "sponsor", "taboola", "outbrain",
    "doubleclick",
)


def words_of(name):
    parts = re.split(r"[-_]+", name)
    camel = re.findall(r"[A-Z]?[a-z0-9]+|[A-Z]+(?![a-z])", name)
    return [p.lower() for p in parts + camel if p]


def adish(name):
    low = name.lower()
    if low in AD_TOKENS:
        return True
    if any(low.startswith(p) for p in AD_PREFIXES):
        return True
    return any(w in AD_TOKENS for w in words_of(name))


def selector_score(selector, frequency):
    name = selector[1:]
    low = name.lower()
    score = frequency * 5
    if low in AD_TOKENS:
        score += 100
    if any(low.startswith(p) for p in AD_PREFIXES):
        score += 50
    if (low.endswith("-ad") or low.endswith("_ad")
            or low.endswith("-ads") or low.endswith("_ads")):
        score += 40
    if ("-ad-" in low or "_ad_" in low
            or "-ads-" in low or "_ads-" in low):
        score += 30
    if any(w in AD_TOKENS for w in words_of(name)):
        score += 10
    return score


def is_whitelisted(domain):
    parts = domain.split(".")
    for i in range(len(parts)):
        if ".".join(parts[i:]) in WHITELIST:
            return True
    return False


def parse_network(line):
    """Return (kind, host) for ||host^ rules, else None."""
    allow = line.startswith("@@")
    if allow:
        line = line[2:]
    if not line.startswith("||"):
        return None
    body = line[2:]
    if "$" in body:
        hostpart, options = body.split("$", 1)
    else:
        hostpart, options = body, ""
    hostpart = hostpart.strip().rstrip("^|")
    if not hostpart or any(ch in hostpart for ch in "*/?|#"):
        return None
    host = hostpart.lower().strip(".")
    if not VALID_HOST.match(host) or IP_HOST.match(host) or "." not in host:
        return None
    if options:
        opts = [p.strip() for p in options.lower().split(",") if p.strip()]
        for opt in opts:
            if opt not in SAFE_OPTIONS:
                return None
    return ("allow" if allow else "block", host)


def parse_cosmetic(line):
    """Return generic element-hiding selectors from a ## rule."""
    if line.startswith("!") or line.startswith("["):
        return []
    if "#@#" in line or "#?#" in line or "#$#" in line or "#%#" in line:
        return []
    marker = line.find("##")
    if marker < 0:
        return []
    if marker != 0:
        # Domain-specific cosmetic rule; needs per-site handling, skip.
        return []
    selector = line[2:].strip()
    if not selector:
        return []
    out = []
    for part in selector.split(","):
        part = part.strip()
        match = SIMPLE_SELECTOR.match(part)
        if match and adish(match.group(1)):
            out.append(part)
    return out


def main():
    if len(sys.argv) < 3:
        print(__doc__)
        return 1
    outdir = sys.argv[1]
    files = sys.argv[2:]
    os.makedirs(outdir, exist_ok=True)

    blocked = set()
    exceptions = set()
    selectors = Counter()
    stats = []

    for path in files:
        b = a = c = 0
        with open(path, "r", encoding="utf-8", errors="ignore") as fh:
            for raw in fh:
                line = raw.strip()
                if not line or line.startswith("!"):
                    continue
                rule = parse_network(line)
                if rule:
                    kind, host = rule
                    if kind == "block":
                        blocked.add(host)
                        b += 1
                    else:
                        exceptions.add(host)
                        a += 1
                for sel in parse_cosmetic(line):
                    selectors[sel] += 1
                    c += 1
        stats.append((os.path.basename(path), b, a, c))

    # Remove exception domains and everything below them.
    kept = set()
    for host in blocked:
        parts = host.split(".")
        exempt = False
        for i in range(len(parts)):
            if ".".join(parts[i:]) in exceptions:
                exempt = True
                break
        if not exempt and not is_whitelisted(host):
            kept.add(host)

    # Drop hosts covered by a blocked parent; the runtime walks suffixes, so
    # blocking example.com already covers ads.example.com.
    reduced = []
    for host in sorted(kept):
        parts = host.split(".")
        if not any(".".join(parts[i:]) in kept for i in range(1, len(parts))):
            reduced.append(host)

    with open(os.path.join(outdir, "blocked_hosts.txt"), "w",
              encoding="utf-8", newline="\n") as out:
        for host in reduced:
            out.write("0.0.0.0 " + host + "\n")

    allow_hosts = sorted(h for h in exceptions if not is_whitelisted(h))
    with open(os.path.join(outdir, "allow_hosts.txt"), "w",
              encoding="utf-8", newline="\n") as out:
        for host in allow_hosts:
            out.write("0.0.0.0 " + host + "\n")

    ranked = sorted(selectors, key=lambda s: (
        -selector_score(s, selectors[s]), len(s), s))
    chosen = ranked[:450]
    chosen.sort()
    with open(os.path.join(outdir, "cosmetic_selectors.txt"), "w",
              encoding="utf-8", newline="\n") as out:
        for sel in chosen:
            out.write(sel + "\n")

    with open(os.path.join(outdir, "stats.txt"), "w",
              encoding="utf-8", newline="\n") as out:
        for name, b, a, c in stats:
            out.write("%s: %d block, %d allow, %d cosmetic\n" % (name, b, a, c))
        out.write("unique blocked hosts before reduction: %d\n" % len(kept))
        out.write("blocked hosts after parent reduction: %d\n" % len(reduced))
        out.write("unique exceptions: %d\n" % len(exceptions))
        out.write("unique cosmetic selectors: %d (kept %d)\n"
                  % (len(selectors), len(chosen)))

    print("blocked hosts: %d -> %d after parent reduction" % (len(kept), len(reduced)))
    print("exceptions: %d" % len(exceptions))
    print("cosmetic selectors: %d -> kept %d" % (len(selectors), len(chosen)))
    for name, b, a, c in stats:
        print("  %s: %d block, %d allow, %d cosmetic" % (name, b, a, c))
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
