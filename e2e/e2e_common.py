"""Shared config and helpers for E2E tests. Not a test file (no test_ prefix)."""
import os

FOREX_API_URL = os.getenv("FOREX_API_URL", "http://localhost:8080")
S3_BUCKET = os.getenv("S3_BUCKET", "forex-rates")
S3_KEY = os.getenv("S3_KEY", "rates.json")
S3_ENDPOINT = os.getenv("S3_ENDPOINT", "http://localhost:4566")
AWS_REGION = os.getenv("AWS_REGION", "us-east-1")
ONEFRAME_URL = os.getenv("ONEFRAME_URL", "http://localhost:8081")
ONEFRAME_TOKEN = os.getenv("ONEFRAME_TOKEN", "10dc303535874aeccc86a8251e6992f5")

DEFAULT_TIMEOUT = 5
LONG_TIMEOUT = 10

# All 151 currencies supported by One-Frame (ISO 4217 minus SLE, SSP, VES, ZWL)
SUPPORTED_CURRENCIES = [
    "AED", "AFN", "ALL", "AMD", "ANG", "AOA", "ARS", "AUD", "AWG", "AZN",
    "BAM", "BBD", "BDT", "BGN", "BHD", "BIF", "BMD", "BND", "BOB", "BRL",
    "BSD", "BTN", "BWP", "BYN", "BZD", "CAD", "CDF", "CHF", "CLP", "CNY",
    "COP", "CRC", "CUP", "CVE", "CZK", "DJF", "DKK", "DOP", "DZD", "EGP",
    "ERN", "ETB", "EUR", "FJD", "FKP", "GBP", "GEL", "GHS", "GIP", "GMD",
    "GNF", "GTQ", "GYD", "HKD", "HNL", "HRK", "HTG", "HUF", "IDR", "ILS",
    "INR", "IQD", "IRR", "ISK", "JMD", "JOD", "JPY", "KES", "KGS", "KHR",
    "KMF", "KRW", "KWD", "KYD", "KZT", "LAK", "LBP", "LKR", "LRD", "LSL",
    "LYD", "MAD", "MDL", "MGA", "MKD", "MMK", "MNT", "MOP", "MRU", "MUR",
    "MVR", "MWK", "MXN", "MYR", "MZN", "NAD", "NGN", "NIO", "NOK", "NPR",
    "NZD", "OMR", "PAB", "PEN", "PGK", "PHP", "PKR", "PLN", "PYG", "QAR",
    "RON", "RSD", "RUB", "RWF", "SAR", "SBD", "SCR", "SDG", "SEK", "SGD",
    "SHP", "SLL", "SOS", "SRD", "STN", "SYP", "SZL", "THB",
    "TJS", "TMT", "TND", "TOP", "TRY", "TTD", "TWD", "TZS", "UAH", "UGX",
    "USD", "UYU", "UZS", "VND", "VUV", "WST", "XAF", "XCD", "XOF",
    "XPF", "YER", "ZAR", "ZMW",
]

# Currencies NOT supported by One-Frame
UNSUPPORTED_CURRENCIES = ["SLE", "SSP", "VES", "ZWL"]


def get_s3_client():
    """Create a boto3 S3 client configured for LocalStack or real AWS."""
    import boto3
    return boto3.client(
        "s3",
        endpoint_url=S3_ENDPOINT,
        region_name=AWS_REGION,
        aws_access_key_id="test",
        aws_secret_access_key="test",
    )


def run_suite(name: str, tests: list) -> bool:
    """Run a list of (test_name, test_callable) and exit 0/1."""
    import sys
    print("=" * 70)
    print(name)
    print("=" * 70)
    results = []
    for label, fn in tests:
        try:
            ok = fn()
            results.append((label, ok))
        except Exception as e:
            print(f"  ✗ {label}: {e}")
            results.append((label, False))
    passed = sum(1 for _, ok in results if ok)
    total = len(results)
    print("\n" + "=" * 70)
    print("Summary")
    print("=" * 70)
    for label, ok in results:
        print(f"  {'✓' if ok else '✗'} {label}: {'PASS' if ok else 'FAIL'}")
    print(f"\n{passed}/{total} passed")
    print("=" * 70)
    sys.exit(0 if passed == total else 1)
