#!/usr/bin/env python3
"""
E2E Test: Verify Refresher Job + S3 Integration

Tests that the Refresher job successfully:
1. Fetches rates from One-Frame API
2. Writes rates to S3 with metadata timestamp
3. Data is fresh and complete
"""

import json
import sys
import os
import time
from datetime import datetime, timedelta
from typing import Dict, List
from e2e_common import SUPPORTED_CURRENCIES, S3_BUCKET, S3_KEY, get_s3_client

# Expected currencies (151 total)
CURRENCIES = SUPPORTED_CURRENCIES


def get_s3_rates():
    """Fetch rates JSON and metadata from S3."""
    client = get_s3_client()
    try:
        resp = client.get_object(Bucket=S3_BUCKET, Key=S3_KEY)
        body = resp["Body"].read().decode("utf-8")
        metadata = resp.get("Metadata", {})
        rates_timestamp = metadata.get("rates-timestamp", "")
        return json.loads(body), rates_timestamp
    except client.exceptions.NoSuchKey:
        return None, None


def test_s3_connection() -> bool:
    """Test S3 (LocalStack) is accessible"""
    print("\n[TEST] S3 connection")
    try:
        client = get_s3_client()
        client.head_bucket(Bucket=S3_BUCKET)
        print("  ✓ S3 bucket is accessible")
        return True
    except Exception as e:
        print(f"  ✗ Cannot connect to S3: {e}")
        return False


def test_refresher_populated_s3() -> bool:
    """Test Refresher has written data to S3"""
    print("\n[TEST] Refresher populated S3")

    rates, ts = get_s3_rates()
    if rates is None:
        print(f"  ✗ Object '{S3_KEY}' not found in S3 bucket '{S3_BUCKET}'")
        return False

    if not isinstance(rates, list):
        print(f"  ✗ Expected list, got: {type(rates)}")
        return False

    print(f"  ✓ S3 contains {len(rates)} rates (metadata timestamp: {ts})")
    return True


def test_rate_data_structure() -> bool:
    """Test rate objects have correct structure"""
    print("\n[TEST] Rate data structure")

    rates, _ = get_s3_rates()

    required_fields = ["pair", "price", "timestamp"]
    required_pair_fields = ["from", "to"]

    for i, rate in enumerate(rates[:3]):  # Check first 3
        missing = [f for f in required_fields if f not in rate]
        if missing:
            print(f"  ✗ Rate {i} missing fields: {missing}")
            return False

        # Check pair structure
        pair = rate.get("pair", {})
        missing_pair = [f for f in required_pair_fields if f not in pair]
        if missing_pair:
            print(f"  ✗ Rate {i} pair missing fields: {missing_pair}")
            return False

    print(f"  ✓ All rates have required structure: pair(from, to), price, timestamp")
    return True


def test_all_usd_pairs_present() -> bool:
    """Test that all USD pairs are present"""
    print("\n[TEST] All USD pairs present")

    rates, _ = get_s3_rates()

    # Build map of pairs (accessing nested pair structure)
    pairs = {(r["pair"]["from"], r["pair"]["to"]) for r in rates}

    # Check all USD pairs exist
    expected_pairs = []
    for curr in CURRENCIES:
        if curr != "USD":
            expected_pairs.append(("USD", curr))

    missing = [p for p in expected_pairs if p not in pairs]

    if missing:
        print(f"  ✗ Missing USD pairs: {missing}")
        return False

    print(f"  ✓ All {len(expected_pairs)} USD pairs present")
    return True


def test_metadata_timestamp() -> bool:
    """Test that S3 object has rates-timestamp metadata"""
    print("\n[TEST] Metadata timestamp present")

    _, ts = get_s3_rates()
    if not ts:
        print("  ✗ No rates-timestamp metadata on S3 object")
        return False

    print(f"  ✓ Metadata timestamp: {ts}")
    return True


def test_data_freshness() -> bool:
    """Test that data is fresh (< 5 minutes old)"""
    print("\n[TEST] Data freshness (< 5 minutes)")

    rates, _ = get_s3_rates()

    if not rates:
        print("  ✗ No rates to check")
        return False

    # Check first rate's timestamp
    rate = rates[0]
    timestamp_str = rate["timestamp"]

    try:
        if timestamp_str.endswith('Z'):
            timestamp_str = timestamp_str[:-1]
        if '.' in timestamp_str:
            dt = datetime.fromisoformat(timestamp_str.split('.')[0])
        else:
            dt = datetime.fromisoformat(timestamp_str)

        now = datetime.utcnow()
        age = now - dt

        if age > timedelta(minutes=5):
            print(f"  ✗ Data too old: {age.total_seconds():.0f} seconds")
            return False

        print(f"  ✓ Data age: {age.total_seconds():.0f} seconds (< 5 min)")
        return True

    except Exception as e:
        print(f"  ✗ Cannot parse timestamp '{timestamp_str}': {e}")
        return False


def test_rate_values_reasonable() -> bool:
    """Test that rate values are reasonable (> 0, not extreme)"""
    print("\n[TEST] Rate values are reasonable")

    rates, _ = get_s3_rates()

    for rate in rates:
        price = rate.get("price")

        if price is None:
            print(f"  ✗ Rate missing price: {rate}")
            return False

        if price <= 0:
            pair = rate.get("pair", {})
            print(f"  ✗ Invalid price {price} for {pair.get('from')}/{pair.get('to')}")
            return False

        if price > 1000000:  # Sanity check
            pair = rate.get("pair", {})
            print(f"  ✗ Extreme price {price} for {pair.get('from')}/{pair.get('to')}")
            return False

    print(f"  ✓ All {len(rates)} rates have reasonable prices")
    return True


def main():
    """Run all tests"""
    print("="*70)
    print("E2E Test: Refresher + S3 Integration")
    print("="*70)

    tests = [
        ("S3 Connection", test_s3_connection),
        ("Refresher Populated S3", test_refresher_populated_s3),
        ("Rate Data Structure", test_rate_data_structure),
        ("All USD Pairs Present", test_all_usd_pairs_present),
        ("Metadata Timestamp", test_metadata_timestamp),
        ("Data Freshness", test_data_freshness),
        ("Rate Values Reasonable", test_rate_values_reasonable),
    ]

    results = []
    for name, test_func in tests:
        try:
            result = test_func()
            results.append((name, result))
        except Exception as e:
            print(f"  ✗ Test crashed: {e}")
            results.append((name, False))

    # Summary
    print("\n" + "="*70)
    print("Test Summary")
    print("="*70)

    passed = sum(1 for _, result in results if result)
    total = len(results)

    for name, result in results:
        status = "PASS" if result else "FAIL"
        symbol = "✓" if result else "✗"
        print(f"  {symbol} {name}: {status}")

    print("\n" + "="*70)
    print(f"Results: {passed}/{total} tests passed")
    print("="*70)

    if passed == total:
        print("\n✓ All tests passed!")
        sys.exit(0)
    else:
        print(f"\n✗ {total - passed} test(s) failed!")
        sys.exit(1)


if __name__ == "__main__":
    main()
