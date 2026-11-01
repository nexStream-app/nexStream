#!/usr/bin/env python3
import sys
import time
import json
import urllib.request

API_URL    = "https://nexstream.uk/api/proxy-auth.php"
API_SECRET = "nx_proxy_4a1a9bf3db3e4006b8742e28c2652504"
CACHE_TTL  = 3600  # seconds

_cache = {}

def check_auth(username, password):
    key = (username, password)
    now = time.time()
    if key in _cache:
        result, ts = _cache[key]
        if now - ts < CACHE_TTL:
            return result

    try:
        payload = json.dumps({"licence_key": username, "device_id": password}).encode()
        req = urllib.request.Request(
            API_URL,
            data=payload,
            headers={
                "Content-Type": "application/json",
                "X-Proxy-Secret": API_SECRET,
            },
            method="POST",
        )
        with urllib.request.urlopen(req, timeout=5) as resp:
            data = json.loads(resp.read())
            result = data.get("valid", False)
    except Exception:
        result = False

    _cache[key] = (result, now)
    return result

for line in sys.stdin:
    line = line.strip()
    if not line:
        continue
    parts = line.split(" ", 1)
    if len(parts) != 2:
        sys.stdout.write("ERR\n")
        sys.stdout.flush()
        continue
    username, password = parts[0], parts[1]
    if check_auth(username, password):
        sys.stdout.write("OK\n")
    else:
        sys.stdout.write("ERR\n")
    sys.stdout.flush()
