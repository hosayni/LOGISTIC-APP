"""Offline smoke test for packaged services. Only ephemeral loopback containers are used."""
from contextlib import ExitStack
from pathlib import Path
from tempfile import TemporaryDirectory
from urllib.error import HTTPError, URLError
from urllib.request import Request, urlopen
import base64
import json
import os
import secrets
import socket
import subprocess
import time
import uuid

ROOT = Path(__file__).resolve().parents[1]
ADMIN = {"X-User-Role": "ADMIN", "X-User-Id": "1", "Content-Type": "application/json"}
JAVA_FLAGS = ["-Xmx165m", "-XX:ActiveProcessorCount=2", "-XX:TieredStopAtLevel=1", "-XX:+UseSerialGC"]


def docker(*args, sql=None):
    return subprocess.run(["docker", *args], input=sql, text=True, stdout=subprocess.PIPE,
                          check=True, timeout=45).stdout.strip()


def container(stack, image, port, env, host_port=""):
    flags = [arg for key in env for arg in ("-e", key)]
    cid = subprocess.check_output(["docker", "run", "--rm", "--pull=never", "-d",
                                   "-p", f"127.0.0.1:{host_port}:{port}", *flags, image],
                                  text=True, env={**os.environ, **env}, timeout=40).strip()
    stack.callback(docker, "stop", "-t", "3", cid)
    return cid, docker("port", cid, str(port)).split(":")[-1]


def free_port():
    with socket.socket() as s:
        s.bind(("127.0.0.1", 0))
        return s.getsockname()[1]


def request(url, body=None):
    data = json.dumps(body).encode() if body is not None else None
    try:
        with urlopen(Request(url, data=data, headers=ADMIN), timeout=20) as resp:
            return json.loads(resp.read() or b"null")
    except HTTPError as error:
        raise RuntimeError(f"{url} {error.code}: {error.read().decode()}") from error


def stop(app):
    if app.poll() is None:
        app.terminate()
        try:
            app.wait(timeout=10)
        except subprocess.TimeoutExpired:
            app.kill()
            app.wait()


def run(stack, logs):
    password = secrets.token_hex(16)
    pg, db_port = container(stack, "postgres:16-alpine", 5432, {"POSTGRES_PASSWORD": password})
    _, mq_port = container(stack, "rabbitmq:3.13-management-alpine", 5672,
                           {"RABBITMQ_DEFAULT_USER": "dispatch", "RABBITMQ_DEFAULT_PASS": password,
                            "RABBITMQ_SERVER_ADDITIONAL_ERL_ARGS": "+S 2:2"})

    kafka_port = free_port()
    kafka, _ = container(stack, os.environ.get("QA_KAFKA_IMAGE", "apache/kafka:3.9.1"), 9092, {
        "KAFKA_NODE_ID": "1", "KAFKA_PROCESS_ROLES": "broker,controller",
        "KAFKA_LISTENERS": "HOST://:9092,CONTROLLER://:9093,LOCAL://:9094",
        "KAFKA_ADVERTISED_LISTENERS": f"HOST://127.0.0.1:{kafka_port},LOCAL://127.0.0.1:9094",
        "KAFKA_LISTENER_SECURITY_PROTOCOL_MAP": "CONTROLLER:PLAINTEXT,HOST:PLAINTEXT,LOCAL:PLAINTEXT",
        "KAFKA_CONTROLLER_LISTENER_NAMES": "CONTROLLER", "KAFKA_INTER_BROKER_LISTENER_NAME": "LOCAL",
        "KAFKA_CONTROLLER_QUORUM_VOTERS": "1@127.0.0.1:9093", "KAFKA_OFFSETS_TOPIC_REPLICATION_FACTOR": "1",
        "KAFKA_TRANSACTION_STATE_LOG_REPLICATION_FACTOR": "1", "KAFKA_TRANSACTION_STATE_LOG_MIN_ISR": "1",
        "KAFKA_GROUP_INITIAL_REBALANCE_DELAY_MS": "0", "KAFKA_HEAP_OPTS": "-Xmx256m -Xms128m"
    }, kafka_port)

    def sql(query):
        return docker("exec", "-i", pg, "psql", "-v", "ON_ERROR_STOP=1", "-U", "postgres", "-Atq", sql=query)

    for _ in range(40):
        if docker("inspect", "-f", "{{.State.Running}}", pg) == "true" and subprocess.run(
                ["docker", "exec", pg, "pg_isready", "-h", "127.0.0.1", "-U", "postgres"], capture_output=True).returncode == 0:
            break
        time.sleep(1)
    services = ["shipment", "vehicle", "driver", "tracking", "billing"]
    ports = {}
    for name in services:
        port = free_port()
        while port in ports.values():
            port = free_port()
        ports[name] = port
        sql(f"CREATE SCHEMA {name}")
    urls = {k: f"http://127.0.0.1:{v}" for k, v in ports.items()}
    settings = subprocess.check_output(["java", "-XshowSettings:properties", "-version"],
                                       stderr=subprocess.STDOUT, text=True)
    home = next(line.split(" = ", 1)[1] for line in settings.splitlines() if "java.home = " in line)
    java = str(Path(home) / "bin" / ("java.exe" if os.name == "nt" else "java"))
    processes = []
    for name in services:
        jar, = (ROOT / (name + "-service") / "target").glob("*-SNAPSHOT.jar")
        log = stack.enter_context((logs / (name + ".log")).open("w"))
        env = {**os.environ, "SPRING_DATASOURCE_USERNAME": "postgres", "SPRING_DATASOURCE_PASSWORD": password,
               "SPRING_DATASOURCE_URL": f"jdbc:postgresql://127.0.0.1:{db_port}/postgres?currentSchema={name}",
               "RABBITMQ_HOST": "127.0.0.1", "RABBITMQ_PORT": mq_port, "RABBITMQ_USER": "dispatch",
               "RABBITMQ_PASSWORD": password, "SPRING_CLOUD_CONFIG_ENABLED": "false", "EUREKA_CLIENT_ENABLED": "false",
               "SPRING_DATASOURCE_HIKARI_MAXIMUM_POOL_SIZE": "4", "KAFKA_BOOTSTRAP_SERVERS": f"127.0.0.1:{kafka_port}",
               "JWT_SECRET": base64.b64encode(secrets.token_bytes(64)).decode(),
               "TRACKING_SHIPMENT_SYNC_ENABLED": "true", "TRACKING_SHIPMENT_URL": urls["shipment"],
               "MAIL_PORT": "1", "MINIO_ENABLED": "false"}
        args = [java, *JAVA_FLAGS, "-jar", str(jar), "--server.address=127.0.0.1", f"--server.port={ports[name]}",
                *[f"--spring.cloud.openfeign.client.config.{k}-service.url={urls[k]}" for k in ("shipment", "vehicle")]]
        if name == "billing":
            args.extend(["--spring.jpa.hibernate.ddl-auto=update", "--spring.batch.jdbc.initialize-schema=always",
                         "--spring.batch.job.enabled=false", "--spring.rabbitmq.port=" + mq_port,
                         "--spring.cloud.discovery.client.simple.instances.shipment-service[0].uri=" + urls["shipment"]])
            env.update(SPRING_RABBITMQ_HOST="127.0.0.1", SPRING_RABBITMQ_USERNAME="dispatch",
                       SPRING_RABBITMQ_PASSWORD=password)
        if name == "tracking":
            args.extend(["--spring.kafka.streams.state-dir=" + str(logs / "streams"),
                         "--spring.kafka.streams.properties.commit.interval.ms=500",
                         "--spring.kafka.streams.properties.state.dir=" + str(logs / "streams")])
        proc = subprocess.Popen(args, env=env, cwd=logs, stdout=log, stderr=subprocess.STDOUT,
                                creationflags=getattr(subprocess, "CREATE_NO_WINDOW", 0))
        stack.callback(stop, proc)
        processes.append(proc)
    for _ in range(120):
        if any(p.poll() is not None for p in processes):
            raise RuntimeError("A service stopped during startup")
        if all("Started " in (logs / (n + ".log")).read_text(errors="replace") for n in services):
            break
        time.sleep(1)
    else:
        raise TimeoutError("Startup")
    time.sleep(2)
    ship = urls["shipment"] + "/api/shipments"
    driver = urls["driver"] + "/api"
    volume = sql("SELECT column_name FROM information_schema.columns WHERE table_schema='shipment' AND table_name='parcels' AND replace(column_name,'_','')='volumem3'")
    assert volume in ('volumem3', 'volume_m3'), volume
    sql(f"""
    INSERT INTO shipment.shipments(tracking_code,client_id,origin_address,destination_address,priority,status,estimated_delivery,created_at,payment_mode)
    VALUES ('QA-ONE',1,'A','B','STANDARD','CREATED',current_date,now(),'PREPAID'),
           ('QA-TWO',1,'A','C','EXPRESS','CREATED',current_date,now(),'PREPAID');
    INSERT INTO shipment.parcels(shipment_id,weight_kg,{volume},fragile) VALUES(1,3,1,false),(2,5,1,false);
    """)
    def scan(op, parcel, route=None):
        return request(ship + "/scans", dict(eventId=str(uuid.uuid4()), parcelCode=f"PCL-{parcel}",
                     operation=op, hub="CASA-01", routePlanId=route))
    scan("RECEIVE", 1)
    scan("RECEIVE", 2)
    assert len(request(ship + "/planning")) == 2
    request(driver + "/drivers", dict(fullName="Tester",email="qa@example.invalid",phone="+212600000005",
                                    licenseNumber="QA-LIC-1",licenseCategory="B",userId=7,status="AVAILABLE"))
    request(urls["vehicle"] + "/api/vehicles", dict(licensePlate="22222-B-6", type="VAN",
                                               maxWeightKg=20,maxVolumeM3=3,status="AVAILABLE"))
    trial = dict(originHub="CASA-01", destinationHub="", shipmentIds=[1, 2], maxStops=25)
    split = request(driver + "/route-plans/preview", {**trial, "maxStops": 1})
    assert len(split["routes"]) == 2, split
    assert len({r["driverId"] for r in split["routes"]}) == 2
    assert len({r["vehicleId"] for r in split["routes"]}) == 2
    print("OK: two independent proposals, no shared vehicle or driver", flush=True)
    plan = request(driver + "/route-plans/preview", trial)
    print("Proposed", plan, flush=True)
    assert not request(driver + "/assignments")
    route, = plan["routes"]
    assert route["shipmentIds"] == [2, 1]
    result = request(driver + "/route-plans/dispatch", dict(originHub="CASA-01",
                     shipmentIds=route["shipmentIds"], driverId=route["driverId"], vehicleId=route["vehicleId"]))
    assert not result["pending"] and not request(ship + "/planning")
    missions = request(driver + "/assignments")
    assert [(m["shipmentId"],m["stopNumber"]) for m in sorted(missions,key=lambda m:m["stopNumber"])] == [(2,1),(1,2)]
    assert not request(driver + "/route-plans/preview", trial)["routes"]
    reports = urls["billing"] + "/api/reports/daily/trigger"
    before = request(reports, {})
    assert before["totalShipments"] == 2 and before["failedCount"] == 0, before
    scan("LOAD", 2, result["id"])
    scan("DELIVERY_SCAN", 2, result["id"])
    mission = next(m for m in missions if m["shipmentId"] == 2)
    failed = request(driver + f"/assignments/{mission['id']}/fail", dict(failureReason="INVALID_ADDRESS"))
    assert failed["nextAction"] == "ADDRESS_REVIEW"
    row, = request(ship + "/planning")
    assert row["reviewReason"] == "INVALID_ADDRESS" and row["blocked"]
    after = request(reports, {})
    assert after["failedCount"] == 1 and after["id"] == before["id"], after
    print("OK: Spring Batch refreshed the same daily report, one failed shipment", flush=True)
    for _ in range(25):
        if int(sql("select count(*) from shipment.notification_logs where shipment_id=2")) >= 5:
            print("OK: assignment, ordered stops, refusal of duplicate, address hold and RabbitMQ events")
            break
        time.sleep(1)
    else:
        raise RuntimeError("Notification log incomplete")
    for _ in range(20):
        if sql("SELECT current_status FROM tracking.shipment_tracking_summaries WHERE shipment_id=2") == "FAILED":
            break
        time.sleep(1)
    else:
        raise RuntimeError("No final tracking summary")
    # The Kafka console consumer exits on idle timeout. Validate its JSON records below.
    data = subprocess.run(["docker", "exec", "-e", "KAFKA_HEAP_OPTS=-Xms32m -Xmx96m", kafka,
                           "/opt/kafka/bin/kafka-console-consumer.sh", "--bootstrap-server", "127.0.0.1:9094",
                           "--topic", "tracking-aggregated", "--from-beginning", "--timeout-ms", "6000"],
                          timeout=40, check=True, text=True, encoding="utf8", capture_output=True).stdout
    summaries = [json.loads(line) for line in data.splitlines() if line.startswith("{")]
    assert any(row.get("shipmentId") == 2 and row.get("currentStatus") == "FAILED" for row in summaries), summaries
    print("OK: tracking-service consumed the RabbitMQ event and Kafka Streams aggregated FAILED")


if __name__ == "__main__":
    with TemporaryDirectory(prefix="dispatch-") as temp:
        try:
            with ExitStack() as stack:
                run(stack, Path(temp))
        except Exception:
            for log in Path(temp).glob("*.log"):
                lines = log.read_text(errors="replace").splitlines()
                print(log.name, [line[:280] for line in lines if "ERROR" in line or "Caused by" in line][-10:])
            raise
