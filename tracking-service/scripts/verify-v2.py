"""HTTP smoke test against an isolated local V2 deployment."""
import datetime as dt
import json
import os
import time
import urllib.request
import urllib.error

BASE = os.environ.get("TRACKING_GATEWAY", "http://localhost:8080")
SHIPMENT = int(time.time())

def call(path, method="GET", body=None, token=None, expected=200):
    headers = {"Content-Type": "application/json"}
    if token:
        headers["Authorization"] = "Bearer " + token
    request = urllib.request.Request(BASE + path, method=method, headers=headers,
                                     data=json.dumps(body).encode() if body is not None else None)
    try:
        with urllib.request.urlopen(request, timeout=15) as response:
            status = response.status
            data = response.read()
    except urllib.error.HTTPError as error:
        status = error.code
        data = error.read()
    assert status == expected, f"{method} {path.split('/public/')[0]} expected {expected}, got {status}: {data[:240]}"
    print(f"{method} {path.split('/public/')[0] + '/public/<token>' if '/public/' in path else path}: {status}", flush=True)
    return json.loads(data) if data else None

def timestamp(offset=0):
    return (dt.datetime.now(dt.timezone.utc) + dt.timedelta(seconds=offset)).isoformat()

def login(role):
    return call("/api/auth/login", "POST", {"email": role + "@smartlogistics.com",
                "password": os.environ.get("TRACKING_" + role.upper() + "_PASSWORD", role + "123")})["token"]

def wait_position(token, lat):
    for _ in range(25):
        view = call("/api/tracking/public/" + token)
        if view["latitude"] == lat:
            return view
        time.sleep(1)
    raise AssertionError("GPS position not updated")

def main():
    admin = login("admin")
    client = login("client")
    tracking = "/api/tracking"
    call(tracking + "/events", "POST", {"shipmentId": SHIPMENT, "trackingCode": f"V2-{SHIPMENT}",
         "status": "IN_TRANSIT", "location": "private address", "comment": "private note",
         "estimatedDelivery": timestamp(3600)}, admin, 201)
    call(tracking + "/shipment/" + str(SHIPMENT) + "/summary", expected=401)
    token = call(tracking + "/shipment/" + str(SHIPMENT) + "/public-token", "POST", {}, admin)["token"]
    view = call(tracking + "/public/" + token)
    assert "private address" not in json.dumps(view) and "private note" not in json.dumps(view)
    call(tracking + "/public/" + "x" * 43, expected=404)
    zone = {"name": "Warehouse demo", "kind": "WAREHOUSE", "latitude": 33.57,
            "longitude": -7.59, "radiusMeters": 100, "shipmentId": SHIPMENT}
    call(tracking + "/geofences", "POST", zone, client, 403)
    call(tracking + "/geofences", "POST", zone, admin, 201)
    zone.update(name="Destination demo", kind="DESTINATION", latitude=33.60)
    call(tracking + "/geofences", "POST", zone, admin, 201)
    call(tracking + "/geofences", token=admin)
    def gps(lat, recorded):
        return {"vehicleId": 7, "shipmentId": SHIPMENT, "lat": lat, "lng": -7.59,
                "speedKmh": 35, "recordedAt": recorded}
    call(tracking + "/telemetry", "POST", gps(100, timestamp(-1)), admin, 400)
    call(tracking + "/telemetry", "POST", gps(33.57, timestamp(-1)), expected=401)
    call(tracking + "/telemetry", "POST", gps(33.57, timestamp(-1)), client, 403)
    first = timestamp(-10)
    second = timestamp(-5)
    call(tracking + "/telemetry", "POST", gps(33.57, first), admin, 202)
    call(tracking + "/telemetry", "POST", gps(33.5701, second), admin, 202)
    view = wait_position(token, 33.5701)
    assert view["estimatedArrival"] and view["etaSource"] in ("OSRM", "HAVERSINE")
    print("ETA source:", view["etaSource"], flush=True)
    call(tracking + "/telemetry", "POST", gps(33.9, first), admin, 202)
    call(tracking + "/telemetry", "POST", gps(33.9, second), admin, 202)
    time.sleep(2)
    assert call(tracking + "/public/" + token)["latitude"] == 33.5701
    summary = call(tracking + "/shipment/" + str(SHIPMENT) + "/summary", token=admin)
    assert summary["geofenceInside"] is True
    call(tracking + "/telemetry", "POST", gps(33.58, timestamp(-2)), admin, 202)
    time.sleep(1)
    call(tracking + "/telemetry", "POST", gps(33.581, timestamp(-1)), admin, 202)
    wait_position(token, 33.581)
    summary = call(tracking + "/shipment/" + str(SHIPMENT) + "/summary", token=admin)
    assert summary["geofenceInside"] is False
    with urllib.request.urlopen(BASE + tracking + "/public/" + token + "/stream", timeout=35) as stream:
        assert stream.headers.get_content_type() == "text/event-stream"
        initial = stream.readline().decode().strip()
        assert "tracking" in initial, initial
        print("SSE initial tracking event: OK", flush=True)
        while True:
            line = stream.readline().decode().strip()
            if line.startswith(":heartbeat"):
                print("SSE heartbeat: OK", flush=True)
                break
            if not line and stream.closed:
                raise AssertionError("SSE disconnected")
    call(tracking + "/events", "POST", {"shipmentId": SHIPMENT, "trackingCode": f"V2-{SHIPMENT}",
         "status": "DELIVERED", "location": "private address"}, admin, 201)
    view = call(tracking + "/public/" + token)
    assert view["status"] == "DELIVERED" and view["latitude"] is None and view["longitude"] is None
    with urllib.request.urlopen("http://localhost:4200/track/" + token, timeout=10) as response:
        assert response.status == 200
    print("Angular public route served; delivered GPS hidden; V2 integration passed.", flush=True)

if __name__ == "__main__":
    main()
