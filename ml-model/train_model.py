import pandas as pd
from sklearn.model_selection import train_test_split
from sklearn.utils import resample
from sklearn.metrics import accuracy_score
from sklearn.preprocessing import StandardScaler
from xgboost import XGBClassifier
import joblib

df = pd.read_csv("my_dataset.csv")
df.columns = df.columns.str.strip()

df = df.rename(columns={
    "DSA Hours": "dsa_hours",
    "LeetCode Rating": "leetcode",
    "Projects": "projects",
    "Internship": "internship",
    "Communication Skills": "comm_skills",
    "Instagram Usage": "instagram_time",
    "WhatsApp Usage": "whatsapp_time",
    "Placement Status": "placed",
    "Current CGPA": "cgpa",
    "Class 10 Percentage": "class10_pct",
    "Class 12 Percentage": "class12_pct"
})
def convert_dsa(x):
    if pd.isna(x):
        return 0
    x = str(x).lower()

    if "0" in x and "2" in x:
        return 1
    elif "3" in x and "5" in x:
        return 4
    elif "6" in x and "10" in x:
        return 8
    elif "more" in x:
        return 12
    else:
        try:
            return float(x)
        except:
            return 0

df["dsa_hours"] = df["dsa_hours"].apply(convert_dsa)

def convert_leetcode(x):
    if pd.isna(x):
        return 1200

    x = str(x).lower()

    if "below" in x:
        return 1000
    elif "1200" in x and "1500" in x:
        return 1350
    elif "1500" in x and "1800" in x:
        return 1650
    elif "above" in x:
        return 1900
    else:
        try:
            return float(x)
        except:
            return 1200

df["leetcode"] = df["leetcode"].apply(convert_leetcode)

df["cgpa"] = pd.to_numeric(df["cgpa"], errors="coerce").fillna(0)

df["class10_pct"] = pd.to_numeric(df["class10_pct"], errors="coerce").fillna(0)

df["class12_pct"] = pd.to_numeric(df["class12_pct"], errors="coerce").fillna(0)

df["projects"] = pd.to_numeric(df["projects"], errors="coerce").fillna(1)

df["instagram_time"] = pd.to_numeric(df["instagram_time"], errors="coerce").fillna(0)
df["whatsapp_time"] = pd.to_numeric(df["whatsapp_time"], errors="coerce").fillna(0)

df["internship"] = df["internship"].map({
    "No": 0,
    "Unpaid": 1,
    "Paid": 2
}).fillna(0)

df["comm_skills"] = df["comm_skills"].map({
    "Poor": 1,
    "Average": 2,
    "Good": 3,
    "Excellent": 4
}).fillna(2)

df["total_effort"] = df["dsa_hours"] + df["projects"]
df["coding_strength"] = df["dsa_hours"] + (df["leetcode"] / 100)
df["social_usage"] = df["instagram_time"] + df["whatsapp_time"]
df["academic_score"] = (
    (df["cgpa"] * 10) +
    (df["class10_pct"] / 10) +
    (df["class12_pct"] / 10)
)

df["placed"] = df["placed"].map({
    "Placed": 1,
    "Not Placed": 0
})

df = df.dropna(subset=["placed"])

FEATURES = [
    "dsa_hours",
    "leetcode",
    "projects",
    "coding_strength",
    "internship",
    "comm_skills",
    "instagram_time",
    "whatsapp_time",
    "total_effort",
    "cgpa",
    "class10_pct",
    "class12_pct",
    "academic_score"
]

X = df[FEATURES]
y = df["placed"]
X_train, X_test, y_train, y_test = train_test_split(
    X, y,
    test_size=0.2,
    stratify=y,
    random_state=42
)
train_df = X_train.copy()
train_df["placed"] = y_train.values

df_major = train_df[train_df["placed"] == 0]
df_minor = train_df[train_df["placed"] == 1]

df_minor_up = resample(
    df_minor,
    replace=True,
    n_samples=len(df_major),
    random_state=42
)

train_df = pd.concat([df_major, df_minor_up])

X_train = train_df[FEATURES]
y_train = train_df["placed"]

scaler = StandardScaler()

X_train = scaler.fit_transform(X_train)
X_test = scaler.transform(X_test)

model = XGBClassifier(
    n_estimators=600,
    max_depth=4,
    learning_rate=0.03,
    subsample=0.9,
    colsample_bytree=0.9,
    scale_pos_weight=len(y_train[y_train == 0]) / len(y_train[y_train == 1]),
    reg_lambda=1,
    gamma=1,
    random_state=42,
    eval_metric="logloss"
)

model.fit(X_train, y_train)
y_pred = model.predict(X_test)

print("Accuracy:", accuracy_score(y_test, y_pred))
print("Train Score:", model.score(X_train, y_train))
print("Test Score:", model.score(X_test, y_test))

joblib.dump(model, "placement_model.pkl")
joblib.dump(scaler, "scaler.pkl")

print("✅ Model + Scaler saved successfully")