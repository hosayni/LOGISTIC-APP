"""End-to-end QA against a dedicated demo deployment; creates only labeled demo data."""
import argparse
import datetime as dt
import json
import os
import time
import urllib.error
import urllib.request

parser = argparse.ArgumentParser()
parser.add_argument("--gateway", default="http://localhost:18088/api")
parser.add_argument("--confirm-demo", action="store_true", required=True)
args = parser.parse_args()
BASE = args.gateway
TRACK = "/tracking"

def request(path, method="GET", body=None, token=None, expected=200):
    headers = {"Content-Type": "application/json"}
    if token:
        headers["Authorization"] = "Bearer " + token
    req = urllib.request.Request(BASE + path, method=method, headers=headers,
                                 data=json.dumps(body).encode() if body is not None else None)
    try:
        with urllib.request.urlopen(req, timeout=20) as response:
            status, data = response.status, response.read()
    except urllib.error.HTTPError as error:
        status, data = error.code, error.read()
    label = path.split("/public/")[0] + "/public/<token>" if "/public/" in path else path
    print(method, label, status, flush=True)
    assert status in ((expected,) if isinstance(expected, int) else expected), (method, label, status)
    return status, json.loads(data) if data else None

def login(role):
    return request("/auth/login", "POST", {"email": role + "@smartlogistics.com",
        "password": os.getenv("TRACKING_" + role.upper() + "_PASSWORD", role + "123")})[1]["token"]

def timestamp(offset=-1):
    return (dt.datetime.now(dt.timezone.utc) + dt.timedelta(seconds=offset)).isoformat()

def wait_for(path, predicate, token=None, timeout=40):
    deadline = time.monotonic() + timeout
    while time.monotonic() < deadline:
        status, value = request(path, token=token, expected=(200, 404))
        if status == 200 and predicate(value):
            return value
        time.sleep(1)
    raise AssertionError("Expected condition was not reached: " + path.split("/public/")[0])

def main():
    admin, client, driver = (login(r) for r in ("admin", "client", "driver"))
    suffix = str(int(time.time()))
    _, customer = request("/clients", "POST", {"fullName": "DEMO QA TRACKING DOUAE " + suffix,
        "email": "tracking.qa." + suffix + "@example.invalid", "phone": "+12025550123",
        "notificationPreference": "EMAIL", "defaultCountry": "US"}, admin, 201)
    _, shipment = request("/shipments", "POST", {"clientId": customer["id"],
        "originAddress": "DEMO QA DOUAE Casablanca", "destinationAddress": "DEMO QA DOUAE destination",
        "priority": "STANDARD", "estimatedDelivery": (dt.date.today() - dt.timedelta(days=1)).isoformat(),
        "parcels": [{"weightKg": 1, "volumeM3": 0.01, "fragile": False}]}, admin, 201)
    sid, code = shipment["id"], shipment["trackingCode"]
    print("Demo shipment:", sid, code, flush=True)
    summary_path = f"{TRACK}/shipment/{sid}/summary"
    # ID-based lookup deliberately bypasses reconciliation by code: proves the RabbitMQ subscription.
    wait_for(summary_path, lambda s: s["currentStatus"] == "CREATED", admin)
    print("RabbitMQ automatic Tracking initialization: OK", flush=True)
    for token in (admin, client, driver):
        request(f"{TRACK}/code/{code}/summary", token=token)
        request(f"{TRACK}/code/{code}", token=token)
    request(f"{TRACK}/code/ABSENT-{suffix}/summary", token=admin, expected=404)
    request(summary_path, expected=401)
    request(f"{TRACK}/shipment/{sid}/public-token", "POST", {}, client, 403)
    _, issued = request(f"{TRACK}/shipment/{sid}/public-token", "POST", {}, admin)
    public = TRACK + "/public/" + issued["token"]
    request(public)
    request(TRACK + "/public/" + "x" * 43, expected=404)
    for state in ("ASSIGNED", "PICKED_UP", "IN_TRANSIT"):
        request(f"/shipments/{sid}/status", "PATCH", {"status": state}, admin)
        wait_for(summary_path, lambda s: s["currentStatus"] == state, admin)
    print("Shipment status notifications: OK", flush=True)
    zone = {"name": "DEMO QA warehouse " + suffix, "kind": "WAREHOUSE", "shipmentId": sid,
        "latitude": 33.57, "longitude": -7.59, "radiusMeters": 100}
    request(TRACK + "/geofences", "POST", zone, client, 403)
    request(TRACK + "/geofences", "POST", zone, admin, 201)
    zone.update(name="DEMO QA destination " + suffix, kind="DESTINATION", latitude=33.60)
    request(TRACK + "/geofences", "POST", zone, admin, 201)
    def gps(lat, recorded=None):
        return {"vehicleId": 7, "shipmentId": sid, "lat": lat, "lng": -7.59,
                "speedKmh": 35, "recordedAt": recorded or timestamp()}
    request(TRACK + "/telemetry", "POST", gps(100), admin, 400)
    request(TRACK + "/telemetry", "POST", gps(33.57), client, 403)
    first, second = timestamp(-10), timestamp(-5)
    request(TRACK + "/telemetry", "POST", gps(33.57, first), admin, 202)
    request(TRACK + "/telemetry", "POST", gps(33.5701, second), admin, 202)
    view = wait_for(public, lambda v: v["latitude"] == 33.5701 and v["estimatedArrival"] is not None)
    print("ETA source:", view["etaSource"], flush=True)
    wait_for(summary_path, lambda s: s["geofenceInside"] is True, admin)
    request(TRACK + "/telemetry", "POST", gps(33.8, first), admin, 202)
    request(TRACK + "/telemetry", "POST", gps(33.8, second), admin, 202)
    time.sleep(2)
    assert request(public)[1]["latitude"] == 33.5701
    stream_req = urllib.request.Request(BASE + public + "/stream")
    with urllib.request.urlopen(stream_req, timeout=35) as stream:
        assert stream.headers.get_content_type() == "text/event-stream"
        assert "tracking" in stream.readline().decode()
        request(TRACK + "/telemetry", "POST", gps(33.58, timestamp(-2)), admin, 202)
        time.sleep(1)
        request(TRACK + "/telemetry", "POST", gps(33.581), admin, 202)
        moved = heartbeat = False
        deadline = time.monotonic() + 40
        while time.monotonic() < deadline and not (moved and heartbeat):
            line = stream.readline().decode().strip()
            if line.startswith("data:"):
                event = json.loads(line[5:])
                moved |= event["latitude"] == 33.581
            if line.startswith(":heartbeat"):
                heartbeat = True
        assert moved and heartbeat, "Missing live GPS event or heartbeat"
    print("SSE position update and heartbeat: OK", flush=True)
    wait_for(summary_path, lambda s: s["geofenceInside"] is False, admin)
    wait_for(TRACK + "/delays", lambda alerts: any(a["shipmentId"] == sid for a in alerts), admin)
    print("Geofence hysteresis and delay: OK", flush=True)
    for state in ("OUT_FOR_DELIVERY", "DELIVERED"):
        request(f"/shipments/{sid}/status", "PATCH", {"status": state}, admin)
        wait_for(summary_path, lambda s: s["currentStatus"] == state, admin)
    _, final_view = request(public)
    assert final_view["latitude"] is None and final_view["longitude"] is None
    request(TRACK + "/telemetry", "POST", gps(33.57), admin, 409)
    print("Delivery notification, GPS masking and closed telemetry: OK", flush=True)

if __name__ == "__main__":
    main()
