import json, urllib.request
base = "http://localhost:9020/v1/projects/local-project/instances/test-instance/databases/test-db"
tables = ["CUSTOMER_MASTER", "PRODUCT_MASTER", "SALES_ORDER", "SALES_ORDER_LINE", "PAYMENT_TRANSACTION"]
req = urllib.request.Request(f"{base}/sessions", data=b"{}", headers={"Content-Type": "application/json"}, method="POST")
session = json.loads(urllib.request.urlopen(req).read())["name"]
for t in tables:
    q = json.dumps({"sql": f"SELECT COUNT(*) FROM {t}"}).encode()
    req = urllib.request.Request(f"http://localhost:9020/v1/{session}:executeSql", data=q, headers={"Content-Type": "application/json"}, method="POST")
    res = json.loads(urllib.request.urlopen(req).read())
    cnt = res["rows"][0][0]
    print(f"{t}: {cnt}")
