#!/usr/bin/env python3
# Copyright (c) 2026, Hannah Kullik
# SPDX-License-Identifier: BSD-3-Clause
"""Builds the bundled offline Hitster card catalog asset (app/src/main/assets/hitster_catalog.dat).

Reads MIT-licensed CSV playlists and gameset Spotify mappings from a local checkout/archive of
https://github.com/Rudi-Regentonne/hitster-playlists (derived from Andreas Gruber's
songseeker-hitster-playlists) and outputs a deterministic gzip-compressed TSV catalog.

Output TSV columns (8 tab-separated fields per line):
    edition_key  sku  card_number  spotify_track_id  youtube_video_id  title  artist  release_year
"""

from __future__ import annotations

import argparse
import csv
import gzip
import json
from pathlib import Path
import re

LANG_MAP: dict[str, str] = {
    "argentina": "ar",
    "australia": "au",
    "austria": "at",
    "baltics": "baltics",
    "belgium": "be",
    "brazil": "br",
    "canada": "ca",
    "chile": "cl",
    "croatia": "hr",
    "czechia": "cz",
    "czechia/slovakia": "cz",
    "denmark": "dk",
    "finland": "fi",
    "france": "fr",
    "germany": "de",
    "global": "global",
    "greece": "gr",
    "hong kong": "hk",
    "hungary": "hu",
    "iceland": "is",
    "israel": "il",
    "italy": "it",
    "japan": "jp",
    "korea": "kr",
    "lebanon": "lb",
    "mexico": "mx",
    "netherlands": "nl",
    "new zealand": "nz",
    "nordics": "nordics",
    "norway": "no",
    "peru": "pe",
    "philipinnes": "ph",
    "philippines": "ph",
    "poland": "pl",
    "polands": "pl",
    "portugal": "pt",
    "romania": "ro",
    "slovakia": "sk",
    "spain": "es",
    "sweden": "se",
    "switzerland": "ch",
    "taiwan": "tw",
    "united kingdom": "gb",
    "united states of america": "us",
    "us": "us",
    "usa": "us",
}

SKU_FILENAME_RE = re.compile(r"^hitster-([a-z0-9]+)-([a-z]{4}\d{4})\.csv$")
BASE_FILENAME_RE = re.compile(r"^hitster-([a-z0-9]+)\.csv$")
YT_URL_RE = re.compile(r"(?:v=|youtu\.be/|embed/|shorts/|v/)([A-Za-z0-9_-]{11})")
YT_ID_RE = re.compile(r"^[A-Za-z0-9_-]{11}$")


def clean_field(value: str | None) -> str:
    if not value:
        return ""
    return re.sub(r"[\t\r\n]+", " ", value).strip()


def extract_youtube_id(raw_url: str | None) -> str:
    text = clean_field(raw_url)
    if YT_ID_RE.match(text):
        return text
    match = YT_URL_RE.search(text)
    return match.group(1) if match else ""


def extract_year(raw_year: str | None) -> str:
    text = clean_field(raw_year)
    if text.isdigit():
        year = int(text)
        if 1900 <= year <= 2099:
            return str(year)
    return ""


def load_json_gamesets(source_dir: Path) -> dict[str, dict]:
    gamesets: dict[str, dict] = {}
    for filename in ("spotify.json", "new_spotify.json"):
        json_path = source_dir / filename
        if not json_path.is_file():
            continue
        data = json.loads(json_path.read_text(encoding="utf-8"))
        for entry in data.get("gamesets", []):
            sku = clean_field(entry.get("sku")).lower()
            gd = entry.get("gameset_data", {})
            raw_lang = clean_field(gd.get("gameset_language")).lower()
            country = LANG_MAP.get(raw_lang, raw_lang)
            name = clean_field(gd.get("gameset_name"))
            cards: dict[int, str] = {}
            for card in gd.get("cards", []):
                num_str = clean_field(str(card.get("CardNumber", "")))
                spotify_id = clean_field(card.get("Spotify"))
                if num_str.isdigit() and int(num_str) > 0 and spotify_id:
                    cards[int(num_str)] = spotify_id
            if sku and cards:
                gamesets[sku] = {
                    "sku": sku,
                    "country": country,
                    "name": name,
                    "cards": cards,
                }
    return gamesets


def build_catalog(source_dir: Path, output_path: Path) -> tuple[int, int]:
    playlists_dir = source_dir / "playlists"
    if not playlists_dir.is_dir():
        raise FileNotFoundError(f"Missing playlists directory: {playlists_dir}")

    json_gamesets = load_json_gamesets(source_dir)
    consumed_skus: set[str] = set()

    # Keyed by (edition_key, card_number) -> (sku, spotify_id, video_id, title, artist, year)
    rows: dict[tuple[str, int], tuple[str, str, str, str, str, str]] = {}

    csv_files = sorted(p for p in playlists_dir.iterdir() if p.suffix == ".csv")

    # First pass: explicit SKU CSVs (hitster-<country>-<sku>.csv)
    base_csv_files: list[tuple[str, Path]] = []
    for csv_path in csv_files:
        sku_match = SKU_FILENAME_RE.match(csv_path.name)
        if sku_match:
            country, sku = sku_match.group(1), sku_match.group(2)
            edition_key = f"{country}/{sku}"
            gs = json_gamesets.get(sku)
            json_cards: dict[int, str] = gs["cards"] if gs else {}
            consumed_skus.add(sku)

            with csv_path.open(newline="", encoding="utf-8") as handle:
                for record in csv.DictReader(handle):
                    num_raw = clean_field(record.get("Card#"))
                    if not num_raw.isdigit() or int(num_raw) <= 0:
                        continue
                    card_num = int(num_raw)
                    title = clean_field(record.get("Title"))
                    artist = clean_field(record.get("Artist"))
                    year = extract_year(record.get("Year"))
                    video_id = extract_youtube_id(record.get("URL"))
                    spotify_id = json_cards.get(card_num, "")
                    rows[(edition_key, card_num)] = (
                        sku,
                        spotify_id,
                        video_id,
                        title,
                        artist,
                        year,
                    )

            for card_num, spotify_id in json_cards.items():
                if (edition_key, card_num) not in rows:
                    rows[(edition_key, card_num)] = (sku, spotify_id, "", "", "", "")
            continue

        base_match = BASE_FILENAME_RE.match(csv_path.name)
        if base_match:
            base_csv_files.append((base_match.group(1), csv_path))

    # Second pass: base country CSVs (hitster-<country>.csv)
    for country, csv_path in base_csv_files:
        with csv_path.open(newline="", encoding="utf-8") as handle:
            records = list(csv.DictReader(handle))

        valid_records = [
            r
            for r in records
            if clean_field(r.get("Card#")).isdigit() and int(clean_field(r.get("Card#"))) > 0
        ]
        csv_card_nums = {int(clean_field(r.get("Card#"))) for r in valid_records}

        # Match the exact "Hitster Original" SKU in JSON when card numbers align.
        candidates = [
            gs
            for sku, gs in json_gamesets.items()
            if sku not in consumed_skus
            and gs["country"] == country
            and gs["name"] == "Hitster Original"
        ]
        matched_gs = None
        for gs in candidates:
            if set(gs["cards"]) == csv_card_nums:
                matched_gs = gs
                break
        if matched_gs is None and len(candidates) == 1:
            only = candidates[0]
            overlap = len(set(only["cards"]) & csv_card_nums)
            if overlap >= int(0.8 * max(len(csv_card_nums), 1)):
                matched_gs = only

        sku = matched_gs["sku"] if matched_gs else ""
        json_cards = matched_gs["cards"] if matched_gs else {}
        if sku:
            consumed_skus.add(sku)

        edition_key = country
        for record in valid_records:
            card_num = int(clean_field(record.get("Card#")))
            title = clean_field(record.get("Title"))
            artist = clean_field(record.get("Artist"))
            year = extract_year(record.get("Year"))
            video_id = extract_youtube_id(record.get("URL"))
            spotify_id = json_cards.get(card_num, "")
            rows[(edition_key, card_num)] = (sku, spotify_id, video_id, title, artist, year)

        for card_num, spotify_id in json_cards.items():
            if (edition_key, card_num) not in rows:
                rows[(edition_key, card_num)] = (sku, spotify_id, "", "", "", "")

    # Third pass: remaining JSON-only gamesets not yet represented by a CSV file
    for sku, gs in sorted(json_gamesets.items()):
        if sku in consumed_skus:
            continue
        edition_key = f"{gs['country']}/{sku}"
        for card_num, spotify_id in gs["cards"].items():
            if (edition_key, card_num) not in rows:
                rows[(edition_key, card_num)] = (sku, spotify_id, "", "", "", "")

    output_path.parent.mkdir(parents=True, exist_ok=True)
    sorted_items = sorted(rows.items(), key=lambda item: (item[0][0], item[0][1]))
    editions = {edition_key for (edition_key, _), _ in sorted_items}

    with output_path.open("wb") as raw_file:
        with gzip.GzipFile(filename="", mode="wb", fileobj=raw_file, compresslevel=9, mtime=0) as gz:
            for (edition_key, card_num), (
                sku,
                spotify_id,
                video_id,
                title,
                artist,
                year,
            ) in sorted_items:
                line = (
                    f"{edition_key}\t{sku}\t{card_num}\t"
                    f"{spotify_id}\t{video_id}\t{title}\t{artist}\t{year}\n"
                )
                gz.write(line.encode("utf-8"))

    return len(editions), len(sorted_items)


def main() -> None:
    parser = argparse.ArgumentParser(description="Build Hitster offline catalog asset.")
    parser.add_argument(
        "--source-dir",
        type=Path,
        required=True,
        help="Path to extracted hitster-playlists repository root.",
    )
    parser.add_argument(
        "--output",
        type=Path,
        default=Path("app/src/main/assets/hitster_catalog.dat"),
        help="Destination gzipped TSV asset path.",
    )
    args = parser.parse_args()
    editions, cards = build_catalog(args.source_dir, args.output)
    size_kb = args.output.stat().st_size / 1024.0
    print(f"Wrote {cards} cards across {editions} editions to {args.output} ({size_kb:.1f} KiB)")


if __name__ == "__main__":
    main()
