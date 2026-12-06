#!/usr/bin/env python3
"""Make app/assets/cities.tsv.gzip, the offline city list for photo place captions.

Source: GeoNames cities15000 (all places with 15,000 or more people), licensed
CC BY 4.0, https://www.geonames.org/. Download and unzip it, then run:

    curl -O https://download.geonames.org/export/dump/cities15000.zip
    unzip cities15000.zip
    python3 tools/gen_cities.py cities15000.txt

Output: one line per city, "name<TAB>country code<TAB>latitude<TAB>longitude",
with coordinates to 3 decimals (about 100 m). Frame shows the country name from
the code (java.util.Locale), so the file has no country names.
"""

import gzip
import sys

# Feature codes to leave out: sections of a city, historical, abandoned, destroyed.
SKIP = {"PPLX", "PPLH", "PPLQ", "PPLW", "PPLCH"}
OUT = "app/assets/cities.tsv.gzip"


def main(path):
    rows = []
    with open(path, encoding="utf-8") as f:
        for line in f:
            p = line.rstrip("\n").split("\t")
            name, lat, lon, code, cc = p[1], float(p[4]), float(p[5]), p[7], p[8]
            if code in SKIP or not cc:
                continue
            rows.append(f"{name}\t{cc}\t{lat:.3f}\t{lon:.3f}\n")
    rows.sort()
    with gzip.GzipFile(OUT, "wb", mtime=0) as out:  # mtime=0: same input, same bytes
        out.write("".join(rows).encode("utf-8"))
    print(f"{OUT}: {len(rows)} cities")


if __name__ == "__main__":
    main(sys.argv[1])
