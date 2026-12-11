"""Check the response contracts used by the Android converter."""

import json
import math
from concurrent.futures import ThreadPoolExecutor
from datetime import date, datetime, timezone
from urllib.request import urlopen


def check(url, backup=False):
    with urlopen(url, timeout=10) as response:
        payload = json.load(response)
    if backup:
        if payload["result"] != "success":
            raise ValueError("Provider returned an error")
        base = payload["base_code"]
        published = datetime.fromtimestamp(payload["time_last_update_unix"], timezone.utc).date()
    else:
        base = payload["base"]
        published = date.fromisoformat(payload["date"])
    if base != "USD" or any(
        not math.isfinite(rate) or rate <= 0
        for rate in (float(payload["rates"][code]) for code in ("INR", "CNY"))
    ):
        raise ValueError("Expected positive INR and CNY quotes against USD")
    return published


providers = [
    ("Frankfurter", "https://api.frankfurter.dev/v1/latest?base=USD&symbols=INR,CNY", False),
    ("ExchangeRate-API", "https://open.er-api.com/v6/latest/USD", True),
]
with ThreadPoolExecutor(max_workers=2) as pool:
    checks = [(name, pool.submit(check, url, backup)) for name, url, backup in providers]
    passing = 0
    for name, future in checks:
        try:
            published = future.result()
        except Exception as error:
            print(f"::warning::{name} rate check failed: {error}")
        else:
            passing += 1
            print(f"{name} returned valid INR and CNY rates dated {published}")
    if passing == 0:
        raise SystemExit("Both exchange-rate providers failed")
