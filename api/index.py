"""
Vercel Serverless API Backend for IRCTC Next-Gen Multi-Modal Travel Portal.
Mirrors the Java WebServer + MultiModalHttpHandlers endpoints backed directly by
the 13 MB SQLite network catalog (data/railway.db).
Zero external pip dependencies; uses pure Python stdlib + sqlite3.
"""

from datetime import datetime
from http.server import BaseHTTPRequestHandler
import heapq
import json
import math
import os
import re
import shutil
import sqlite3
import urllib.parse

BASE_DIR = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
BUNDLED_DB = os.path.join(BASE_DIR, "data", "railway.db")
RUNTIME_DB = "/tmp/irctc_railway.db"

CITY_ALIASES = {
    "bangalore": "Bengaluru",
    "blr": "Bengaluru",
    "bengaluru": "Bengaluru",
    "mumbai": "Mumbai",
    "bombay": "Mumbai",
    "bom": "Mumbai",
    "delhi": "New Delhi",
    "new delhi": "New Delhi",
    "del": "New Delhi",
    "chennai": "Chennai",
    "madras": "Chennai",
    "maa": "Chennai",
    "hyderabad": "Hyderabad",
    "hyd": "Hyderabad",
    "kolkata": "Kolkata",
    "calcutta": "Kolkata",
    "ccu": "Kolkata",
    "pune": "Pune",
    "goa": "Goa",
    "panaji": "Goa",
    "panjim": "Goa",
    "madgaon": "Goa",
    "mysore": "Mysuru",
    "mysuru": "Mysuru",
    "trivandrum": "Thiruvananthapuram",
    "cochin": "Kochi",
    "pondicherry": "Puducherry",
}

CLASS_MULTIPLIERS = {
    "1A": ("First AC (1A)", 3.85),
    "FIRST_AC": ("First AC (1A)", 3.85),
    "EC": ("Exec. Chair Car (EC)", 3.10),
    "EXECUTIVE_CHAIR_CAR": ("Exec. Chair Car (EC)", 3.10),
    "2A": ("AC 2-Tier (2A)", 2.65),
    "SECOND_AC": ("AC 2-Tier (2A)", 2.65),
    "3A": ("AC 3-Tier (3A)", 1.95),
    "AC": ("AC 3-Tier (3A)", 1.95),
    "3E": ("AC 3 Economy (3E)", 1.75),
    "THIRD_ECONOMY": ("AC 3 Economy (3E)", 1.75),
    "CC": ("AC Chair Car (CC)", 1.65),
    "CHAIR_CAR": ("AC Chair Car (CC)", 1.65),
    "SL": ("Sleeper (SL)", 1.00),
    "SLEEPER": ("Sleeper (SL)", 1.00),
    "2S": ("Second Sitting (2S)", 0.55),
    "GENERAL": ("Second Sitting (2S)", 0.55),
}

COACH_CLASS_SPECS = {
    "1A": ("First AC (1A)", "LHB First AC (24 Berths)", "4 Cabins (4 berths each) + 4 Coupes (2 berths each) with lockable sliding doors", 24),
    "2A": ("AC 2-Tier (2A)", "LHB AC 2-Tier (52 Berths)", "9 Bays × (4 Main + 2 Side berths, Bay 9 partial) — No Middle Berth", 52),
    "3A": ("AC 3-Tier (3A)", "LHB AC 3-Tier (72 Berths)", "9 Bays × 8 Berths (LB, MB, UB, LB, MB, UB + Side Lower/Side Upper)", 72),
    "3E": ("AC 3 Economy (3E)", "LHB AC 3-Tier Economy (80 Berths)", "10 Bays × 8 Berths with individualized AC vents & USB sockets", 80),
    "SL": ("Sleeper (SL)", "LHB Sleeper Class (80 Berths)", "10 Bays × 8 Berths (Non-AC Sleeper with Ladies/Senior/Divyangjan bays)", 80),
    "CC": ("AC Chair Car (CC)", "LHB AC Chair Car (78 Seats)", "16 Rows × 3+2 Seating Configuration (WS, MS, AS | AS, WS)", 78),
    "EC": ("Exec. Chair Car (EC)", "LHB Executive Chair Car (56 Seats)", "14 Rows × 2+2 Revolving Ergonomic Recliner Seats", 56),
    "2S": ("Second Sitting (2S)", "LHB Second Sitting 2S (108 Seats)", "18 Rows × 3+3 High-Density Bench Seating (WS, MS, AS | AS, MS, WS)", 108),
}

AI_FEED_SEED = [
    {"id": 1, "timestamp": "Live", "type": "SWARM", "message": "IRCTC Serverless Engine online with 8,990 stations & 5,186 scheduled trains."},
    {"id": 2, "timestamp": "Live", "type": "PROMOTE", "message": "RAC/WL Background Predictor: High confirmation probability on Express corridors."},
]


def get_db(writable=False) -> sqlite3.Connection:
    if writable:
        if not os.path.exists(RUNTIME_DB):
            shutil.copy2(BUNDLED_DB, RUNTIME_DB)
        db_path = RUNTIME_DB
        conn = sqlite3.connect(db_path)
    else:
        db_path = RUNTIME_DB if os.path.exists(RUNTIME_DB) else BUNDLED_DB
        conn = sqlite3.connect(f"file:{db_path}?mode=ro", uri=True)
    conn.row_factory = sqlite3.Row
    return conn


def normalize_city(q: str) -> str:
    if not q:
        return ""
    s = q.strip()
    if "(" in s and s.endswith(")"):
        s = s[: s.rfind("(")].strip()
    return CITY_ALIASES.get(s.lower(), s)


def parse_clock_min(t: str) -> int:
    if not t or ":" not in t:
        return -1
    try:
        parts = t.strip().split(":")
        return int(parts[0]) * 60 + int(parts[1])
    except Exception:
        return -1


def compute_duration_min(dep_24h: str, dep_day: int, arr_24h: str, arr_day: int) -> int:
    d_m = parse_clock_min(dep_24h)
    a_m = parse_clock_min(arr_24h)
    if d_m < 0 or a_m < 0:
        return 180
    day_diff = max(0, (arr_day or 1) - (dep_day or 1))
    total = day_diff * 1440 + (a_m - d_m)
    if total <= 0:
        total += 1440
    return max(15, total)


def add_minutes_24h(t24: str, delta: int) -> str:
    m = parse_clock_min(t24)
    if m < 0:
        m = 420
    m = (m + delta) % 1440
    return f"{m // 60:02d}:{m % 60:02d}"


def haversine_km(lat1, lng1, lat2, lng2) -> float:
    if not all([lat1, lng1, lat2, lng2]):
        return 0.0
    r = 6371.0
    p1, p2 = math.radians(lat1), math.radians(lat2)
    dp = math.radians(lat2 - lat1)
    dl = math.radians(lng2 - lng1)
    a = math.sin(dp / 2) ** 2 + math.cos(p1) * math.cos(p2) * math.sin(dl / 2) ** 2
    return r * 2 * math.atan2(math.sqrt(a), math.sqrt(1 - a))


def parse_day_index_0mon(iso_date: str) -> int:
    if not iso_date or len(iso_date.strip()) < 10:
        return -1
    try:
        dt = datetime.strptime(iso_date.strip()[:10], "%Y-%m-%d")
        return dt.weekday()
    except Exception:
        return -1


def train_runs_on_day(running_days: str, day_idx: int) -> bool:
    if day_idx < 0 or not running_days or len(running_days) < 7:
        return True
    return running_days[day_idx] == "1"


def compute_segment_fare(base_fare: float, total_dist: int, seg_dist: int) -> float:
    bf = float(base_fare or 350.0)
    td = max(100, int(total_dist or 500))
    ratio = max(0.2, min(1.8, seg_dist / td))
    return round(max(120.0, bf * ratio), 2)


def resolve_station_codes(conn: sqlite3.Connection, query: str):
    if not query or not query.strip():
        return []
    raw = query.strip()
    if "(" in raw and raw.endswith(")"):
        inner = raw[raw.rfind("(") + 1 : -1].strip().upper()
        row = conn.execute("SELECT code, city FROM stations WHERE UPPER(code)=?", (inner,)).fetchone()
        if row:
            codes = [row["code"]]
            if row["city"]:
                peers = conn.execute(
                    "SELECT code FROM stations WHERE LOWER(city)=? AND halt_count>=5 ORDER BY halt_count DESC LIMIT 8",
                    (row["city"].lower(),),
                ).fetchall()
                for p in peers:
                    if p["code"] not in codes:
                        codes.append(p["code"])
            return codes

    upper = raw.upper()
    if upper in ("GOA", "PANAJI", "PANJIM", "MADGAON"):
        rows = conn.execute("SELECT code FROM stations WHERE code IN ('MAO','VSG','KRMI','THVM')").fetchall()
        if rows:
            return [r["code"] for r in rows]

    row = conn.execute("SELECT code, city FROM stations WHERE UPPER(code)=?", (upper,)).fetchone()
    if row:
        codes = [row["code"]]
        if row["city"]:
            peers = conn.execute(
                "SELECT code FROM stations WHERE LOWER(city)=? AND halt_count>=10 ORDER BY halt_count DESC LIMIT 8",
                (row["city"].lower(),),
            ).fetchall()
            for p in peers:
                if p["code"] not in codes:
                    codes.append(p["code"])
        return codes

    norm = normalize_city(raw).lower()
    rows = conn.execute(
        "SELECT code FROM stations WHERE LOWER(city)=? ORDER BY halt_count DESC LIMIT 8",
        (norm,),
    ).fetchall()
    if rows:
        return [r["code"] for r in rows]

    rows = conn.execute(
        "SELECT code FROM stations WHERE LOWER(name) LIKE ? OR LOWER(city) LIKE ? ORDER BY halt_count DESC LIMIT 5",
        (f"%{norm}%", f"%{norm}%"),
    ).fetchall()
    return [r["code"] for r in rows]


def search_stations(conn: sqlite3.Connection, query: str, limit: int = 15):
    max_lim = max(1, min(50, limit))
    if not query or not query.strip():
        rows = conn.execute(
            "SELECT * FROM stations ORDER BY is_major DESC, halt_count DESC LIMIT ?", (max_lim,)
        ).fetchall()
    else:
        q = query.strip().lower()
        qu = q.upper()
        if q in ("goa", "panaji", "panjim"):
            rows = conn.execute(
                "SELECT * FROM stations WHERE code IN ('MAO','VSG','KRMI','THVM') ORDER BY halt_count DESC LIMIT ?",
                (max_lim,),
            ).fetchall()
        else:
            rows = conn.execute(
                """
                SELECT *,
                  CASE
                    WHEN UPPER(code) = ? OR LOWER(city) = ? OR LOWER(name) = ? THEN 0
                    WHEN LOWER(code) LIKE ? OR LOWER(city) LIKE ? OR LOWER(name) LIKE ? THEN 1
                    ELSE 2
                  END AS rank_tier
                FROM stations
                WHERE LOWER(code) LIKE ? OR LOWER(city) LIKE ? OR LOWER(name) LIKE ? OR LOWER(state) LIKE ?
                ORDER BY rank_tier ASC, is_major DESC, halt_count DESC
                LIMIT ?
                """,
                (qu, q, q, f"{q}%", f"{q}%", f"{q}%", f"%{q}%", f"%{q}%", f"%{q}%", f"%{q}%", max_lim),
            ).fetchall()
    return [
        {
            "code": r["code"],
            "name": r["name"],
            "city": r["city"] or "",
            "state": r["state"] or "",
            "zone": r["zone"] or "",
            "lat": float(r["lat"] or 0.0),
            "lng": float(r["lng"] or 0.0),
            "haltCount": int(r["halt_count"] or 0),
            "major": bool(r["is_major"]),
        }
        for r in rows
    ]


def search_direct_trains(conn: sqlite3.Connection, src_query: str, dst_query: str, date_str: str, strict_day: bool):
    src_codes = resolve_station_codes(conn, src_query)
    dst_codes = resolve_station_codes(conn, dst_query)
    if not src_codes or not dst_codes:
        return []
    day_idx = parse_day_index_0mon(date_str)
    s_ph = ",".join("?" for _ in src_codes)
    d_ph = ",".join("?" for _ in dst_codes)
    sql = f"""
        SELECT tc.*,
               s1.station_code AS b_code, s1.station_name AS b_name, s1.departure_24h AS b_dep, s1.day_number AS b_day, s1.distance_km AS b_dist,
               s2.station_code AS d_code, s2.station_name AS d_name, s2.arrival_24h AS d_arr, s2.day_number AS d_day, s2.distance_km AS d_dist
        FROM train_stops s1
        JOIN train_stops s2 ON s1.train_number = s2.train_number AND s1.stop_number < s2.stop_number
        JOIN trains_catalog tc ON tc.number = s1.train_number
        WHERE s1.station_code IN ({s_ph}) AND s2.station_code IN ({d_ph})
        LIMIT 250
    """
    rows = conn.execute(sql, src_codes + dst_codes).fetchall()
    best = {}
    for r in rows:
        runs_today = train_runs_on_day(r["running_days"], day_idx)
        if strict_day and day_idx >= 0 and not runs_today:
            continue
        seg_dist = max(10, int(r["d_dist"] or 0) - int(r["b_dist"] or 0))
        num = r["number"]
        if num in best and seg_dist >= best[num]["distanceKm"]:
            continue
        seg_dur = compute_duration_min(r["b_dep"], int(r["b_day"] or 1), r["d_arr"], int(r["d_day"] or 1))
        seg_fare = compute_segment_fare(r["base_fare"], int(r["distance_km"] or 400), seg_dist)
        total_seats = int(r["total_seats"] or 180)
        avail = max(12, total_seats // 3 + (sum(ord(c) for c in num) % 28))
        occ = max(5, min(92, int(round(((total_seats - avail) / max(1, total_seats)) * 100))))
        best[num] = {
            "number": num,
            "name": r["name"],
            "trainType": r["train_type"] or "MAIL_EXPRESS",
            "rawType": r["raw_type"] or "Exp",
            "zone": r["zone"] or "IR",
            "sourceCode": r["b_code"],
            "sourceName": r["b_name"],
            "destCode": r["d_code"],
            "destName": r["d_name"],
            "departure24h": r["b_dep"] or r["departure_24h"],
            "arrival24h": r["d_arr"] or r["arrival_24h"],
            "durationMinutes": seg_dur,
            "distanceKm": seg_dist,
            "baseFare": seg_fare,
            "availableSeats": min(total_seats, avail),
            "totalSeats": total_seats,
            "occupancyPercent": occ,
            "runningDays": r["running_days"] or "1111111",
            "runningDaysLabel": r["running_days_label"] or "Daily",
            "runsOnRequestedDate": bool(runs_today),
            "classesCsv": r["classes_csv"] or "SL,3A,2A",
            "coachComposition": r["coach_composition"] or "LOCO - EOG - S1-S4 - B1-B3 - A1 - SLR",
        }
    out = list(best.values())
    out.sort(key=lambda x: (x["durationMinutes"], x["baseFare"]))
    return out


def search_interchange_trains(conn: sqlite3.Connection, src_query: str, dst_query: str,
                              date_str: str, strict_day: bool, min_wait=45, max_wait=480, max_results=10):
    src_codes = resolve_station_codes(conn, src_query)
    dst_codes = resolve_station_codes(conn, dst_query)
    if not src_codes or not dst_codes:
        return []
    day_idx = parse_day_index_0mon(date_str)
    s_ph = ",".join("?" for _ in src_codes)
    d_ph = ",".join("?" for _ in dst_codes)
    dst_set = set(dst_codes)

    sql_in = f"""
        SELECT tc.number, tc.name, tc.train_type, tc.running_days, tc.classes_csv, tc.base_fare, tc.distance_km, tc.total_seats,
               s1.station_code AS b_code, s1.station_name AS b_name, s1.departure_24h AS b_dep, s1.day_number AS b_day, s1.distance_km AS b_dist,
               s2.station_code AS h_code, s2.station_name AS h_name, s2.arrival_24h AS h_arr, s2.day_number AS h_day, s2.distance_km AS h_dist
        FROM train_stops s1
        JOIN train_stops s2 ON s1.train_number = s2.train_number AND s1.stop_number < s2.stop_number
        JOIN trains_catalog tc ON tc.number = s1.train_number
        JOIN stations hs ON hs.code = s2.station_code AND hs.halt_count >= 5
        WHERE s1.station_code IN ({s_ph})
        LIMIT 900
    """
    in_rows = conn.execute(sql_in, src_codes).fetchall()
    inbound = {}
    for r in in_rows:
        if r["h_code"] in dst_set:
            continue
        if strict_day and day_idx >= 0 and not train_runs_on_day(r["running_days"], day_idx):
            continue
        inbound.setdefault(r["h_code"], []).append(r)

    if not inbound:
        return []

    sql_out = f"""
        SELECT tc.number, tc.name, tc.train_type, tc.classes_csv, tc.base_fare, tc.distance_km, tc.total_seats,
               s1.station_code AS h_code, s1.station_name AS h_name, s1.departure_24h AS h_dep, s1.day_number AS h_day, s1.distance_km AS h_dist,
               s2.station_code AS d_code, s2.station_name AS d_name, s2.arrival_24h AS d_arr, s2.day_number AS d_day, s2.distance_km AS d_dist
        FROM train_stops s1
        JOIN train_stops s2 ON s1.train_number = s2.train_number AND s1.stop_number < s2.stop_number
        JOIN trains_catalog tc ON tc.number = s1.train_number
        WHERE s2.station_code IN ({d_ph})
        LIMIT 900
    """
    out_rows = conn.execute(sql_out, dst_codes).fetchall()
    outbound = {}
    for r in out_rows:
        outbound.setdefault(r["h_code"], []).append(r)

    dedup = {}
    for h_code, l1_list in inbound.items():
        l2_list = outbound.get(h_code)
        if not l2_list:
            continue
        for l1 in l1_list[:8]:
            arr_m = parse_clock_min(l1["h_arr"])
            if arr_m < 0:
                continue
            for l2 in l2_list[:8]:
                if l1["number"] == l2["number"]:
                    continue
                dep_m = parse_clock_min(l2["h_dep"])
                if dep_m < 0:
                    continue
                wait = dep_m - arr_m
                if wait < 0:
                    wait += 1440
                if wait < min_wait or wait > max_wait:
                    continue
                d1 = compute_duration_min(l1["b_dep"], l1["b_day"], l1["h_arr"], l1["h_day"])
                d2 = compute_duration_min(l2["h_dep"], l2["h_day"], l2["d_arr"], l2["d_day"])
                tot_dur = d1 + wait + d2
                key = f"{l1['number']}->{l2['number']}"
                if key in dedup and tot_dur >= dedup[key]["totalDurationMinutes"]:
                    continue
                dist1 = max(10, int(l1["h_dist"] or 0) - int(l1["b_dist"] or 0))
                dist2 = max(10, int(l2["d_dist"] or 0) - int(l2["h_dist"] or 0))
                f1 = compute_segment_fare(l1["base_fare"], l1["distance_km"], dist1)
                f2 = compute_segment_fare(l2["base_fare"], l2["distance_km"], dist2)
                dedup[key] = {
                    "leg1TrainNumber": l1["number"],
                    "leg1TrainName": l1["name"],
                    "leg1TrainType": l1["train_type"] or "MAIL_EXPRESS",
                    "boardCode": l1["b_code"],
                    "boardName": l1["b_name"],
                    "boardDep24h": l1["b_dep"],
                    "deboardCode": l1["h_code"],
                    "deboardName": l1["h_name"],
                    "deboardArr24h": l1["h_arr"],
                    "leg1DurationMinutes": d1,
                    "leg1DistanceKm": dist1,
                    "leg1BaseFare": f1,
                    "leg1AvailableSeats": max(15, int(l1["total_seats"] or 120) // 4),
                    "leg1Classes": l1["classes_csv"] or "SL,3A",
                    "layoverMinutes": wait,
                    "sameCityTransfer": False,
                    "transferDistanceKm": 0.0,
                    "leg2TrainNumber": l2["number"],
                    "leg2TrainName": l2["name"],
                    "leg2TrainType": l2["train_type"] or "MAIL_EXPRESS",
                    "reboardCode": l2["h_code"],
                    "reboardName": l2["h_name"],
                    "reboardDep24h": l2["h_dep"],
                    "arriveCode": l2["d_code"],
                    "arriveName": l2["d_name"],
                    "arriveArr24h": l2["d_arr"],
                    "leg2DurationMinutes": d2,
                    "leg2DistanceKm": dist2,
                    "leg2BaseFare": f2,
                    "leg2AvailableSeats": max(15, int(l2["total_seats"] or 120) // 4),
                    "leg2Classes": l2["classes_csv"] or "SL,3A",
                    "totalDurationMinutes": tot_dur,
                    "totalDistanceKm": dist1 + dist2,
                    "totalBaseFare": round(f1 + f2, 2),
                }
        if len(dedup) >= max_results * 2:
            break
    out = list(dedup.values())
    out.sort(key=lambda x: (x["totalDurationMinutes"], x["totalBaseFare"]))
    return out[:max_results]


def build_coach_layout(coach_id: str, class_code: str):
    cc = (class_code or "").strip().upper()
    if cc not in COACH_CLASS_SPECS and coach_id:
        p = coach_id.strip().upper()[0]
        cc = {"H": "1A", "A": "2A", "B": "3A", "M": "3E", "C": "CC", "E": "EC", "S": "SL"}.get(p, "2S")
    if cc not in COACH_CLASS_SPECS:
        cc = "2S"

    c_name, rake_type, desc, total = COACH_CLASS_SPECS[cc]
    seats = []
    seed = sum(ord(c) for c in (coach_id or "S1"))
    booked_count = 0

    for i in range(1, total + 1):
        booked = ((i * 7 + seed) % 10) < 3  # ~30% deterministic baseline reservations
        if booked:
            booked_count += 1
        if cc == "1A":
            bay = ((i - 1) // 4) + 1
            comp = f"Cabin {chr(65 + (i - 1) // 4)}" if i <= 16 else f"Coupe {chr(69 + (i - 17) // 2)}"
            b_code, b_name = ("LB", "Lower Berth") if i % 2 == 1 else ("UB", "Upper Berth")
            q = "HP" if i <= 2 else ("SS" if i <= 4 else ("TQ" if i >= 21 else "GN"))
        elif cc == "2A":
            bay = ((i - 1) // 6) + 1
            mod = ((i - 1) % 6) + 1
            b_code, b_name = {1: ("LB", "Lower Berth"), 3: ("LB", "Lower Berth"), 2: ("UB", "Upper Berth"), 4: ("UB", "Upper Berth"), 5: ("SL", "Side Lower"), 6: ("SU", "Side Upper")}[mod]
            comp = f"Bay {bay}"
            q = "LD" if (bay <= 2 and b_code == "LB") else ("SS" if b_code == "LB" else ("TQ" if bay >= 8 else "GN"))
        elif cc in ("3A", "3E", "SL"):
            bay = ((i - 1) // 8) + 1
            mod = ((i - 1) % 8) + 1
            b_code, b_name = {
                1: ("LB", "Lower Berth"), 4: ("LB", "Lower Berth"),
                2: ("MB", "Middle Berth"), 5: ("MB", "Middle Berth"),
                3: ("UB", "Upper Berth"), 6: ("UB", "Upper Berth"),
                7: ("SL", "Side Lower"), 8: ("SU", "Side Upper"),
            }[mod]
            comp = f"Bay {bay}"
            q = "HP" if i == 1 else ("LD" if (bay == 2 and b_code == "LB") else ("SS" if b_code == "LB" else ("TQ" if bay >= 9 else "GN")))
        elif cc == "EC":
            bay = ((i - 1) // 4) + 1
            mod = ((i - 1) % 4) + 1
            b_code, b_name = ("WS", "Window Seat") if mod in (1, 4) else ("AS", "Aisle Seat")
            comp = f"Row {bay}"
            q = "HP" if bay == 1 else ("TQ" if bay >= 13 else "GN")
        elif cc == "CC":
            bay = ((i - 1) // 5) + 1
            mod = ((i - 1) % 5) + 1
            b_code, b_name = ("WS", "Window Seat") if mod in (1, 5) else (("MS", "Middle Seat") if mod == 2 else ("AS", "Aisle Seat"))
            comp = f"Row {bay}"
            q = "HP" if bay == 1 else ("LD" if bay == 2 else ("TQ" if bay >= 14 else "GN"))
        else:  # 2S / GS
            bay = ((i - 1) // 6) + 1
            mod = ((i - 1) % 6) + 1
            b_code, b_name = ("WS", "Window Seat") if mod in (1, 6) else (("MS", "Middle Seat") if mod in (2, 5) else ("AS", "Aisle Seat"))
            comp = f"Row {bay}"
            q = "HP" if bay == 1 else ("LD" if bay == 2 else ("TQ" if bay >= 16 else "GN"))

        seats.append({
            "seatNumber": i,
            "bayNumber": bay,
            "compartment": comp,
            "berthCode": b_code,
            "berthName": b_name,
            "quota": q,
            "booked": booked,
        })

    return {
        "coachId": coach_id or "S1",
        "classCode": cc,
        "className": c_name,
        "rakeType": rake_type,
        "totalSeats": total,
        "availableSeats": total - booked_count,
        "layoutDescription": desc,
        "seats": seats,
    }


def search_flights(conn: sqlite3.Connection, src_q: str, dst_q: str):
    sn, dn = normalize_city(src_q), normalize_city(dst_q)
    if not sn or not dn:
        return []
    def find_iata(q):
        row = conn.execute("SELECT iata FROM airports WHERE UPPER(iata)=? OR LOWER(city) LIKE ? LIMIT 1", (q.upper(), f"%{q.lower()}%")).fetchone()
        return row["iata"] if row else None
    si, di = find_iata(sn), find_iata(dn)
    if not si or not di or si == di:
        return []
    rows = conn.execute(
        "SELECT * FROM flight_routes WHERE source_iata=? AND dest_iata=? ORDER BY economy_fare ASC LIMIT 25",
        (si, di),
    ).fetchall()
    out = [
        {
            "flightCode": r["flight_code"], "airlineName": r["airline_name"],
            "sourceIata": r["source_iata"], "sourceCity": r["source_city"],
            "destIata": r["dest_iata"], "destCity": r["dest_city"],
            "departure24h": r["departure_24h"], "arrival24h": r["arrival_24h"],
            "durationMinutes": int(r["duration_minutes"]), "economyFare": float(r["economy_fare"]),
            "businessFare": float(r["business_fare"]), "stops": 0, "viaIata": "",
        }
        for r in rows
    ]
    if len(out) < 3:
        hops = conn.execute(
            """
            SELECT f1.airline_name, f1.flight_code, f1.source_iata, f1.source_city,
                   f1.dest_iata AS hub_iata, f1.departure_24h, f2.arrival_24h, f2.dest_iata, f2.dest_city,
                   (f1.duration_minutes + f2.duration_minutes + 75) AS total_dur,
                   ROUND((f1.economy_fare + f2.economy_fare) * 0.92, 2) AS combo_econ,
                   ROUND((f1.business_fare + f2.business_fare) * 0.92, 2) AS combo_biz
            FROM flight_routes f1 JOIN flight_routes f2 ON f1.dest_iata = f2.source_iata
            WHERE f1.source_iata=? AND f2.dest_iata=? AND f1.dest_iata IN ('DEL','BOM','BLR','HYD','MAA','CCU')
            ORDER BY combo_econ ASC LIMIT 6
            """,
            (si, di),
        ).fetchall()
        for r in hops:
            out.append({
                "flightCode": r["flight_code"], "airlineName": r["airline_name"],
                "sourceIata": r["source_iata"], "sourceCity": r["source_city"],
                "destIata": r["dest_iata"], "destCity": r["dest_city"],
                "departure24h": r["departure_24h"], "arrival24h": r["arrival_24h"],
                "durationMinutes": int(r["total_dur"]), "economyFare": float(r["combo_econ"]),
                "businessFare": float(r["combo_biz"]), "stops": 1, "viaIata": r["hub_iata"],
            })
    return out


def search_buses(conn: sqlite3.Connection, src_q: str, dst_q: str):
    sn, dn = normalize_city(src_q), normalize_city(dst_q)
    if not sn or not dn:
        return []
    rows = conn.execute(
        """
        SELECT * FROM bus_routes
        WHERE (UPPER(source_code)=? OR LOWER(source_city) LIKE ?)
          AND (UPPER(dest_code)=? OR LOWER(dest_city) LIKE ?)
        ORDER BY fare ASC LIMIT 25
        """,
        (sn.upper(), f"%{sn.lower()}%", dn.upper(), f"%{dn.lower()}%"),
    ).fetchall()
    out = [
        {
            "busId": r["bus_id"], "operator": r["operator"], "busType": r["bus_type"],
            "sourceCity": r["source_city"], "destCity": r["dest_city"],
            "departure24h": r["departure_24h"], "arrival24h": r["arrival_24h"],
            "durationMinutes": int(r["duration_minutes"]), "distanceKm": int(r["distance_km"]),
            "fare": float(r["fare"]), "availableSeats": int(r["total_seats"]),
            "amenities": r["amenities"], "boardingPoints": r["boarding_points"], "droppingPoints": r["dropping_points"],
        }
        for r in rows
    ]
    if not out:
        s1 = search_stations(conn, src_q, 1)
        s2 = search_stations(conn, dst_q, 1)
        if s1 and s2 and s1[0]["code"] != s2[0]["code"]:
            dist = haversine_km(s1[0]["lat"], s1[0]["lng"], s2[0]["lat"], s2[0]["lng"])
            road_km = max(35, round(dist * 1.25)) if dist > 0 else 220
            if road_km <= 1100:
                dur = max(60, round((road_km / 52.0) * 60))
                sc = s1[0]["city"] or s1[0]["name"]
                dc = s2[0]["city"] or s2[0]["name"]
                out = [
                    {
                        "busId": f"RTC-{s1[0]['code']}{s2[0]['code']}1", "operator": "State RTC Express",
                        "busType": "AC Seater (2+2)", "sourceCity": sc, "destCity": dc,
                        "departure24h": "07:00", "arrival24h": add_minutes_24h("07:00", dur),
                        "durationMinutes": dur, "distanceKm": road_km, "fare": round(max(120.0, road_km * 1.65)),
                        "availableSeats": 40, "amenities": "AC,Pushback,Luggage Bay",
                        "boardingPoints": f"{sc} Central Bus Stand", "droppingPoints": f"{dc} Main Bus Terminal",
                    },
                    {
                        "busId": f"VLV-{s1[0]['code']}{s2[0]['code']}2", "operator": "National Volvo Multi-Axle",
                        "busType": "AC Sleeper (2+1)", "sourceCity": sc, "destCity": dc,
                        "departure24h": "21:45", "arrival24h": add_minutes_24h("21:45", dur),
                        "durationMinutes": dur, "distanceKm": road_km, "fare": round(max(280.0, road_km * 2.45)),
                        "availableSeats": 30, "amenities": "AC Sleeper,WiFi,Blanket,Charging",
                        "boardingPoints": f"{sc} Railway Junction", "droppingPoints": f"{dc} City Center",
                    },
                ]
    return out


def find_metro_route(conn: sqlite3.Connection, city_q: str, from_q: str, to_q: str):
    city = normalize_city(city_q).lower()
    st_rows = conn.execute("SELECT station_name FROM metro_stations WHERE LOWER(city)=?", (city,)).fetchall()
    names = [r["station_name"] for r in st_rows]
    if not names or not from_q or not to_q:
        return None

    def match_name(q):
        ql = q.strip().lower()
        for n in names:
            if n.lower() == ql:
                return n
        for n in names:
            if n.lower().startswith(ql):
                return n
        for n in names:
            if ql in n.lower():
                return n
        return None

    start, end = match_name(from_q), match_name(to_q)
    if not start or not end or start == end:
        return None

    edge_rows = conn.execute(
        "SELECT from_station, to_station, line_name, distance_m, travel_minutes FROM metro_edges WHERE LOWER(city)=?",
        (city,),
    ).fetchall()
    graph = {}
    for e in edge_rows:
        graph.setdefault(e["from_station"], []).append((e["to_station"], e["line_name"], int(e["distance_m"]), float(e["travel_minutes"])))

    dist = {start: 0.0}
    prev = {}
    pq = [(0.0, start, None)]
    visited = set()
    while pq:
        d, u, prev_line = heapq.heappop(pq)
        if u in visited:
            continue
        visited.add(u)
        if u == end:
            break
        for v, line, dm, tm in graph.get(u, []):
            penalty = 4.0 if (prev_line and prev_line != line) else 0.0
            nd = d + tm + penalty
            if nd < dist.get(v, 1e9):
                dist[v] = nd
                prev[v] = (u, line, dm, tm)
                heapq.heappush(pq, (nd, v, line))

    if end not in prev:
        return None

    path, edges = [end], []
    cur = end
    while cur in prev:
        u, line, dm, tm = prev[cur]
        edges.append((u, cur, line, dm, tm))
        path.append(u)
        cur = u
    path.reverse()
    edges.reverse()

    legs = []
    tot_m, tot_min, interchanges = 0, 0.0, 0
    if edges:
        cur_line, leg_start, leg_stops, leg_min = edges[0][2], edges[0][0], 0, 0.0
        for u, v, line, dm, tm in edges:
            tot_m += dm
            tot_min += tm
            if line != cur_line:
                legs.append({"lineName": cur_line, "fromStation": leg_start, "toStation": u, "stops": leg_stops, "minutes": round(leg_min, 1)})
                interchanges += 1
                cur_line, leg_start, leg_stops, leg_min = line, u, 1, tm
            else:
                leg_stops += 1
                leg_min += tm
        legs.append({"lineName": cur_line, "fromStation": leg_start, "toStation": path[-1], "stops": leg_stops, "minutes": round(leg_min, 1)})

    stops_count = len(path)
    fare = min(60.0, 10.0 + stops_count * 2.5)
    return {
        "city": normalize_city(city_q),
        "fromStation": start,
        "toStation": end,
        "totalStations": stops_count,
        "interchanges": interchanges,
        "estimatedMinutes": max(3, round(tot_min + interchanges * 4.0)),
        "distanceKm": round(tot_m / 1000.0, 1),
        "fare": round(fare, 2),
        "stationPath": path,
        "legs": legs,
    }


def estimate_cab(conn: sqlite3.Connection, from_l: str, to_l: str, vehicle: str, f_lat=0.0, f_lng=0.0, t_lat=0.0, t_lng=0.0):
    v = (vehicle or "SEDAN").strip().upper()
    if v == "AUTO":
        base, per_km, speed = 35.0, 13.0, 22.0
    elif v == "SUV":
        base, per_km, speed = 95.0, 22.0, 32.0
    elif v == "XL":
        base, per_km, speed = 120.0, 26.0, 32.0
    else:
        v = "SEDAN"
        base, per_km, speed = 60.0, 16.0, 28.0

    km = 12.5
    if f_lat and f_lng and t_lat and t_lng:
        km = max(1.8, round(haversine_km(f_lat, f_lng, t_lat, t_lng) * 1.25 * 10.0) / 10.0)
    elif from_l and to_l:
        s1 = search_stations(conn, from_l, 1)
        s2 = search_stations(conn, to_l, 1)
        if s1 and s2 and s1[0]["code"] != s2[0]["code"]:
            d = haversine_km(s1[0]["lat"], s1[0]["lng"], s2[0]["lat"], s2[0]["lng"])
            if d > 0:
                km = max(3.5, round(d * 1.22 * 10.0) / 10.0)

    dist_charge = round(km * per_km, 2)
    return {
        "fromLabel": from_l or "Origin Zone",
        "toLabel": to_l or "Destination Zone",
        "vehicleType": v,
        "distanceKm": km,
        "estimatedMinutes": max(8, round((km / speed) * 60)),
        "baseFare": base,
        "distanceCharge": dist_charge,
        "totalFare": round(base + dist_charge, 2),
        "pickupType": "Outstation Intercity Cab" if km > 45 else "Doorstep City Ride",
    }


def build_vacation_plan(conn: sqlite3.Connection, src_q: str, dst_q: str, days=3, budget="COMFORT", travelers=2, date_str=""):
    safe_days = max(1, min(10, int(days or 3)))
    safe_pax = max(1, min(12, int(travelers or 2)))
    tier = (budget or "COMFORT").strip().upper()
    s_st = search_stations(conn, src_q, 1)
    d_st = search_stations(conn, dst_q, 1)
    dst_q_lower = (dst_q or "").strip().lower()
    if dst_q_lower in ("goa", "panaji", "panjim"):
        dst_city, dst_state, dst_lat, dst_lng, dst_code = "Goa", "Goa", 15.2729, 73.9571, "MAO"
    else:
        dst_city = d_st[0]["city"] or d_st[0]["name"] if d_st else normalize_city(dst_q)
        dst_state = d_st[0]["state"] if d_st else "India"
        dst_lat = d_st[0]["lat"] if d_st else 12.9716
        dst_lng = d_st[0]["lng"] if d_st else 77.5946
        dst_code = d_st[0]["code"] if d_st else ""
    src_city = s_st[0]["city"] or s_st[0]["name"] if s_st else normalize_city(src_q)

    direct = search_direct_trains(conn, src_q, dst_q, date_str, False)
    interchanges = search_interchange_trains(conn, src_q, dst_q, date_str, False, 45, 480, 3) if not direct else []
    flights = search_flights(conn, src_city, dst_city)
    buses = search_buses(conn, src_q, dst_q)

    t_summary = {"directTrainCount": len(direct), "interchangeCount": len(interchanges), "flightCount": len(flights), "busCount": len(buses)}
    if direct:
        b = direct[0]
        t_pp = b["baseFare"] * (3.2 if tier == "LUXURY" else (1.0 if tier == "BACKPACKER" else 2.2))
        arr_sum = f"Train {b['number']} ({b['name']}) arrives {b['destName']} at {b['arrival24h']} • Check-in synced"
        t_summary.update({"recommendedMode": "DIRECT_TRAIN", "label": f"{b['number']} {b['name']}", "departure24h": b["departure24h"], "arrival24h": b["arrival24h"], "durationMinutes": b["durationMinutes"]})
    elif interchanges:
        ic = interchanges[0]
        t_pp = ic["totalBaseFare"] * (2.8 if tier == "LUXURY" else (1.0 if tier == "BACKPACKER" else 2.0))
        arr_sum = f"Connecting Train ({ic['leg1TrainNumber']} -> {ic['leg2TrainNumber']} via {ic['deboardName']}) arrives {ic['arriveArr24h']}"
        t_summary.update({"recommendedMode": "INTERCHANGE_TRAIN", "label": f"{ic['leg1TrainNumber']} -> {ic['deboardCode']} -> {ic['leg2TrainNumber']}", "departure24h": ic["boardDep24h"], "arrival24h": ic["arriveArr24h"], "durationMinutes": ic["totalDurationMinutes"]})
    elif flights:
        fl = flights[0]
        t_pp = fl["businessFare"] if tier == "LUXURY" else fl["economyFare"]
        arr_sum = f"Flight {fl['flightCode']} ({fl['airlineName']}) lands {fl['destIata']} at {fl['arrival24h']}"
        t_summary.update({"recommendedMode": "FLIGHT", "label": f"{fl['airlineName']} {fl['flightCode']}", "departure24h": fl["departure24h"], "arrival24h": fl["arrival24h"], "durationMinutes": fl["durationMinutes"]})
    elif buses:
        bs = buses[0]
        t_pp = bs["fare"]
        arr_sum = f"Bus {bs['operator']} arrives {bs['destCity']} at {bs['arrival24h']}"
        t_summary.update({"recommendedMode": "BUS", "label": f"{bs['operator']} ({bs['busType']})", "departure24h": bs["departure24h"], "arrival24h": bs["arrival24h"], "durationMinutes": bs["durationMinutes"]})
    else:
        t_pp = 650.0
        arr_sum = f"Arrive at {dst_city} Junction • Suggested Hotel Check-in: 12:00"
        t_summary.update({"recommendedMode": "CAB", "label": "Intercity Highway Cab", "departure24h": "07:00", "arrival24h": "12:00", "durationMinutes": 300})

    order = "ORDER BY price_per_night ASC" if tier == "BACKPACKER" else ("ORDER BY star_rating DESC, review_rating DESC" if tier == "LUXURY" else "ORDER BY review_rating DESC, price_per_night ASC")
    h_rows = conn.execute(
        f"SELECT * FROM hotels WHERE LOWER(city) LIKE ? OR UPPER(station_code)=? {order} LIMIT 18",
        (f"%{dst_city.lower()}%", dst_code.upper()),
    ).fetchall()
    rooms = [
        {
            "id": int(r["id"]), "name": r["name"], "city": r["city"], "location": r["location"], "landmark": r["landmark"],
            "distanceKm": float(r["distance_km"]), "starRating": int(r["star_rating"]), "reviewRating": float(r["review_rating"]),
            "reviewCount": int(r["review_count"]), "roomType": r["room_type"], "pricePerNight": float(r["price_per_night"]),
            "tax": float(r["tax"]), "amenities": r["amenities"], "availableRooms": int(r["available_rooms"]),
        }
        for r in h_rows
    ]
    if not rooms:
        sc = (dst_code or dst_city[:3]).upper()
        rooms = [
            {"id": 9001, "name": f"IRCTC Executive Retiring Suite - {dst_city}", "city": dst_city, "location": f"Platform 1 Concourse, {sc}", "landmark": f"{dst_city} Railway Station", "distanceKm": 0.2, "starRating": 3, "reviewRating": 4.3, "reviewCount": 420, "roomType": "AC Deluxe Retiring Room", "pricePerNight": 1450.0, "tax": 174.0, "amenities": "WiFi,AC,24h Check-in", "availableRooms": 6},
            {"id": 9002, "name": f"Grand Meridian Stay {dst_city}", "city": dst_city, "location": f"Station Road, {dst_city}", "landmark": f"Near {dst_city} Junction", "distanceKm": 1.6, "starRating": 4, "reviewRating": 4.5, "reviewCount": 890, "roomType": "Premier City View King", "pricePerNight": 3400.0, "tax": 408.0, "amenities": "Breakfast,WiFi,AC,Spa", "availableRooms": 9},
        ]

    p_rows = conn.execute(
        "SELECT * FROM tourist_places WHERE LOWER(city) LIKE ? OR LOWER(state)=? ORDER BY rating DESC, reviews_lakhs DESC LIMIT 16",
        (f"%{dst_city.lower()}%", dst_state.lower()),
    ).fetchall()
    places = [
        {
            "id": int(r["id"]), "name": r["name"], "city": r["city"], "state": r["state"], "category": r["category"],
            "significance": r["significance"], "rating": float(r["rating"]), "reviewsLakhs": float(r["reviews_lakhs"]),
            "entryFeeInr": int(r["entry_fee_inr"]), "visitHours": float(r["visit_hours"]),
            "weeklyOff": r["weekly_off"], "bestTime": r["best_time"],
        }
        for r in p_rows
    ]
    if not places:
        places = [
            {"id": 1, "name": f"{dst_city} Heritage Walk & Central Market", "city": dst_city, "state": dst_state, "category": "Heritage", "significance": "Cultural Hub", "rating": 4.5, "reviewsLakhs": 0.45, "entryFeeInr": 0, "visitHours": 2.0, "weeklyOff": "None", "bestTime": "Morning"},
            {"id": 2, "name": f"{dst_city} Botanical Garden & Viewpoint", "city": dst_city, "state": dst_state, "category": "Nature", "significance": "Scenic Spot", "rating": 4.4, "reviewsLakhs": 0.30, "entryFeeInr": 50, "visitHours": 2.0, "weeklyOff": "None", "bestTime": "Evening"},
        ]

    itinerary = []
    p_idx = 0
    for d in range(1, safe_days + 1):
        slots = []
        for t_slot in ("09:30 Morning", "14:00 Afternoon", "17:30 Evening"):
            tp = places[p_idx % len(places)]
            slots.append({"time": t_slot, "place": tp["name"], "category": tp["category"], "durationHrs": tp["visitHours"], "entryFeeInr": tp["entryFeeInr"], "rating": tp["rating"]})
            p_idx += 1
        title = "Arrival, Check-in & Highlights" if d == 1 else ("Heritage Finale & Return Boarding" if d == safe_days else f"Explore {dst_city} Sightseeing")
        itinerary.append({"day": d, "title": title, "slots": slots})

    nights = max(1, safe_days - 1)
    rooms_needed = math.ceil(safe_pax / 2.0)
    nightly = rooms[0]["pricePerNight"] + rooms[0]["tax"]
    rt_trans = round(t_pp * 2.0 * safe_pax, 2)
    h_tot = round(nightly * nights * rooms_needed, 2)
    fees = sum(p["entryFeeInr"] * safe_pax for p in places[: safe_days * 3])
    transit = round(safe_days * 550.0 * rooms_needed, 2)
    food = round(safe_days * (1400.0 if tier == "LUXURY" else (500.0 if tier == "BACKPACKER" else 850.0)) * safe_pax, 2)
    grand = round(rt_trans + h_tot + fees + transit + food, 2)

    return {
        "sourceCity": src_city, "destCity": dst_city, "destState": dst_state, "destLat": dst_lat, "destLng": dst_lng,
        "days": safe_days, "travelers": safe_pax, "budgetTier": tier, "travelDate": date_str or "",
        "arrivalSummary": arr_sum, "rooms": rooms, "places": places, "itinerary": itinerary,
        "localFoodTips": [f"Sample iconic {dst_city} local thali & street chaat near Station Road", f"Try regional filter coffee / masala chai at dusk in {dst_city}"],
        "budget": {
            "nights": nights, "roomsNeeded": rooms_needed, "roundTripTransport": rt_trans, "hotelStay": h_tot,
            "attractionFees": round(fees, 2), "localMetroAndCab": transit, "foodAndDining": food,
            "totalCost": grand, "perPersonCost": round(grand / safe_pax, 2),
        },
        "transport": t_summary,
    }


def format_booking_row(conn: sqlite3.Connection, r: sqlite3.Row):
    tc_row = conn.execute("SELECT * FROM trains_catalog WHERE number=?", (r["train_number"],)).fetchone()
    st = r["status"] or "CONFIRMED"
    wl = int(r["waiting_list_number"] or 0)
    lbl = f"WL/{wl}" if st == "WAITING" else st
    cls_str = r["ticket_class"] or "SLEEPER"
    cls_disp = CLASS_MULTIPLIERS.get(cls_str.upper(), (cls_str, 1.0))[0]
    age = int(r["passenger_age"] or 30)
    is_sen = bool(r["is_senior"])
    is_div = bool(r["is_divyang"])
    cat = "Divyangjan" if is_div else ("Senior Citizen" if is_sen else "Standard")
    conc = "50% Divyang Concession" if is_div else ("40% Senior Citizen Concession" if is_sen else "Regular Fare")
    return {
        "pnr": r["pnr"],
        "status": st,
        "statusLabel": lbl,
        "isActive": st != "CANCELLED",
        "waitingListNumber": wl,
        "quota": r["quota"] or "GN",
        "isTatkal": (r["quota"] or "GN") in ("TQ", "PT"),
        "fare": float(r["fare"] or 0.0),
        "refundAmount": float(r["refund_amount"] or 0.0),
        "cancellationFee": float(r["cancellation_fee"] or 0.0),
        "allocatedSeats": f"{cls_str[:2]}-12 (LB)",
        "seatCount": int(r["seat_count"] or 1),
        "ticketClass": cls_str,
        "classDisplayName": cls_disp,
        "concessionSummary": conc,
        "bookingTime": r["booking_time"] or "",
        "passenger": {
            "name": r["passenger_name"],
            "age": age,
            "category": cat,
            "isSenior": is_sen,
            "isDivyang": is_div,
            "disabilityCardNumber": r["disability_card"] or "",
        },
        "train": {
            "number": r["train_number"],
            "name": tc_row["name"] if tc_row else f"Express {r['train_number']}",
            "source": tc_row["source_name"] if tc_row else "Origin",
            "destination": tc_row["dest_name"] if tc_row else "Destination",
            "departureTime": tc_row["departure_24h"] if tc_row else "08:00",
            "arrivalTime": tc_row["arrival_24h"] if tc_row else "16:30",
            "availableSeats": 48,
            "trainType": tc_row["train_type"] if tc_row else "MAIL_EXPRESS",
        },
    }


def format_catalog_train_card(r: sqlite3.Row):
    total = int(r["total_seats"] or 180)
    avail = max(14, total // 3 + (sum(ord(c) for c in r["number"]) % 25))
    occ = max(5, min(92, round(((total - avail) / max(1, total)) * 100)))
    return {
        "number": r["number"],
        "name": r["name"],
        "source": r["source_name"],
        "destination": r["dest_name"],
        "departureTime": r["departure_24h"],
        "arrivalTime": r["arrival_24h"],
        "totalSeats": total,
        "availableSeats": min(total, avail),
        "occupancyPercent": occ,
        "baseFare": float(r["base_fare"] or 450.0),
        "trainType": r["train_type"] or "MAIL_EXPRESS",
        "trainTypeBadge": "🚆",
        "trainTypeDisplay": (r["train_type"] or "Mail / Express").replace("_", " ").title(),
    }


class handler(BaseHTTPRequestHandler):
    def _send(self, code: int, success: bool, message: str, data):
        payload = json.dumps({"success": success, "message": message, "data": data}).encode("utf-8")
        self.send_response(code)
        self.send_header("Content-Type", "application/json; charset=utf-8")
        self.send_header("Access-Control-Allow-Origin", "*")
        self.send_header("Access-Control-Allow-Methods", "GET, POST, OPTIONS")
        self.send_header("Access-Control-Allow-Headers", "Content-Type, Authorization")
        self.end_headers()
        self.wfile.write(payload)

    def _read_json(self) -> dict:
        try:
            length = int(self.headers.get("Content-Length", "0"))
        except Exception:
            length = 0
        if length <= 0:
            return {}
        raw = self.rfile.read(length).decode("utf-8", errors="ignore")
        try:
            return json.loads(raw) if raw.strip() else {}
        except Exception:
            return {}

    def do_OPTIONS(self):
        self.send_response(204)
        self.send_header("Access-Control-Allow-Origin", "*")
        self.send_header("Access-Control-Allow-Methods", "GET, POST, OPTIONS")
        self.send_header("Access-Control-Allow-Headers", "Content-Type, Authorization")
        self.end_headers()

    def _extract_route(self):
        parsed = urllib.parse.urlparse(self.path)
        path = parsed.path.rstrip("/") or "/"
        q = {k: v[0] for k, v in urllib.parse.parse_qs(parsed.query).items()}
        if path in ("/api/index", "/api/index.py") and "__vpath" in q:
            raw_v = q.pop("__vpath").split("?")[0].rstrip("/")
            path = raw_v or "/"
        return path, q

    def do_GET(self):
        path, q = self._extract_route()
        conn = get_db(writable=False)
        try:
            if path == "/api/stations/stats":
                st_c = conn.execute("SELECT COUNT(*) FROM stations").fetchone()[0]
                tr_c = conn.execute("SELECT COUNT(*) FROM trains_catalog").fetchone()[0]
                self._send(200, True, "Network catalog stats", {"stations": st_c, "trains": tr_c, "loaded": True})
                return

            if path == "/api/stations/search":
                matches = search_stations(conn, q.get("q", ""), int(q.get("limit", 15)))
                self._send(200, True, f"Found {len(matches)} station(s)", matches)
                return

            if path == "/api/trains/network-search":
                src, dst = q.get("source", ""), q.get("destination", "")
                if not src.strip() or not dst.strip():
                    self._send(400, False, "Source and destination are required.", None)
                    return
                strict = q.get("strictDay", "true").lower() != "false"
                inc_ic = q.get("includeInterchange", "true").lower() != "false"
                direct = search_direct_trains(conn, src, dst, q.get("date", ""), strict)
                relaxed = search_direct_trains(conn, src, dst, q.get("date", ""), False) if (not direct and strict) else direct
                interchanges = search_interchange_trains(
                    conn, src, dst, q.get("date", ""), strict, int(q.get("minLayover", 45)), int(q.get("maxLayover", 480)), 10
                ) if (inc_ic and len(direct) < 4) else []
                self._send(200, True, f"Found {len(direct)} direct and {len(interchanges)} interchange route(s)", {
                    "directTrains": direct, "allDayDirectCount": len(relaxed),
                    "interchangeRoutes": interchanges, "strictDay": strict,
                })
                return

            if re.match(r"^/api/trains/[^/]+/coaches/[^/]+/seats$", path):
                parts = path.split("/")
                layout = build_coach_layout(urllib.parse.unquote(parts[5]), q.get("classCode", ""))
                self._send(200, True, "Coach seat layout", layout)
                return

            if re.match(r"^/api/trains/[^/]+/coaches$", path):
                tnum = urllib.parse.unquote(path.split("/")[3]).upper()
                row = conn.execute("SELECT classes_csv, coach_composition FROM trains_catalog WHERE number=?", (tnum,)).fetchone()
                classes_csv = row["classes_csv"] if row else "2S,SL,3A,2A,1A"
                rake = row["coach_composition"] if row else "LOCO - EOG - D1-D2 - S1-S4 - B1-B3 - A1 - H1 - SLR"
                coaches = []
                for code in classes_csv.split(","):
                    c = code.strip().upper()
                    if c not in COACH_CLASS_SPECS:
                        continue
                    cnt = 1 if c in ("1A", "EC") else (4 if c == "SL" else (3 if c in ("3A", "CC") else 2))
                    pref = {"1A": "H", "2A": "A", "3A": "B", "3E": "M", "CC": "C", "EC": "E", "SL": "S", "2S": "D"}.get(c, "D")
                    for idx in range(1, cnt + 1):
                        coaches.append({"coachId": f"{pref}{idx}", "classCode": c, "className": COACH_CLASS_SPECS[c][0]})
                self._send(200, True, "Train coach composition", {"trainNumber": tnum, "coachComposition": rake, "coaches": coaches})
                return

            if path == "/api/trains/search":
                direct = search_direct_trains(conn, q.get("source", ""), q.get("destination", ""), q.get("date", ""), False)
                cards = [format_catalog_train_card(conn.execute("SELECT * FROM trains_catalog WHERE number=?", (d["number"],)).fetchone()) for d in direct[:25]]
                self._send(200, True, f"Found {len(cards)} train(s)", cards)
                return

            if path == "/api/trains/station":
                codes = resolve_station_codes(conn, q.get("q", ""))
                if not codes:
                    self._send(200, True, "Found 0 train(s)", [])
                    return
                ph = ",".join("?" for _ in codes)
                rows = conn.execute(f"SELECT DISTINCT tc.* FROM train_stops ts JOIN trains_catalog tc ON tc.number=ts.train_number WHERE ts.station_code IN ({ph}) LIMIT 30", codes).fetchall()
                self._send(200, True, f"Found {len(rows)} train(s)", [format_catalog_train_card(r) for r in rows])
                return

            if path == "/api/trains/fare":
                tnum = q.get("trainNumber", "")
                row = conn.execute("SELECT base_fare FROM trains_catalog WHERE number=?", (tnum,)).fetchone()
                base = float(row["base_fare"]) if row else 520.0
                cls_key = (q.get("ticketClass") or "SL").upper()
                _, mult = CLASS_MULTIPLIERS.get(cls_key, ("Sleeper", 1.0))
                seats = max(1, int(q.get("seats", 1)))
                age = max(1, int(q.get("age", 30)))
                quota = (q.get("quota") or "GN").upper()
                raw_total = round(base * mult * seats, 2)
                surge = round(raw_total * (0.30 if quota in ("TQ", "PT") else 0.0), 2)
                disc = round(raw_total * (0.50 if q.get("disabilityCard") else (0.40 if age >= 60 else 0.0)), 2)
                final = round(max(50.0, raw_total + surge - disc), 2)
                self._send(200, True, "Fare estimate", {
                    "baseFareTotal": raw_total, "quotaSurcharge": surge, "concessionDiscount": disc, "finalFare": final
                })
                return

            if path.endswith("/schedule") and path.startswith("/api/trains/"):
                tnum = urllib.parse.unquote(path.split("/")[3]).upper()
                tr = conn.execute("SELECT * FROM trains_catalog WHERE number=?", (tnum,)).fetchone()
                stops = conn.execute("SELECT * FROM train_stops WHERE train_number=? ORDER BY stop_number ASC", (tnum,)).fetchall()
                self._send(200, True, f"Schedule for {tnum}", {
                    "trainNumber": tnum,
                    "trainName": tr["name"] if tr else f"Train {tnum}",
                    "totalDistanceKm": int(tr["distance_km"]) if tr else 0,
                    "stops": [
                        {
                            "stopNumber": int(s["stop_number"]), "stationCode": s["station_code"], "stationName": s["station_name"],
                            "arrivalTime": s["arrival_24h"] or "--", "departureTime": s["departure_24h"] or "--",
                            "haltMinutes": int(s["halt_minutes"] or 2), "distanceKm": int(s["distance_km"] or 0), "dayNumber": int(s["day_number"] or 1),
                        }
                        for s in stops
                    ],
                })
                return

            if path.endswith("/live") and path.startswith("/api/trains/"):
                tnum = urllib.parse.unquote(path.split("/")[3]).upper()
                tr = conn.execute("SELECT * FROM trains_catalog WHERE number=?", (tnum,)).fetchone()
                stops = conn.execute("SELECT * FROM train_stops WHERE train_number=? ORDER BY stop_number ASC", (tnum,)).fetchall()
                prog = max(0, min(100, int(q.get("progress", 45))))
                idx = min(len(stops) - 1, max(0, int((prog / 100.0) * max(0, len(stops) - 1)))) if stops else 0
                cur = stops[idx] if stops else None
                nxt = stops[min(len(stops) - 1, idx + 1)] if stops else None
                def fmt_s(s):
                    return None if not s else {"stopNumber": int(s["stop_number"]), "stationCode": s["station_code"], "stationName": s["station_name"], "arrivalTime": s["arrival_24h"] or "--", "departureTime": s["departure_24h"] or "--", "haltMinutes": int(s["halt_minutes"] or 2), "distanceKm": int(s["distance_km"] or 0), "dayNumber": int(s["day_number"] or 1)}
                self._send(200, True, "Live status", {
                    "trainNumber": tnum, "trainName": tr["name"] if tr else f"Train {tnum}",
                    "totalDistanceKm": int(tr["distance_km"]) if tr else 0, "stopCount": len(stops),
                    "status": f"Running On Time near {cur['station_name']} ({cur['station_code']})" if cur else "On Time",
                    "progress": prog, "currentStop": fmt_s(cur), "nextStop": fmt_s(nxt),
                })
                return

            if path.endswith("/waiting-list") and path.startswith("/api/trains/"):
                tnum = urllib.parse.unquote(path.split("/")[3]).upper()
                rows = conn.execute("SELECT * FROM bookings WHERE train_number=? AND status='WAITING' ORDER BY waiting_list_number ASC LIMIT 25", (tnum,)).fetchall()
                self._send(200, True, f"Waiting list for {tnum}", [format_booking_row(conn, r) for r in rows])
                return

            if path == "/api/trains":
                tfilter = (q.get("type") or "").upper()
                if tfilter and tfilter != "ALL":
                    rows = conn.execute("SELECT * FROM trains_catalog WHERE UPPER(train_type)=? LIMIT 40", (tfilter,)).fetchall()
                else:
                    rows = conn.execute("SELECT * FROM trains_catalog ORDER BY distance_km DESC LIMIT 40").fetchall()
                self._send(200, True, "Catalog trains", [format_catalog_train_card(r) for r in rows])
                return

            if path.startswith("/api/trains/"):
                tnum = urllib.parse.unquote(path.split("/")[3]).upper()
                r = conn.execute("SELECT * FROM trains_catalog WHERE number=?", (tnum,)).fetchone()
                if r:
                    self._send(200, True, "Train details", format_catalog_train_card(r))
                else:
                    self._send(404, False, f"Train not found: {tnum}", None)
                return

            if path == "/api/bookings":
                st = (q.get("status") or "").upper()
                trn = q.get("trainNumber", "")
                if st and st != "ALL":
                    rows = conn.execute("SELECT * FROM bookings WHERE UPPER(status)=? ORDER BY booking_time DESC LIMIT 40", (st,)).fetchall()
                elif trn:
                    rows = conn.execute("SELECT * FROM bookings WHERE train_number=? ORDER BY booking_time DESC LIMIT 40", (trn,)).fetchall()
                else:
                    rows = conn.execute("SELECT * FROM bookings ORDER BY booking_time DESC LIMIT 40").fetchall()
                self._send(200, True, "Booking history", [format_booking_row(conn, r) for r in rows])
                return

            if path.endswith("/refund-preview") and path.startswith("/api/bookings/"):
                pnr = urllib.parse.unquote(path.split("/")[3])
                r = conn.execute("SELECT fare FROM bookings WHERE pnr=?", (pnr,)).fetchone()
                if not r:
                    self._send(404, False, f"PNR not found: {pnr}", None)
                    return
                hours = max(0.0, float(q.get("hours", 72.0)))
                fare = float(r["fare"])
                fee = 120.0 if hours >= 48 else (round(fare * 0.25, 2) if hours >= 12 else round(fare * 0.50, 2))
                ref = round(max(0.0, fare - fee), 2)
                self._send(200, True, "Refund preview", {"refundAmount": ref, "cancellationFee": fee, "policyNote": f"Tier evaluated at {hours:.0f}h prior"})
                return

            if path.startswith("/api/bookings/"):
                pnr = urllib.parse.unquote(path.split("/")[3])
                r = conn.execute("SELECT * FROM bookings WHERE pnr=?", (pnr,)).fetchone()
                if not r:
                    self._send(404, False, f"Booking not found: {pnr}", None)
                else:
                    self._send(200, True, "Booking details", format_booking_row(conn, r))
                return

            if path in ("/api/flights", "/api/flights/search"):
                res = search_flights(conn, q.get("source", ""), q.get("destination", ""))
                self._send(200, True, f"Found {len(res)} flight(s)", res)
                return

            if path in ("/api/buses", "/api/buses/search"):
                res = search_buses(conn, q.get("source", ""), q.get("destination", ""))
                self._send(200, True, f"Found {len(res)} bus(es)", res)
                return

            if path == "/api/metro/cities":
                rows = conn.execute("SELECT DISTINCT city FROM metro_stations ORDER BY city").fetchall()
                self._send(200, True, "Metro cities", [r[0] for r in rows])
                return

            if path == "/api/metro/stations":
                city = normalize_city(q.get("city", "")).lower()
                rows = conn.execute("SELECT station_name, lines_csv, layout FROM metro_stations WHERE LOWER(city)=? ORDER BY station_name", (city,)).fetchall()
                self._send(200, True, "Metro stations", [{"name": r["station_name"], "lines": r["lines_csv"], "layout": r["layout"]} for r in rows])
                return

            if path == "/api/metro/route":
                res = find_metro_route(conn, q.get("city", ""), q.get("from", ""), q.get("to", ""))
                if not res:
                    self._send(404, False, "No metro path found between selected stations.", None)
                else:
                    self._send(200, True, "Metro shortest path", res)
                return

            if path == "/api/cab/estimate":
                est = estimate_cab(
                    conn, q.get("from", ""), q.get("to", ""), q.get("vehicle", "SEDAN"),
                    float(q.get("fromLat", 0) or 0), float(q.get("fromLng", 0) or 0),
                    float(q.get("toLat", 0) or 0), float(q.get("toLng", 0) or 0),
                )
                self._send(200, True, "Cab fare estimate", est)
                return

            if path == "/api/vacation/plan":
                plan = build_vacation_plan(
                    conn, q.get("source", "Bengaluru"), q.get("destination", "Goa"),
                    int(q.get("days", 3)), q.get("budget", "COMFORT"), int(q.get("travelers", 2)), q.get("date", ""),
                )
                self._send(200, True, f"Vacation plan generated for {plan['destCity']}", plan)
                return

            if path == "/api/multimodal/compare":
                src, dst = q.get("source", "Bengaluru"), q.get("destination", "Chennai")
                dt = search_direct_trains(conn, src, dst, "", False)
                ic = search_interchange_trains(conn, src, dst, "", False, 45, 480, 4) if not dt else []
                fl = search_flights(conn, src, dst)
                bs = search_buses(conn, src, dst)
                cab = estimate_cab(conn, src, dst, "SEDAN")
                self._send(200, True, "Mode comparison", {
                    "source": src, "destination": dst,
                    "directTrainCount": len(dt), "interchangeCount": len(ic), "flightCount": len(fl), "busCount": len(bs),
                    "bestDirectTrain": dt[0] if dt else None, "bestInterchange": ic[0] if ic else None,
                    "bestFlight": fl[0] if fl else None, "bestBus": bs[0] if bs else None, "cabEstimate": cab,
                })
                return

            if path == "/api/multimodal/bookings":
                mode = (q.get("mode") or "").upper()
                rows = conn.execute(
                    "SELECT * FROM multimodal_bookings WHERE (? = '' OR UPPER(mode)=?) ORDER BY created_at DESC LIMIT 40",
                    (mode, mode),
                ).fetchall()
                self._send(200, True, "Multi-modal bookings", [
                    {
                        "bookingRef": r["booking_ref"], "mode": r["mode"], "title": r["title"],
                        "source": r["source"], "destination": r["destination"], "travelDate": r["travel_date"],
                        "passengerName": r["passenger_name"], "fare": float(r["fare"]), "status": r["status"], "createdAt": r["created_at"],
                    }
                    for r in rows
                ])
                return

            if path == "/api/ai/feed":
                self._send(200, True, "AI Activity Feed", AI_FEED_SEED)
                return

            if path == "/api/ai/status":
                self._send(200, True, "Swarm status", {"active": True, "mode": "NORMAL"})
                return

            self._send(404, False, f"Unknown API route: {path}", None)
        finally:
            conn.close()

    def do_POST(self):
        path, q = self._extract_route()
        body = self._read_json()
        conn = get_db(writable=True)
        try:
            if path == "/api/bookings":
                if body.get("simulateFailure"):
                    self._send(400, False, "Payment gateway declined transaction (simulated failure).", None)
                    return
                tnum = str(body.get("trainNumber") or "12138").strip()
                pax = str(body.get("passengerName") or "Guest Passenger").strip()
                age = int(body.get("passengerAge") or 30)
                seats = max(1, int(body.get("seatCount") or 1))
                tcls = str(body.get("ticketClass") or "SLEEPER").upper()
                quota = str(body.get("quota") or "GN").upper()
                card = str(body.get("disabilityCard") or "").strip()
                is_sen = 1 if age >= 60 else 0
                is_div = 1 if card else 0
                tr = conn.execute("SELECT base_fare FROM trains_catalog WHERE number=?", (tnum,)).fetchone()
                base = float(tr["base_fare"]) if tr else 540.0
                _, mult = CLASS_MULTIPLIERS.get(tcls, ("Sleeper", 1.0))
                fare = round(base * mult * seats * (0.5 if is_div else (0.6 if is_sen else 1.0)), 2)
                pnr = f"PNR-{int(datetime.utcnow().timestamp()) % 900000 + 100000}"
                now_s = datetime.utcnow().strftime("%Y-%m-%d %H:%M:%S")
                conn.execute(
                    """
                    INSERT INTO bookings (pnr, passenger_name, passenger_age, is_senior, train_number, seat_count,
                        ticket_class, fare, booking_time, status, waiting_list_number, quota, refund_amount, cancellation_fee, is_divyang, disability_card)
                    VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, 'CONFIRMED', 0, ?, 0, 0, ?, ?)
                    """,
                    (pnr, pax, age, is_sen, tnum, seats, tcls, fare, now_s, quota, is_div, card),
                )
                conn.commit()
                r = conn.execute("SELECT * FROM bookings WHERE pnr=?", (pnr,)).fetchone()
                self._send(201, True, "Booking confirmed!", format_booking_row(conn, r))
                return

            if path.endswith("/cancel") and path.startswith("/api/bookings/"):
                pnr = urllib.parse.unquote(path.split("/")[3])
                r = conn.execute("SELECT * FROM bookings WHERE pnr=?", (pnr,)).fetchone()
                if not r:
                    self._send(404, False, f"PNR not found: {pnr}", None)
                    return
                fare = float(r["fare"])
                fee = min(fare, 120.0)
                ref = round(max(0.0, fare - fee), 2)
                conn.execute("UPDATE bookings SET status='CANCELLED', refund_amount=?, cancellation_fee=? WHERE pnr=?", (ref, fee, pnr))
                conn.commit()
                r2 = conn.execute("SELECT * FROM bookings WHERE pnr=?", (pnr,)).fetchone()
                self._send(200, True, "Booking cancelled successfully", format_booking_row(conn, r2))
                return

            if path in ("/api/flights/book", "/api/buses/book", "/api/metro/book", "/api/cab/book", "/api/vacation/book-room"):
                mode_map = {
                    "/api/flights/book": ("FLIGHT", f"{body.get('airlineName','Flight')} {body.get('flightCode','')} ({body.get('cabinClass','Economy')})", "e-Boarding Pass issued"),
                    "/api/buses/book": ("BUS", f"{body.get('operator','Bus')} [{body.get('busId','RTC')}] Seats: {body.get('seats','L1')}", "Bus Ticket confirmed"),
                    "/api/metro/book": ("METRO", f"{body.get('city','City')} Metro QR Pass", "Metro QR Ticket issued"),
                    "/api/cab/book": ("CAB", f"{body.get('vehicleType','SEDAN')} Cab Ride", "Cab Ride confirmed (OTP: 4829)"),
                    "/api/vacation/book-room": ("HOTEL", f"{body.get('hotelName','Hotel')} ({body.get('roomType','Deluxe')}, {body.get('nights',2)}N)", "Hotel Room confirmed"),
                }
                mode, title, ok_prefix = mode_map[path]
                ref = f"{mode[:3]}-{int(datetime.utcnow().timestamp()) % 900000 + 100000}"
                now_s = datetime.utcnow().strftime("%Y-%m-%d %H:%M:%S")
                src = str(body.get("source") or body.get("from") or body.get("city") or "")
                dst = str(body.get("destination") or body.get("to") or body.get("city") or "")
                fare = float(body.get("fare") or 500.0)
                dt = str(body.get("travelDate") or body.get("checkInDate") or "")
                pax = str(body.get("passengerName") or "Guest Traveler")
                conn.execute(
                    "INSERT INTO multimodal_bookings (booking_ref, mode, title, source, destination, travel_date, passenger_name, details_json, fare, status, created_at) VALUES (?,?,?,?,?,?,?,?,?,'CONFIRMED',?)",
                    (ref, mode, title.strip(), src, dst, dt, pax, json.dumps(body), fare, now_s),
                )
                conn.commit()
                self._send(201, True, f"{ok_prefix}: {ref}", {
                    "bookingRef": ref, "mode": mode, "title": title.strip(), "source": src, "destination": dst,
                    "travelDate": dt, "passengerName": pax, "fare": fare, "status": "CONFIRMED", "createdAt": now_s,
                })
                return

            if path == "/api/ai/rush":
                tnum = q.get("trainNumber") or body.get("trainNumber") or "12138"
                cnt = int(q.get("count") or body.get("count") or 24)
                self._send(200, True, f"⚡ 10:00 AM TATKAL RUSH SIMULATED! {cnt} AI requests evaluated for {tnum}.", {"trainNumber": tnum, "botCount": cnt, "quota": "TATKAL"})
                return

            if path == "/api/ai/toggle":
                mode = q.get("mode") or body.get("mode") or "NORMAL"
                self._send(200, True, f"Swarm mode updated to {mode}", {"active": True, "mode": mode})
                return

            if path == "/api/ai/disha":
                msg = (body.get("message") or q.get("message") or "").strip()
                ml = msg.lower()
                pnr_m = re.search(r"PNR-\d+", msg, re.I)
                if pnr_m:
                    r = conn.execute("SELECT * FROM bookings WHERE UPPER(pnr)=?", (pnr_m.group(0).upper(),)).fetchone()
                    if r:
                        reply = f"PNR {r['pnr']}: {r['status']} for {r['passenger_name']} on train {r['train_number']} ({r['ticket_class']}, ₹{r['fare']})."
                        action, act_data = "SHOW_PNR", r["pnr"]
                    else:
                        reply, action, act_data = f"No booking found matching {pnr_m.group(0)}.", "NONE", ""
                elif "vacation" in ml or "hotel" in ml or "trip" in ml:
                    reply, action, act_data = "Opening the interactive Vacation Planner with real hotel rooms, tourist places & synchronized rail routes.", "OPEN_VACATION", ""
                elif "metro" in ml:
                    reply, action, act_data = "Opening Metro route planner (Bengaluru Namma Metro Purple, Green & Yellow lines + 10+ cities).", "OPEN_METRO", ""
                elif "flight" in ml:
                    reply, action, act_data = "Switching to Flights so you can compare 1,373+ domestic sectors.", "OPEN_FLIGHTS", ""
                else:
                    reply = "Ask DISHA 2.0 ready on Vercel! Ask me about train routes across 8,990 stations, coach 3D interiors, PNR status, metro lines, flights, cabs, or vacation itineraries."
                    action, act_data = "NONE", ""
                self._send(200, True, "Ask DISHA Response", {"reply": reply, "actionType": action, "actionData": act_data})
                return

            self._send(404, False, f"Unknown POST endpoint: {path}", None)
        finally:
            conn.close()
