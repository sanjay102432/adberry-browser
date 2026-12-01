#!/usr/bin/env python3
"""Build a compact Bloom filter of blocked hostnames.

Usage: python gen_bloom.py <hosts-file> <output.bloom>

Binary layout (big-endian):
  int32 magic "MTBF"
  int32 bit count
  int32 hash count
  int32 domain count
  bytes bitset
"""
import math
import struct
import sys

MAGIC = 0x4D544246
FALSE_POSITIVE_RATE = 0.001

# Never block these, nor any of their subdomains.
WHITELIST = {
    "google.com", "googleapis.com", "gstatic.com", "googleusercontent.com",
    "googlevideo.com", "youtube.com", "youtu.be", "ytimg.com", "ggpht.com",
    "google.co.in", "google.co.uk", "google.de", "google.fr", "google.ca",
    "gvt1.com", "gvt2.com", "gvt3.com", "android.com", "clients6.google.com",
    "jsdelivr.net", "unpkg.com", "jquery.com", "bootstrapcdn.com",
    "fontawesome.com", "recaptcha.net", "hcaptcha.com", "gstatic.cn",
}

SKIP = {
    "localhost", "localhost.localdomain", "local", "broadcasthost",
    "ip6-localhost", "ip6-loopback", "0.0.0.0",
}


def fnv1a(data):
    h = 0x811C9DC5
    for byte in data:
        h ^= byte
        h = (h * 0x01000193) & 0xFFFFFFFF
    return h


def djb2(data):
    h = 5381
    for byte in data:
        h = ((h * 33) + byte) & 0xFFFFFFFF
    return h


def is_whitelisted(domain):
    parts = domain.split(".")
    for i in range(len(parts)):
        if ".".join(parts[i:]) in WHITELIST:
            return True
    return False


def main():
    if len(sys.argv) < 3:
        print(__doc__)
        return 1

    fpr = FALSE_POSITIVE_RATE
    if len(sys.argv) >= 4:
        fpr = float(sys.argv[3])

    domains = set()
    with open(sys.argv[1], "r", encoding="utf-8", errors="ignore") as fh:
        for line in fh:
            line = line.strip()
            if not line or line.startswith("#"):
                continue
            parts = line.split()
            if len(parts) < 2:
                continue
            if parts[0] not in ("0.0.0.0", "127.0.0.1", "::1", "::"):
                continue
            domain = parts[1].strip(".").lower()
            if not domain or domain in SKIP or "." not in domain:
                continue
            domains.add(domain)

    before = len(domains)
    domains = {d for d in domains if not is_whitelisted(d)}
    domains = sorted(domains)

    n = len(domains)
    m = max(64, int(math.ceil(-n * math.log(fpr) / (math.log(2) ** 2))))
    k = max(1, int(round((m / n) * math.log(2))))
    data = bytearray((m + 7) // 8)

    for domain in domains:
        raw = domain.encode("utf-8")
        h1 = fnv1a(raw)
        h2 = djb2(raw) or 1
        for i in range(k):
            idx = (h1 + i * h2) % m
            data[idx >> 3] |= 1 << (idx & 7)

    with open(sys.argv[2], "wb") as out:
        out.write(struct.pack(">iiii", MAGIC, m, k, n))
        out.write(data)

    print(f"parsed={before} kept={n} dropped={before - n}")
    print(f"bits={m} bytes={len(data)} hashes={k}")
    print(f"estimated false positive rate={fpr}")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
