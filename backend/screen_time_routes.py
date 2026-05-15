from flask import Blueprint, request, jsonify
import sqlite3, json, os
from datetime import datetime, timedelta

screen_time_bp = Blueprint("screen_time", __name__)

DB_PATH = os.path.join(os.path.dirname(__file__), "placement_app.db")


# ── Reuse auth helper from app.py ─────────────────────────────────────
def get_db():
    conn = sqlite3.connect(DB_PATH)
    conn.row_factory = sqlite3.Row
    return conn

def get_user_from_token(token):
    if not token: return None
    conn = get_db()
    user = conn.execute("SELECT * FROM users WHERE token=?", (token,)).fetchone()
    conn.close(); return user

def require_auth(req):
    auth = req.headers.get("Authorization","")
    if not auth.startswith("Bearer "):
        return None, (jsonify({"error":"Missing Authorization header"}), 401)
    user = get_user_from_token(auth[7:])
    if not user:
        return None, (jsonify({"error":"Invalid token"}), 401)
    return user, None


# ── Create tables ─────────────────────────────────────────────────────
def init_screen_time_tables():
    conn = get_db()
    c = conn.cursor()

    # One record per sync (snapshot of current day's usage)
    c.execute("""CREATE TABLE IF NOT EXISTS screen_time_syncs (
        id          INTEGER PRIMARY KEY AUTOINCREMENT,
        user_id     INTEGER NOT NULL,
        sync_date   TEXT NOT NULL,
        synced_at   TEXT NOT NULL,
        total_min   INTEGER DEFAULT 0,
        dist_min    INTEGER DEFAULT 0,
        prod_min    INTEGER DEFAULT 0,
        active_app  TEXT,
        apps_json   TEXT,
        week_json   TEXT,
        FOREIGN KEY (user_id) REFERENCES users(id))""")

    conn.commit(); conn.close()
    print("✅ Screen time tables ready")

init_screen_time_tables()

@screen_time_bp.route("/screen-time/sync", methods=["POST"])
def sync():
    user, err = require_auth(request)
    if err: return err

    data = request.get_json(silent=True) or {}
    sync_date  = data.get("date", datetime.now().strftime("%Y-%m-%d"))
    apps       = data.get("apps", [])
    week       = data.get("week", [])
    active_app = data.get("active_app", {})

    # Calculate totals from apps list
    total_min = sum(a.get("minutes_used",0) for a in apps)
    dist_min  = sum(a.get("minutes_used",0) for a in apps if a.get("category")=="DISTRACTION")
    prod_min  = sum(a.get("minutes_used",0) for a in apps if a.get("category")=="PRODUCTIVE")

    now = datetime.now().isoformat()
    conn = get_db()

    # Upsert — replace today's record if it exists, insert if not
    existing = conn.execute(
        "SELECT id FROM screen_time_syncs WHERE user_id=? AND sync_date=?",
        (user["id"], sync_date)).fetchone()

    if existing:
        conn.execute("""UPDATE screen_time_syncs
            SET synced_at=?, total_min=?, dist_min=?, prod_min=?,
                active_app=?, apps_json=?, week_json=?
            WHERE id=?""",
            (now, total_min, dist_min, prod_min,
             json.dumps(active_app), json.dumps(apps), json.dumps(week),
             existing["id"]))
    else:
        conn.execute("""INSERT INTO screen_time_syncs
            (user_id, sync_date, synced_at, total_min, dist_min, prod_min,
             active_app, apps_json, week_json)
            VALUES (?,?,?,?,?,?,?,?,?)""",
            (user["id"], sync_date, now, total_min, dist_min, prod_min,
             json.dumps(active_app), json.dumps(apps), json.dumps(week)))

    conn.commit(); conn.close()
    return jsonify({"synced": True, "date": sync_date,
                    "total_min": total_min, "dist_min": dist_min})

@screen_time_bp.route("/screen-time/today", methods=["GET"])
def today():
    user, err = require_auth(request)
    if err: return err

    today_str = datetime.now().strftime("%Y-%m-%d")
    conn = get_db()
    row = conn.execute(
        "SELECT * FROM screen_time_syncs WHERE user_id=? AND sync_date=? ORDER BY synced_at DESC LIMIT 1",
        (user["id"], today_str)).fetchone()
    conn.close()

    if not row:
        return jsonify({"date": today_str, "total_min": 0, "dist_min": 0,
                        "prod_min": 0, "apps": [], "active_app": {}})

    return jsonify({
        "date":       row["sync_date"],
        "total_min":  row["total_min"],
        "dist_min":   row["dist_min"],
        "prod_min":   row["prod_min"],
        "synced_at":  row["synced_at"],
        "active_app": json.loads(row["active_app"] or "{}"),
        "apps":       json.loads(row["apps_json"]  or "[]"),
    })

@screen_time_bp.route("/screen-time/week", methods=["GET"])
def week():
    user, err = require_auth(request)
    if err: return err

    today = datetime.now()
    result = []

    conn = get_db()
    for i in range(7):
        day  = today - timedelta(days=i)
        date = day.strftime("%Y-%m-%d")
        label = "Today" if i==0 else ("Yesterday" if i==1 else day.strftime("%a"))

        row = conn.execute(
            "SELECT * FROM screen_time_syncs WHERE user_id=? AND sync_date=? ORDER BY synced_at DESC LIMIT 1",
            (user["id"], date)).fetchone()

        result.append({
            "date":      date,
            "label":     label,
            "days_ago":  i,
            "total_min": row["total_min"] if row else 0,
            "dist_min":  row["dist_min"]  if row else 0,
            "prod_min":  row["prod_min"]  if row else 0,
        })
    conn.close()

    # Calculate weekly averages
    synced_days  = [r for r in result if r["total_min"] > 0]
    avg_total    = round(sum(r["total_min"] for r in synced_days) / max(len(synced_days),1))
    avg_dist     = round(sum(r["dist_min"]  for r in synced_days) / max(len(synced_days),1))

    return jsonify({"days": result, "avg_total_min": avg_total, "avg_dist_min": avg_dist})

@screen_time_bp.route("/screen-time/insights", methods=["GET"])
def insights():
    user, err = require_auth(request)
    if err: return err

    today = datetime.now()
    conn  = get_db()

    # Pull last 7 days of data
    rows = []
    for i in range(7):
        date = (today - timedelta(days=i)).strftime("%Y-%m-%d")
        row  = conn.execute(
            "SELECT * FROM screen_time_syncs WHERE user_id=? AND sync_date=? ORDER BY synced_at DESC LIMIT 1",
            (user["id"], date)).fetchone()
        if row: rows.append(row)
    conn.close()

    if not rows:
        return jsonify({"message": "Not enough data yet. Keep the app open for a few days.",
                        "recommendations": []})

    avg_total_min = sum(r["total_min"] for r in rows) / len(rows)
    avg_dist_min  = sum(r["dist_min"]  for r in rows) / len(rows)
    avg_prod_min  = sum(r["prod_min"]  for r in rows) / len(rows)
    dist_pct      = round(avg_dist_min / max(avg_total_min, 1) * 100)

    recommendations = []

    if avg_dist_min > 180:
        recommendations.append({
            "type":    "warning",
            "title":   "High distraction time",
            "message": f"You spend {int(avg_dist_min)} min/day on distraction apps. "
                       f"Try setting a 60-minute daily limit in Digital Wellbeing."
        })
    elif avg_dist_min > 90:
        recommendations.append({
            "type":    "caution",
            "title":   "Moderate distraction time",
            "message": f"{int(avg_dist_min)} min/day on distracting apps. "
                       f"Consider using Focus Mode during study hours."
        })
    else:
        recommendations.append({
            "type":    "good",
            "title":   "Low distraction time",
            "message": f"Great discipline — only {int(avg_dist_min)} min/day on distraction apps."
        })

    if avg_prod_min < 30:
        recommendations.append({
            "type":    "warning",
            "title":   "Low productive screen time",
            "message": "Less than 30 min/day on learning apps. "
                       "Install LeetCode or Coursera and use them during study time."
        })

    if avg_total_min > 480:
        recommendations.append({
            "type":    "warning",
            "title":   "Very high total screen time",
            "message": f"Averaging {int(avg_total_min//60)}h {int(avg_total_min%60)}m/day. "
                       f"Enable grayscale mode at night to reduce usage."
        })

    return jsonify({
        "avg_total_min":  round(avg_total_min),
        "avg_dist_min":   round(avg_dist_min),
        "avg_prod_min":   round(avg_prod_min),
        "dist_percentage":dist_pct,
        "days_analysed":  len(rows),
        "recommendations":recommendations,
    })