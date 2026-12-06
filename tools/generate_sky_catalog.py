"""
Generates the star and constellation catalogue built into the app (SkyCatalogData.kt).

Sources (download them yourself, then pass the paths):
  * Hipparcos main catalogue (ESA 1997), NASA HEASARC copy:
      https://heasarc.gsfc.nasa.gov/FTP/heasarc/dbase/tdat_files/heasarc_hipparcos.tdat.gz
    Positions, proper motions, V magnitudes and B-V colours.
  * Yale Bright Star Catalogue, 5th ed. (Hoffleit & Warren 1991), NASA HEASARC copy:
      https://heasarc.gsfc.nasa.gov/FTP/heasarc/dbase/tdat_files/heasarc_bsc5p.tdat.gz
    Only for Bayer / Flamsteed designations ("Del Ori", "13 CMa"), matched by HD number.
  * IAU Catalog of Star Names (IAU-CSN, WGSN; CC BY 4.0):
      https://www.pas.rochester.edu/~emamajek/WGSN/IAU-CSN.txt
  * Constellation boundaries and names: bundled with Skyfield (IAU boundaries, Roman 1987).

Usage (from a scratch directory outside the project, with skyfield installed):
    python generate_sky_catalog.py <hipparcos.tdat.gz> <bsc5p.tdat.gz> <IAU-CSN.txt>

Writes app/src/main/java/io/github/kevinnortier/isstracker/astro/SkyCatalogData.kt
"""

import gzip
import math
import re
import sys
from collections import defaultdict
from pathlib import Path

import numpy as np
from skyfield.api import load, load_constellation_map, load_constellation_names, position_of_radec

# Which stars to include.
BRIGHT_LIMIT = 3.5          # every star at least this bright
NAMED_LIMIT = 4.0           # IAU-named stars at least this bright
PER_CONSTELLATION = 3       # and each constellation's brightest few ...
PER_CONSTELLATION_LIMIT = 6.0  # ... if visible to the naked eye

HIPPARCOS_EPOCH = 1991.25   # Julian year of the Hipparcos positions

GREEK = {
    "alf": "α", "alp": "α", "bet": "β", "gam": "γ", "del": "δ", "eps": "ε", "zet": "ζ", "eta": "η",
    "the": "θ", "iot": "ι", "kap": "κ", "lam": "λ", "mu": "μ", "nu": "ν", "xi": "ξ", "omi": "ο",
    "pi": "π", "rho": "ρ", "sig": "σ", "tau": "τ", "ups": "υ", "phi": "φ", "chi": "χ", "psi": "ψ",
    "ome": "ω",
}
SUPERSCRIPT = str.maketrans("0123456789", "⁰¹²³⁴⁵⁶⁷⁸⁹")

OUT = Path(__file__).resolve().parent.parent / \
    "app/src/main/java/io/github/kevinnortier/isstracker/astro/SkyCatalogData.kt"


def read_tdat(path):
    """Rows of a HEASARC .tdat(.gz) file as dicts (field name -> raw text)."""
    opener = gzip.open if str(path).endswith(".gz") else open
    fields, rows, in_data = [], [], False
    with opener(path, "rt", encoding="latin-1") as f:
        for line in f:
            line = line.rstrip("\n")
            if line.startswith("field["):
                fields.append(line[6:line.index("]")])
            elif line.startswith("line[1]"):
                order = line.split("=", 1)[1].split()
                fields = order  # the data columns follow this order
            elif line.startswith("<DATA>"):
                in_data = True
            elif line.startswith("<END>"):
                break
            elif in_data and line:
                rows.append(dict(zip(fields, line.split("|"))))
    return rows


def num(text):
    text = (text or "").strip()
    return float(text) if text else None


def read_iau_names(path):
    """
    HIP number -> (name, bayer id such as 'alf', constellation) from the IAU-CSN table.

    The text columns (names, ID, Con) are left-aligned under their headers, so they are cut out by
    position; the number columns are right-aligned, so they are read as the last fields before the date.
    """
    lines = Path(path).read_text(encoding="utf-8").splitlines()
    header = next(l for l in lines if l.startswith("#Name/ASCII"))
    starts = [m.start() for m in re.finditer(r"\S+", header)]
    # 0 Name/ASCII, 1 Name/Diacritics, 2 Designation, 3 ID, 4 ID (Greek), 5 Con, 6 #, ...
    def column(line, i):
        return line[starts[i]:starts[i + 1]].strip()
    date = re.compile(r"\s(\d{4}-\d{2}-\d{2})(\s|$)")
    names = {}
    for line in lines:
        if not line.strip() or line.startswith(("#", "$")):
            continue
        m = date.search(line)
        if not m:
            continue
        before = line[:m.start()].split()  # ..., mag, bnd, HIP, HD, RA, Dec
        hip = before[-4]
        name, bayer, con = column(line, 1), column(line, 3), column(line, 5)
        if hip.isdigit():
            names[int(hip)] = (name, None if bayer == "_" else bayer.lower(), con)
    return names


ALT_NAME = re.compile(r"^(\d+)?\s*([A-Z][a-z]{1,2})?\s*(\d)?\s*([A-Z][A-Za-z]{2})$")


def read_bsc_designations(path):
    """HD number -> designation like 'δ Ori', 'κ¹ Cen' or '13 CMa' from the Yale BSC."""
    out = {}
    for row in read_tdat(path):
        hd, alt = (row.get("hd") or "").strip(), (row.get("alt_name") or "").strip()
        m = ALT_NAME.match(alt)
        if not hd.isdigit() or not m:
            continue
        flamsteed, bayer, sup, con = m.groups()
        if bayer and bayer.lower() in GREEK:
            out[int(hd)] = GREEK[bayer.lower()] + (sup.translate(SUPERSCRIPT) if sup else "") + " " + con
        elif flamsteed:
            out[int(hd)] = f"{flamsteed} {con}"
    return out


def to_j2000(ra, dec, pm_ra, pm_dec):
    """Moves a Hipparcos position (epoch 1991.25) to epoch J2000 with its proper motion (mas/yr, pmRA*cos(dec))."""
    years = 2000.0 - HIPPARCOS_EPOCH
    dec2000 = dec + pm_dec * years / 3.6e6
    ra2000 = (ra + pm_ra * years / 3.6e6 / math.cos(math.radians(dec))) % 360.0
    return ra2000, dec2000


def main(hip_path, bsc_path, iau_path):
    ts = load.timescale()
    constellation_at = load_constellation_map()
    constellation_names = dict(load_constellation_names())

    iau = read_iau_names(iau_path)
    bsc = read_bsc_designations(bsc_path)

    stars = []
    for row in read_tdat(hip_path):
        vmag, ra, dec = num(row["vmag"]), num(row["ra"]), num(row["dec"])
        pm_ra, pm_dec = num(row["pm_ra"]), num(row["pm_dec"])
        if vmag is None or vmag > PER_CONSTELLATION_LIMIT or ra is None or pm_ra is None or pm_dec is None:
            continue
        hip = int(row["hip_number"])
        hd = (row.get("hd_id") or "").strip()
        ra2000, dec2000 = to_j2000(ra, dec, pm_ra, pm_dec)
        stars.append(dict(
            hip=hip, vmag=vmag, bv=num(row["bv_color"]), ra=ra2000, dec=dec2000, pm_ra=pm_ra, pm_dec=pm_dec,
            iau=iau.get(hip), designation=bsc.get(int(hd)) if hd.isdigit() else None,
        ))

    # Constellation of every candidate star (IAU boundaries).
    ras = np.array([s["ra"] for s in stars]) / 15.0
    decs = np.array([s["dec"] for s in stars])
    cons = constellation_at(position_of_radec(ras, decs, epoch=ts.J2000))
    for s, con in zip(stars, cons):
        s["con"] = str(con)

    # Selection.
    chosen = {s["hip"] for s in stars if s["vmag"] <= BRIGHT_LIMIT}
    chosen |= {s["hip"] for s in stars if s["iau"] and s["vmag"] <= NAMED_LIMIT}
    by_con = defaultdict(list)
    for s in stars:
        by_con[s["con"]].append(s)
    for members in by_con.values():
        members.sort(key=lambda s: s["vmag"])
        chosen |= {s["hip"] for s in members[:PER_CONSTELLATION]}
    selected = sorted((s for s in stars if s["hip"] in chosen), key=lambda s: s["vmag"])

    # Constellation centres: mean direction of a roughly equal-area grid of points inside each boundary.
    grid_ra, grid_dec = [], []
    step = 0.5
    for dec in np.arange(-90 + step / 2, 90, step):
        n = max(1, int(round(360 * math.cos(math.radians(dec)) / step)))
        grid_ra.extend(np.arange(n) * 360.0 / n)
        grid_dec.extend([dec] * n)
    grid_ra, grid_dec = np.array(grid_ra), np.array(grid_dec)
    grid_con = constellation_at(position_of_radec(grid_ra / 15.0, grid_dec, epoch=ts.J2000))
    r, d = np.radians(grid_ra), np.radians(grid_dec)
    xyz = np.stack([np.cos(d) * np.cos(r), np.cos(d) * np.sin(r), np.sin(d)], axis=1)
    centres = []
    for abbr in sorted(constellation_names):
        inside = grid_con == abbr
        if abbr == "Ser":
            # Serpens is in two parts on either side of Ophiuchus; use the larger, Serpens Caput (west).
            inside &= grid_ra < 255.0
        v = xyz[inside].sum(axis=0)
        ra_c = math.degrees(math.atan2(v[1], v[0])) % 360.0
        dec_c = math.degrees(math.asin(v[2] / np.linalg.norm(v)))
        centres.append((abbr, constellation_names[abbr], ra_c, dec_c))

    def star_line(s):
        name = s["iau"][0] if s["iau"] else ""
        designation = s["designation"] or ""
        if not designation and s["iau"] and s["iau"][1] in GREEK:
            designation = GREEK[s["iau"][1]] + " " + s["con"]
        bv = "" if s["bv"] is None else f"{s['bv']:.2f}"
        return (f"{s['hip']}|{name}|{designation}|{s['ra']:.6f}|{s['dec']:.6f}|{s['pm_ra']:.2f}|"
                f"{s['pm_dec']:.2f}|{s['vmag']:.2f}|{bv}|{s['con']}")

    star_text = "\n".join(star_line(s) for s in selected)
    con_text = "\n".join(f"{a}|{n}|{ra:.3f}|{dec:.3f}" for a, n, ra, dec in centres)
    for text in (star_text, con_text):
        assert '"""' not in text and "$" not in text

    OUT.parent.mkdir(parents=True, exist_ok=True)
    OUT.write_text(f'''package io.github.kevinnortier.isstracker.astro

// Generated by tools/generate_sky_catalog.py from the Hipparcos catalogue (ESA 1997), the Yale Bright Star
// Catalogue (5th ed.), the IAU Catalog of Star Names (WGSN, CC BY 4.0) and the IAU constellation boundaries
// (via Skyfield). Do not edit by hand.

internal object SkyCatalogData {{

    /**
     * {len(selected)} stars, brightest first:
     * HIP | IAU name | designation | RA J2000 (deg) | Dec J2000 (deg) | pmRA*cos(dec) (mas/yr) |
     * pmDec (mas/yr) | V magnitude | B-V | constellation
     */
    const val STARS = """
{star_text}
"""

    /** The 88 constellations: abbreviation | name | centre RA J2000 (deg) | centre Dec J2000 (deg) */
    const val CONSTELLATIONS = """
{con_text}
"""
}}
''', encoding="utf-8")
    named = sum(1 for s in selected if s["iau"])
    print(f"Wrote {OUT} ({len(selected)} stars, {named} with IAU names; {len(centres)} constellations)")


if __name__ == "__main__":
    if len(sys.argv) != 4:
        sys.exit(__doc__)
    main(*sys.argv[1:])
