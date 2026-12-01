#!/usr/bin/env python3
"""Merge adult host lists and drop domains covered by a blocked parent.

Usage:
    python build_adult.py <out-hosts.txt> <list.txt> [<list.txt> ...]

Input files may be hosts format ("0.0.0.0 domain") or one domain per line.
The output is hosts format, parent-reduced so the runtime suffix walk covers
subdomains without storing them. Merge sources before generating the Bloom
filter, e.g.:

    python build_adult.py tools/filters/out/adult_hosts.txt \
        tools/filters/stevenblack_porn.txt tools/filters/oisd_nsfw_small.txt
"""
import os
import sys


def load_hosts(path):
    hosts = set()
    with open(path, "r", encoding="utf-8", errors="ignore") as fh:
        for line in fh:
            line = line.strip()
            if not line or line.startswith("#") or line.startswith("!"):
                continue
            parts = line.split()
            if parts[0] in ("0.0.0.0", "127.0.0.1", "::1", "::"):
                if len(parts) < 2:
                    continue
                host = parts[1]
            elif len(parts) == 1:
                host = parts[0]
            else:
                continue
            host = host.strip(".").lower()
            if "." in host:
                hosts.add(host)
    return hosts


def covered_by_parent(host, hosts):
    parts = host.split(".")
    for i in range(1, len(parts)):
        if ".".join(parts[i:]) in hosts:
            return True
    return False


def main():
    if len(sys.argv) < 3:
        print(__doc__)
        return 1

    out_path = sys.argv[1]
    merged = set()
    for path in sys.argv[2:]:
        merged |= load_hosts(path)

    reduced = sorted(host for host in merged if not covered_by_parent(host, merged))
    os.makedirs(os.path.dirname(out_path) or ".", exist_ok=True)
    with open(out_path, "w", encoding="utf-8", newline="\n") as out:
        for host in reduced:
            out.write("0.0.0.0 " + host + "\n")

    print("merged=%d parent-reduced=%d" % (len(merged), len(reduced)))
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
