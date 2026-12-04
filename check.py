"""Check the local demo or send a short load through its Ingress."""

from concurrent.futures import ThreadPoolExecutor
from collections import Counter
import http.client
import json
import sys
import time
from urllib.parse import urlencode

HOST = "127.0.0.1"
PORT = 38088


def route(text):
    return "/api/sentiment?" + urlencode({"text": text})


def request(connection, text):
    connection.request("GET", route(text))
    response = connection.getresponse()
    return response.status, json.loads(response.read())


def smoke():
    connection = http.client.HTTPConnection(HOST, PORT, timeout=5)
    try:
        cases = [
            ("hello", "positive"),
            ("excellent helpful service", "positive"),
            ("awful slow support", "negative"),
            ("ужасный сломанный товар", "negative"),
            ("отличный приятный результат", "positive"),
            ("стол окно документ", "neutral"),
        ]
        for text, expected in cases:
            status, result = request(connection, text)
            assert status == 200 and result["sentiment"] == expected, (text, status, result)
            print(f"{text}: {result['sentiment']} ({result['pod']})")
        status, _ = request(connection, "")
        assert status == 400
        print("Empty text: HTTP 400")
        pods = Counter(request(connection, "hello")[1]["pod"] for _ in range(24))
        assert len(pods) >= 3, pods
        for pod, count in sorted(pods.items()):
            print(f"{pod}: {count} of 24 requests")
    finally:
        connection.close()


def load():
    text = "excellent service great friendly product " * 90
    end = time.monotonic() + 85

    def send():
        successes = errors = 0
        connection = http.client.HTTPConnection(HOST, PORT, timeout=5)
        try:
            while time.monotonic() < end:
                try:
                    status, result = request(connection, text)
                    if status == 200 and result.get("sentiment") == "positive":
                        successes += 1
                    else:
                        errors += 1
                except (OSError, http.client.HTTPException, ValueError):
                    errors += 1
                    connection.close()
        finally:
            connection.close()
        return successes, errors

    with ThreadPoolExecutor(max_workers=12) as executor:
        results = list(executor.map(lambda _: send(), range(12)))
    successes, errors = map(sum, zip(*results))
    print(f"Load: {successes} successful responses; {errors} errors")
    assert successes > 0 and errors == 0


if __name__ == "__main__":
    if len(sys.argv) != 2 or sys.argv[1] not in {"smoke", "load"}:
        sys.exit("Use: python3 check.py [smoke|load]")
    (smoke if sys.argv[1] == "smoke" else load)()
