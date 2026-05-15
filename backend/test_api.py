import requests

BASE_URL = "http://127.0.0.1:5000"

def get_token():
    login_url = f"{BASE_URL}/login"

    login_data = {
        "email": "test@gmail.com",
        "password": "123456"
    }

    res = requests.post(login_url, json=login_data)

    if res.status_code != 200:
        print("❌ Login failed:", res.text)
        return None

    token = res.json().get("token")
    print("✅ Token received")
    return token

def test(label, data, token):
    print("\n" + "="*40)
    print(f"Test: {label}")
    print("="*40)

    headers = {
        "Authorization": f"Bearer {token}"
    }

    try:
        response = requests.post(
            f"{BASE_URL}/predict",
            json=data,
            headers=headers
        )

        print("Status Code:", response.status_code)

        try:
            result = response.json()
        except:
            print("❌ Invalid JSON response")
            print(response.text)
            return

        if response.status_code == 200:
            print("Prediction :", result.get("prediction"))
            print("Probability:", str(result.get("probability")) + "%")

            print("\nInsights:")
            ins = result.get("insights", {})
            for s in ins.get("strengths", []):
                print("✔", s)
            for w in ins.get("weaknesses", []):
                print("❌", w)

        else:
            print("❌ Error:", result.get("error"))

    except requests.exceptions.ConnectionError:
        print("❌ Cannot connect to server")
        print("👉 Make sure Flask is running: python3 app.py")

token = get_token()

if not token:
    exit()

# Strong Student
test("Strong Student", {
    "dsa_hours": 20,
    "leetcode": 1800,
    "projects": 5,
    "internship": 2,
    "comm_skills": 4,
    "instagram_time": 0.5,
    "whatsapp_time": 0.5
}, token)

# Weak Student
test("Weak Student", {
    "dsa_hours": 1,
    "leetcode": 600,
    "projects": 0,
    "internship": 0,
    "comm_skills": 1,
    "instagram_time": 5,
    "whatsapp_time": 4
}, token)

# Average Student
test("Average Student", {
    "dsa_hours": 6,
    "leetcode": 1200,
    "projects": 2,
    "internship": 1,
    "comm_skills": 3,
    "instagram_time": 2,
    "whatsapp_time": 2
}, token)

# Minimal Android Input
test("App Input Only", {
    "dsa_hours": 8,
    "instagram_time": 2,
    "whatsapp_time": 1
}, token)