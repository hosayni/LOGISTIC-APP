"""Test the actual V3 pipeline against an explicitly isolated loopback deployment."""
import datetime as dt
import json
import os
import queue
import threading
import time
import urllib.error
import urllib.parse
import urllib.request

BASE = os.environ.get("TRACKING_GATEWAY", "http://127.0.0.1:28080")
if urllib.parse.urlparse(BASE).hostname not in ("localhost", "127.0.0.1", "::1"):
    raise SystemExit("V3 verification requires an isolated local gateway")


def request(path, token=None, payload=None, expected=200):
    headers = {"Accept": "application/json"}
    if token:
        headers["Authorization"] = "Bearer " + token
    if payload is not None:
        headers["Content-Type"] = "application/json"
    query = urllib.request.Request(BASE + path, headers=headers,
                                   data=json.dumps(payload).encode() if payload is not None else None)
    try:
        with urllib.request.urlopen(query, timeout=25) as response:
            status, body = response.status, response.read()
    except urllib.error.HTTPError as error:
        status, body = error.code, error.read()
    assert status == expected, f"{path.split('/public/')[0]}: expected {expected}, got {status}"
    return json.loads(body) if body else None


def login(role):
    credentials = {"email": role + "@smartlogistics.com", "password": os.environ.get("TRACKING_" + role.upper() + "_PASSWORD", role + "123")}
    return request("/api/auth/login", payload=credentials)["token"]


def wait_for(predicate, label, seconds=60):
    deadline = time.monotonic() + seconds
    while time.monotonic() < deadline:
        value = predicate()
        if value:
            print(label, "OK", flush=True)
            return value
        time.sleep(0.5)
    raise AssertionError(label + " timed out")


def main():
    admin, client = login("admin"), login("client")
    print("Gateway authentication ADMIN and CLIENT: OK", flush=True)
    root = "/api/tracking"
    request(root + "/demo?vehicleId=42", client, {}, 403)
    demo = request(root + "/demo?vehicleId=42&late=true", admin, {}, 201)
    shipment, code = demo["shipmentId"], demo["trackingCode"]
    assert code.startswith("DEMO-V3-") and len(demo["zones"]) == 2
    route = demo["route"]["points"]
    assert len(route) >= 2 and demo["route"]["source"] in ("OSRM", "FALLBACK")
    print("DEMO", shipment, code, "route", demo["route"]["source"], len(route), "points", flush=True)
    summary_path = root + f"/shipment/{shipment}/summary"
    history_path = root + f"/shipment/{shipment}/gps"
    stream_path = history_path + "/stream"
    request(history_path, client, expected=403)
    request(history_path, expected=401)
    public = request(root + f"/shipment/{shipment}/public-token", admin, {})["token"]
    public_path = root + "/public/" + public
    snapshots = queue.Queue()
    stop = threading.Event()

    def listen():
        try:
            req = urllib.request.Request(BASE + stream_path, headers={"Authorization": "Bearer " + admin, "Accept": "text/event-stream"})
            with urllib.request.urlopen(req, timeout=45) as response:
                assert response.headers.get_content_type() == "text/event-stream"
                for raw in response:
                    if stop.is_set():
                        return
                    line = raw.decode().strip()
                    if line.startswith("data:"):
                        snapshots.put(json.loads(line[5:]))
        except Exception as error:
            if not stop.is_set():
                snapshots.put(error)

    threading.Thread(target=listen, daemon=True).start()
    first = snapshots.get(timeout=20)
    assert isinstance(first, dict) and first["status"] == "IN_TRANSIT"
    print("Private authenticated SSE initial snapshot: OK", flush=True)

    def gps(point, speed, offset=0, vehicle=42):
        return {"vehicleId": vehicle, "shipmentId": shipment, "lat": point[0], "lng": point[1], "speedKmh": speed,
                "recordedAt": (dt.datetime.now(dt.timezone.utc) + dt.timedelta(seconds=offset)).isoformat()}

    request(root + "/telemetry", admin, gps(route[0], 0, vehicle=43), 403)
    request(root + "/telemetry", client, gps(route[0], 0), 403)
    accepted = []
    for point, speed in [(route[0], 0), (route[0], 0), (route[len(route)//2], 80), (route[len(route)//2], 75), (route[-1], 0), (route[-1], 0)]:
        sample = gps(point, speed)
        request(root + "/telemetry", admin, sample, 202)
        accepted.append(sample)
        time.sleep(0.35)
    request(root + "/telemetry", admin, accepted[0], 202)
    positions = wait_for(lambda: (p if len(p := request(history_path, admin)) == 6 else None), "Six persisted GPS positions, duplicate ignored")
    assert positions[0]["latitude"] == route[0][0] and positions[-1]["latitude"] == route[-1][0]
    def arrived():
        summary = request(summary_path, admin)
        return summary if summary["geofenceInside"] and summary["lastGeofence"] == "Arrivée Rabat" else None
    summary = wait_for(arrived, "Destination geofence entered")
    assert summary["etaSource"] in ("OSRM", "HAVERSINE") and summary["estimatedArrival"]
    eta = dt.datetime.fromisoformat(summary["estimatedArrival"].replace("Z", "+00:00"))
    assert abs((eta - dt.datetime.fromisoformat(accepted[-1]["recordedAt"])).total_seconds()) < 60, "ETA must converge at the destination"
    print("ETA", summary["etaSource"], summary["estimatedArrival"], "converged at arrival", flush=True)
    wait_for(lambda: any(a["shipmentId"] == shipment for a in request(root + "/delays", admin)), "Kafka delay alert")
    deadline = time.monotonic() + 20
    seen_arrival = False
    while time.monotonic() < deadline:
        snap = snapshots.get(timeout=max(1, deadline - time.monotonic()))
        assert isinstance(snap, dict), snap
        if snap.get("latitude") == route[-1][0] and snap.get("lastGeofence") == "Arrivée Rabat":
            seen_arrival = True
            break
    assert seen_arrival
    print("SSE destination confirmation: OK", flush=True)
    view = request(public_path)
    assert view["latitude"] == route[-1][0]
    request(root + "/events", admin, {"shipmentId": shipment, "trackingCode": code, "status": "DELIVERED", "location": "Rabat", "comment": "QA V3"}, 201)
    view = request(public_path)
    assert view["status"] == "DELIVERED" and view["latitude"] is None
    request(root + "/telemetry", admin, gps(route[-1], 0), 409)
    assert not any(a["shipmentId"] == shipment for a in request(root + "/delays", admin))
    assert request(root + f"/demo/{shipment}", admin)["route"] == demo["route"]
    assert any(r["summary"]["shipmentId"] == shipment for r in request(root + "/demo", admin))
    stop.set()
    print("Delivery, alert resolution, public privacy, persisted route and supervision verified.", flush=True)


if __name__ == "__main__":
    main()
