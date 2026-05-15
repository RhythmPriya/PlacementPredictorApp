from flask import Flask, request, jsonify
import joblib, numpy as np, os, json, hashlib, secrets, sqlite3
from datetime import datetime

app = Flask(__name__)

from screen_time_routes import screen_time_bp
app.register_blueprint(screen_time_bp)

BASE_DIR   = os.path.dirname(__file__)
MODEL_PATH = os.path.join(BASE_DIR, "placement_model.pkl")
SCALER_PATH = os.path.join(BASE_DIR, "scaler.pkl")
DB_PATH    = os.path.join(BASE_DIR, "placement_app.db")

# ── Load ML model ──────────────────────────────────────────
try:
    model = joblib.load(MODEL_PATH)
    print("✅ Model loaded")
except FileNotFoundError:
    model = None
    print("❌ model not found")

try:
    scaler = joblib.load(SCALER_PATH)
    print("✅ Scaler loaded")
except FileNotFoundError:
    print("❌ scaler.pkl not found")
    scaler = None

# ── Database ────────────────────────────────────────────────
def get_db():
    conn = sqlite3.connect(DB_PATH)
    conn.row_factory = sqlite3.Row
    return conn

def init_db():
    conn = get_db()
    c = conn.cursor()

    c.execute("""CREATE TABLE IF NOT EXISTS users (
        id INTEGER PRIMARY KEY AUTOINCREMENT,
        name TEXT NOT NULL,
        email TEXT NOT NULL UNIQUE,
        password TEXT NOT NULL,
        token TEXT,
        created_at TEXT NOT NULL)""")

    # Academic profile — one row per user, updated in place
    c.execute("""CREATE TABLE IF NOT EXISTS academic_profiles (
        id INTEGER PRIMARY KEY AUTOINCREMENT,
        user_id INTEGER NOT NULL UNIQUE,
        class10_pct REAL DEFAULT 0,
        class12_pct REAL DEFAULT 0,
        cgpa REAL DEFAULT 0,
        leetcode_rating REAL DEFAULT 0,
        updated_at TEXT NOT NULL,
        FOREIGN KEY (user_id) REFERENCES users(id))""")

    # Predictions table — now includes cgpa, leetcode_rating, class10, class12
    c.execute("""CREATE TABLE IF NOT EXISTS predictions (
        id              INTEGER PRIMARY KEY AUTOINCREMENT,
        user_id         INTEGER NOT NULL,
        prediction      TEXT NOT NULL,
        probability     REAL NOT NULL,
        instagram_time  REAL, whatsapp_time REAL, total_screen REAL,
        app_frequency   INTEGER, dsa_hours REAL,
        aptitude_score  REAL, mock_rating REAL,
        leetcode_rating REAL DEFAULT 0,
        class10_pct     REAL DEFAULT 0,
        class12_pct     REAL DEFAULT 0,
        strengths TEXT, weaknesses TEXT, suggestions TEXT,
        created_at TEXT NOT NULL,
        FOREIGN KEY (user_id) REFERENCES users(id))""")

    # Migration: add new columns to existing predictions table if upgrading
    for col, dtype in [("cgpa","REAL"), ("leetcode_rating","REAL"),
                       ("class10_pct","REAL"), ("class12_pct","REAL")]:
        try:
            c.execute(f"ALTER TABLE predictions ADD COLUMN {col} {dtype} DEFAULT 0")
        except sqlite3.OperationalError:
            pass  

    conn.commit(); conn.close()
    print("✅ Database ready →", DB_PATH)

init_db()

# ── Auth helpers ────────────────────────────────────────────
def hash_password(p): return hashlib.sha256(p.encode()).hexdigest()
def generate_token(): return secrets.token_hex(32)

def get_user_from_token(token):
    if not token: return None
    conn = get_db()
    user = conn.execute("SELECT * FROM users WHERE token=?", (token,)).fetchone()
    conn.close(); return user

def require_auth(req):
    auth = req.headers.get("Authorization", "")
    if not auth.startswith("Bearer "):
        return None, (jsonify({"error": "Missing Authorization header. Use: Bearer <token>"}), 401)
    user = get_user_from_token(auth[7:])
    if not user:
        return None, (jsonify({"error": "Invalid token. Please log in again."}), 401)
    return user, None

# ── Insights generator (updated with CGPA and LeetCode) ─────
def generate_insights(data, prediction, probability):
    strengths, weaknesses, suggestions = [], [], []

    instagram = data["instagram_time"]
    whatsapp  = data["whatsapp_time"]
    dsa       = data["dsa_hours"]
    aptitude  = data["aptitude_score"]
    mock      = data["mock_rating"]
    screen    = data["total_screen"]
    cgpa      = data.get("cgpa", 0)
    lc        = data.get("leetcode_rating", 0)
    c10       = data.get("class10_pct", 0)
    c12       = data.get("class12_pct", 0)

    # Strengths
    if dsa >= 15:    strengths.append(f"Strong DSA practice ({dsa:.0f} hrs/week) — great for coding rounds.")
    elif dsa >= 8:   strengths.append(f"Decent DSA hours ({dsa:.0f} hrs/week).")
    if aptitude >= 70: strengths.append(f"High aptitude score ({aptitude:.0f}%) — will clear written tests easily.")
    elif aptitude >= 55: strengths.append(f"Above-average aptitude score ({aptitude:.0f}%).")
    if mock >= 4.0:  strengths.append(f"Excellent mock interview rating ({mock:.1f}/5) — interview-ready!")
    elif mock >= 3.0: strengths.append(f"Good interview confidence (rating {mock:.1f}/5).")
    if instagram <= 1.0: strengths.append("Low Instagram usage — excellent focus discipline.")
    if cgpa >= 8.0:  strengths.append(f"Strong CGPA ({cgpa:.1f}/10) — stands out on resumes.")
    elif cgpa >= 7.0: strengths.append(f"Good CGPA ({cgpa:.1f}/10).")
    if lc >= 1600:   strengths.append(f"Excellent LeetCode rating ({lc:.0f}) — top competitive programmer.")
    elif lc >= 1400: strengths.append(f"Good LeetCode rating ({lc:.0f}) — solid problem-solving skills.")
    elif lc >= 1200: strengths.append(f"Decent LeetCode rating ({lc:.0f}).")

    # Weaknesses
    if instagram > 3.0: weaknesses.append(f"High Instagram usage ({instagram:.1f} hrs/day) is hurting productivity.")
    if whatsapp > 2.5:  weaknesses.append(f"Excessive WhatsApp time ({whatsapp:.1f} hrs/day) — a major distraction.")
    if screen > 7.0:    weaknesses.append(f"Total screen time is very high ({screen:.1f} hrs/day).")
    if dsa < 5:         weaknesses.append(f"Very low DSA practice ({dsa:.0f} hrs/week).")
    if aptitude < 50:   weaknesses.append(f"Low aptitude score ({aptitude:.0f}%) — may fail written rounds.")
    if mock < 2.5:      weaknesses.append(f"Poor mock interview rating ({mock:.1f}/5) — needs practice urgently.")
    if cgpa > 0 and cgpa < 6.0:  weaknesses.append(f"Low CGPA ({cgpa:.1f}/10) — many companies have a 6.0 cutoff.")
    if lc > 0 and lc < 1200:     weaknesses.append(f"LeetCode rating below 1200 — focus on easy/medium problems.")
    if lc == 0:                   weaknesses.append("No LeetCode rating yet — start solving problems today.")
    if c10 > 0 and c10 < 60:     weaknesses.append(f"Class 10 score ({c10:.1f}%) below 60 — some companies screen on this.")
    if c12 > 0 and c12 < 60:     weaknesses.append(f"Class 12 score ({c12:.1f}%) below 60 — some companies screen on this.")

    # Suggestions
    if instagram > 2.0: suggestions.append("Set a 30-min daily limit on Instagram using Digital Wellbeing.")
    if whatsapp > 2.0:  suggestions.append("Mute non-essential WhatsApp groups during study hours.")
    if dsa < 10:        suggestions.append("Aim for at least 2 LeetCode problems daily to build DSA fluency.")
    if aptitude < 60:   suggestions.append("Practice aptitude on IndiaBix or PrepInsta — 30 mins daily.")
    if mock < 3.5:      suggestions.append("Schedule weekly mock interviews on Pramp or InterviewBit.")
    if lc < 1400:       suggestions.append("Solve LeetCode consistently — target 100 problems before placement season.")
    if cgpa < 7.0 and cgpa > 0: suggestions.append("Focus on improving CGPA — it's a common filter in off-campus drives.")
    if not suggestions: suggestions.append("Keep up the great habits! Target top companies with harder problems.")

    return {
        "strengths":   strengths  or ["Keep working — improvements will show soon!"],
        "weaknesses":  weaknesses or ["No major weaknesses detected. Stay consistent!"],
        "suggestions": suggestions
    }

# ════════════════════════ ROUTES ═══════════════════════════

@app.route("/", methods=["GET"])
def home():
    return jsonify({"status": "running", "version": "3.0",
                    "endpoints": ["/register", "/login", "/profile",
                                  "/predict", "/history", "/dashboard"]})

# ── POST /register ──────────────────────────────────────────
@app.route("/register", methods=["POST"])
def register():
    data = request.get_json(silent=True) or {}
    name     = str(data.get("name",     "")).strip()
    email    = str(data.get("email",    "")).strip().lower()
    password = str(data.get("password", "")).strip()

    if not name or not email or not password:
        return jsonify({"error": "name, email, and password are required"}), 400
    if len(password) < 6:
        return jsonify({"error": "Password must be at least 6 characters"}), 400
    if "@" not in email:
        return jsonify({"error": "Invalid email address"}), 400

    token = generate_token()
    now   = datetime.now().isoformat()
    try:
        conn = get_db()
        conn.execute("INSERT INTO users (name,email,password,token,created_at) VALUES (?,?,?,?,?)",
                     (name, email, hash_password(password), token, now))
        conn.commit()
        uid = conn.execute("SELECT last_insert_rowid()").fetchone()[0]
        conn.close()
    except sqlite3.IntegrityError:
        return jsonify({"error": "An account with this email already exists"}), 409

    print(f"→ Registered: {name} ({email})")
    return jsonify({"message": f"Welcome, {name}!", "token": token,
                    "user": {"id": uid, "name": name, "email": email}}), 201

# ── POST /login ─────────────────────────────────────────────
@app.route("/login", methods=["POST"])
def login():
    data  = request.get_json(silent=True) or {}
    email = str(data.get("email",    "")).strip().lower()
    pwd   = str(data.get("password", "")).strip()

    if not email or not pwd:
        return jsonify({"error": "email and password are required"}), 400

    conn = get_db()
    user = conn.execute("SELECT * FROM users WHERE email=? AND password=?",
                        (email, hash_password(pwd))).fetchone()
    if not user:
        conn.close()
        return jsonify({"error": "Incorrect email or password"}), 401

    new_token = generate_token()
    conn.execute("UPDATE users SET token=? WHERE id=?", (new_token, user["id"]))
    conn.commit(); conn.close()

    # Also return whether academic profile exists so Android knows to skip that section
    conn2 = get_db()
    profile = conn2.execute("SELECT * FROM academic_profiles WHERE user_id=?",
                            (user["id"],)).fetchone()
    conn2.close()

    print(f"→ Login: {user['name']}")
    return jsonify({
        "message":         f"Welcome back, {user['name']}!",
        "token":           new_token,
        "user":            {"id": user["id"], "name": user["name"], "email": user["email"]},
        "profile_saved":   profile is not None,
        "class10_pct":     profile["class10_pct"] if profile else 0,
        "class12_pct":     profile["class12_pct"] if profile else 0,
    })

# ── POST /profile — save or update Class 10 + 12 ────────────
@app.route("/profile", methods=["POST"])
def save_profile():
    user, err = require_auth(request)
    if err: return err

    data = request.get_json(silent=True) or {}
    c10 = float(data.get("class10_pct", 0))
    c12 = float(data.get("class12_pct", 0))
    cgpa = float(data.get("cgpa", 0))
    lc = float(data.get("leetcode_rating", 0))
    projects = float(data.get("projects", 1))

    internship = float(data.get("internship", 0))
    comm_skills = float(data.get("comm_skills", 2))

    if not (0 <= c10 <= 100) or not (0 <= c12 <= 100):
        return jsonify({"error": "Percentages must be between 0 and 100"}), 400

    now  = datetime.now().isoformat()
    conn = get_db()

    existing = conn.execute("SELECT id FROM academic_profiles WHERE user_id=?",
                            (user["id"],)).fetchone()
    if existing:
        conn.execute("""UPDATE academic_profiles SET class10_pct=?, class12_pct=?, cgpa=?, leetcode_rating=?, updated_at=?
                     WHERE user_id=?""", (c10, c12, cgpa, lc, now, user["id"]))
    else:
        conn.execute("""INSERT INTO academic_profiles (user_id, class10_pct, class12_pct, cgpa, leetcode_rating, updated_at)
                     VALUES (?,?,?,?,?,?)""", (user["id"], c10, c12, cgpa, lc, now))

    conn.commit(); conn.close()
    print(f"→ Profile saved for {user['name']}: 10th={c10}%, 12th={c12}%")
    return jsonify({"saved": True, "class10_pct": c10, "class12_pct": c12})

# ── GET /profile — fetch saved Class 10 + 12 ────────────────
@app.route("/profile", methods=["GET"])
def get_profile():
    user, err = require_auth(request)
    if err: return err

    conn    = get_db()
    profile = conn.execute("SELECT * FROM academic_profiles WHERE user_id=?",
                           (user["id"],)).fetchone()
    conn.close()

    if not profile:
        return jsonify({"profile_saved": False, "class10_pct": 0, "class12_pct": 0})

    return jsonify({
        "profile_saved": True,
        "class10_pct":   profile["class10_pct"],
        "class12_pct":   profile["class12_pct"],
        "updated_at":    profile["updated_at"],
    })

# ── POST /predict ────────────────────────────────────────────
@app.route("/predict", methods=["POST"])
def predict():
    user, err = require_auth(request)
    if err: return err
    if model is None:
        return jsonify({"error": "Model not loaded. Run train_model.py first."}), 500

    data    = request.get_json(silent=True) or {}
    required = ["instagram_time", "whatsapp_time", "total_screen",
            "app_frequency", "dsa_hours", "aptitude_score", "mock_rating",
            "cgpa", "leetcode_rating", "class10_pct", "class12_pct"]
    missing  = [f for f in required if f not in data]
    if missing:
        return jsonify({"error": f"Missing fields: {missing}"}), 400

    try:
        ig  = float(data["instagram_time"])
        wa  = float(data["whatsapp_time"])
        sc  = float(data["total_screen"])
        af  = int(data["app_frequency"])
        dsa = float(data["dsa_hours"])
        apt = float(data["aptitude_score"])
        mk  = float(data["mock_rating"])
        cgpa = float(data.get("cgpa", 0))
        leetcode = float(data.get("leetcode", 0))
        c10  = float(data.get("class10_pct", 0))
        c12  = float(data.get("class12_pct", 0))
        projects = float(data.get("projects", 1))
        internship = float(data.get("internship", 0))
        comm_skills = float(data.get("comm_skills", 2))

        leetcode = float(data.get("leetcode_rating", 0))

        coding_strength = dsa + (leetcode / 100)
        total_effort = dsa + projects
        academic_score = (cgpa * 10) + (c10 / 10) + (c12 / 10)

        assert 0 <= ig  <= 24  and 0 <= wa  <= 24  and 0 <= sc  <= 24
        assert 0 <= af  <= 500 and 0 <= dsa <= 168
        assert 0 <= apt <= 100 and 1 <= mk  <= 5
        assert 0 <= cgpa <= 10 and 0 <= leetcode  <= 4000
        assert 0 <= c10 <= 100 and 0 <= c12 <= 100
    except Exception as e:
        return jsonify({"error": f"Invalid data: {str(e)}"}), 400
    features = np.array([[
    dsa,              
    leetcode,          
    projects,          
    coding_strength,   

    internship,
    comm_skills,
    ig,
    wa,
    total_effort,

    cgpa,
    c10,
    c12,
    academic_score]])
    if scaler is None:
        return jsonify({"error": "Scaler not loaded"}), 500
    features_scaled = scaler.transform(features)

    print("INPUT FEATURES:", features)
    print("SCALED INPUT:", features_scaled)
    print("PROBABILITY:", model.predict_proba(features_scaled))
    print("PREDICTION:", model.predict(features_scaled))

    result = model.predict(features_scaled)[0]
    prob_arr = model.predict_proba(features_scaled)[0]
    pct = float(prob_arr[1]) * 100
    

    pred = "Placed" if result == 1 else "Not Placed"
    lbl = model.predict(features_scaled)[0]
    prob_arr = model.predict_proba(features_scaled)[0]
    pred     = "Placed" if lbl == 1 else "Not Placed"
    pct      = float(prob_arr[1]) * 100
    

    input_data = {
    "instagram_time": ig,
    "whatsapp_time": wa,
    "total_screen": sc,
    "dsa_hours": dsa,
    "aptitude_score": apt,
    "mock_rating": mk,
    "cgpa": cgpa,
    "leetcode": leetcode,
    "class10_pct": c10,
    "class12_pct": c12
}
    insights = generate_insights(input_data, pred, pct)

    now  = datetime.now().isoformat()
    conn = get_db()
    conn.execute("""INSERT INTO predictions
        (user_id,prediction,probability,instagram_time,whatsapp_time,total_screen,
         app_frequency,dsa_hours,aptitude_score,mock_rating,
         cgpa,leetcode_rating,class10_pct,class12_pct,
         strengths,weaknesses,suggestions,created_at)
        VALUES (?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?)""",
        (user["id"], pred, round(pct, 1), ig, wa, sc, af, dsa, apt, mk,
         cgpa, leetcode, c10, c12,
         json.dumps(insights["strengths"]),
         json.dumps(insights["weaknesses"]),
         json.dumps(insights["suggestions"]),
         now))
    conn.commit()
    pid = conn.execute("SELECT last_insert_rowid()").fetchone()[0]
    conn.close()

    print(f"→ Prediction for {user['name']}: {pred} ({pct:.1f}%)")
    return jsonify({
        "id":           pid,
        "prediction":   pred,
        "probability":  round(pct, 1),
        "insights":     insights,
        "saved":        True,
        "input_summary": input_data,
    })

# ── GET /history ─────────────────────────────────────────────
@app.route("/history", methods=["GET"])
def history():
    user, err = require_auth(request)
    if err: return err
    conn = get_db()
    rows = conn.execute(
        "SELECT * FROM predictions WHERE user_id=? ORDER BY created_at DESC",
        (user["id"],)).fetchall()
    conn.close()

    records = []
    for r in rows:
        records.append({
            "id":             r["id"],
            "prediction":     r["prediction"],
            "probability":    r["probability"],
            "dsa_hours":      r["dsa_hours"],
            "aptitude_score": r["aptitude_score"],
            "mock_rating":    r["mock_rating"],
            "cgpa":           r["cgpa"],
            "leetcode_rating":r["leetcode_rating"],
            "instagram_time": r["instagram_time"],
            "whatsapp_time":  r["whatsapp_time"],
            "strengths":      json.loads(r["strengths"]  or "[]"),
            "weaknesses":     json.loads(r["weaknesses"] or "[]"),
            "suggestions":    json.loads(r["suggestions"]or "[]"),
            "created_at":     r["created_at"],
        })
    return jsonify({"history": records, "count": len(records)})

# ── GET /dashboard ────────────────────────────────────────────
@app.route("/dashboard", methods=["GET"])
def dashboard():
    user, err = require_auth(request)
    if err: return err
    conn = get_db()
    rows = conn.execute(
        "SELECT * FROM predictions WHERE user_id=? ORDER BY created_at ASC",
        (user["id"],)).fetchall()
    conn.close()

    if not rows:
        return jsonify({"user": {"name": user["name"], "email": user["email"]},
                        "total": 0, "placed": 0, "not_placed": 0,
                        "best_prob": 0, "latest_prob": 0,
                        "avg_dsa": 0, "avg_instagram": 0, "trend": []})

    probs      = [r["probability"] for r in rows]
    placed_cnt = sum(1 for r in rows if r["prediction"] == "Placed")
    trend      = [{"date": r["created_at"][:10], "probability": r["probability"]}
                  for r in rows[-10:]]

    return jsonify({
        "user":          {"name": user["name"], "email": user["email"]},
        "total":         len(rows),
        "placed":        placed_cnt,
        "not_placed":    len(rows) - placed_cnt,
        "best_prob":     round(max(probs), 1),
        "latest_prob":   round(probs[-1], 1),
        "avg_dsa":       round(sum(r["dsa_hours"]      for r in rows) / len(rows), 1),
        "avg_instagram": round(sum(r["instagram_time"] for r in rows) / len(rows), 1),
        "trend":         trend,
    })

# ── DELETE /history/<id> ──────────────────────────────────────
@app.route("/history/<int:pred_id>", methods=["DELETE"])
def delete_prediction(pred_id):
    user, err = require_auth(request)
    if err: return err
    conn   = get_db()
    result = conn.execute("DELETE FROM predictions WHERE id=? AND user_id=?",
                          (pred_id, user["id"]))
    conn.commit(); conn.close()
    if result.rowcount == 0:
        return jsonify({"error": "Record not found or not yours"}), 404
    return jsonify({"message": "Deleted", "id": pred_id})

if __name__ == "__main__":
    app.run(host="0.0.0.0", port=5000, debug=True)
