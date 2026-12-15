from __future__ import annotations

import json
from pathlib import Path

import httpx
import pytest
from fastapi.testclient import TestClient

from backend.app.main import create_app
from backend.app.provider import GeminiFlashProvider, ProviderError
from backend.app.rate_limit import RateLimitConfig, SlidingWindowRateLimiter
from backend.app.schemas import ExpenseCategoryEnum


class FakeProvider:
    def __init__(self, response: ExpenseCategoryEnum | Exception) -> None:
        self.response = response
        self.received_descriptions: list[str] = []

    async def classify(self, description: str) -> ExpenseCategoryEnum:
        self.received_descriptions.append(description)
        if isinstance(self.response, Exception):
            raise self.response
        return self.response


def test_classify_valid_description_matches_openapi_contract() -> None:
    provider = FakeProvider(ExpenseCategoryEnum.STUDY)
    client = TestClient(create_app(provider=provider))

    resp = client.post("/v1/classify", json={"description": "mua giáo trình tiếng Anh"})

    assert resp.status_code == 200
    assert resp.json() == {"category": "STUDY"}
    assert provider.received_descriptions == ["mua giáo trình tiếng Anh"]


def test_classify_rejects_extra_fields_like_amount_or_user_id() -> None:
    """Constitution I & SC-005: API must reject non-sanitized extra fields."""
    provider = FakeProvider(ExpenseCategoryEnum.FOOD_DINING)
    client = TestClient(create_app(provider=provider))

    resp = client.post(
        "/v1/classify",
        json={"description": "Highlands Coffee", "amountVnd": 45000},
    )

    assert resp.status_code == 422
    assert resp.json() == {"code": "INVALID_INPUT"}
    assert provider.received_descriptions == []


def test_classify_rejects_blank_or_overlong_description() -> None:
    provider = FakeProvider(ExpenseCategoryEnum.OTHER)
    client = TestClient(create_app(provider=provider))

    blank_resp = client.post("/v1/classify", json={"description": "   \t\n "})
    assert blank_resp.status_code == 422
    assert blank_resp.json() == {"code": "INVALID_INPUT"}

    overlong_resp = client.post("/v1/classify", json={"description": "a" * 161})
    assert overlong_resp.status_code == 422
    assert overlong_resp.json() == {"code": "INVALID_INPUT"}


def test_classify_enforces_413_body_size_limit() -> None:
    provider = FakeProvider(ExpenseCategoryEnum.OTHER)
    client = TestClient(create_app(provider=provider, max_body_bytes=64))

    resp = client.post(
        "/v1/classify",
        content=json.dumps({"description": "x" * 100}),
        headers={"Content-Type": "application/json"},
    )

    assert resp.status_code == 413
    assert provider.received_descriptions == []


def test_classify_enforces_429_rate_limit() -> None:
    now = [100.0]
    limiter = SlidingWindowRateLimiter(
        config=RateLimitConfig(max_requests=2, window_seconds=60.0),
        clock=lambda: now[0],
    )
    provider = FakeProvider(ExpenseCategoryEnum.FOOD_DINING)
    client = TestClient(create_app(provider=provider, rate_limiter=limiter))

    assert client.post("/v1/classify", json={"description": "cơm tấm"}).status_code == 200
    assert client.post("/v1/classify", json={"description": "phở bò"}).status_code == 200
    third = client.post("/v1/classify", json={"description": "trà sữa"})

    assert third.status_code == 429
    assert third.json() == {"code": "RATE_LIMITED"}

    # Advance past window
    now[0] += 61.0
    assert client.post("/v1/classify", json={"description": "bánh mì"}).status_code == 200


def test_classify_returns_503_on_provider_error_or_out_of_enum() -> None:
    failing_client = TestClient(create_app(provider=FakeProvider(ProviderError("timeout"))))
    resp = failing_client.post("/v1/classify", json={"description": "quán cô Ba"})
    assert resp.status_code == 503
    assert resp.json() == {"code": "PROVIDER_UNAVAILABLE"}

    class OutOfEnumProvider:
        async def classify(self, description: str):  # type: ignore[no-untyped-def]
            return "INVALID_CATEGORY"

    invalid_client = TestClient(create_app(provider=OutOfEnumProvider()))  # type: ignore[arg-type]
    resp2 = invalid_client.post("/v1/classify", json={"description": "quán cô Ba"})
    assert resp2.status_code == 503
    assert resp2.json() == {"code": "PROVIDER_UNAVAILABLE"}


def test_openapi_enum_matches_spec_contract_file() -> None:
    spec_path = (
        Path(__file__).resolve().parents[2]
        / "specs"
        / "001-student-expense-tracker"
        / "contracts"
        / "classify.openapi.json"
    )
    contract = json.loads(spec_path.read_text(encoding="utf-8"))
    expected_enum = set(contract["components"]["schemas"]["ClassifyResult"]["properties"]["category"]["enum"])
    actual_enum = {member.value for member in ExpenseCategoryEnum}
    assert actual_enum == expected_enum


def test_gemini_provider_missing_api_key_returns_503(monkeypatch: pytest.MonkeyPatch) -> None:
    monkeypatch.delenv("GEMINI_API_KEY", raising=False)
    client = TestClient(create_app(provider=GeminiFlashProvider(api_key="")))
    resp = client.post("/v1/classify", json={"description": "mua giao trinh"})
    assert resp.status_code == 503
    assert resp.json() == {"code": "PROVIDER_UNAVAILABLE"}


def test_gemini_provider_sends_structured_schema_and_handles_errors(
    monkeypatch: pytest.MonkeyPatch,
) -> None:
    captured_payloads: list[dict[str, object]] = []
    real_async_client = httpx.AsyncClient

    def make_client(handler):  # type: ignore[no-untyped-def]
        transport = httpx.MockTransport(handler)

        class MockedAsyncClient(real_async_client):
            def __init__(self, *args, **kwargs):  # type: ignore[no-untyped-def]
                kwargs["transport"] = transport
                super().__init__(*args, **kwargs)

        return MockedAsyncClient

    def ok_handler(request: httpx.Request) -> httpx.Response:
        body = json.loads(request.content.decode("utf-8"))
        captured_payloads.append(body)
        return httpx.Response(
            200,
            json={
                "candidates": [
                    {"content": {"parts": [{"text": json.dumps({"category": "STUDY"})}]}}
                ]
            },
        )

    monkeypatch.setattr(httpx, "AsyncClient", make_client(ok_handler))
    client = TestClient(create_app(provider=GeminiFlashProvider(api_key="fake-key")))
    resp = client.post("/v1/classify", json={"description": "mua giáo trình tiếng Anh"})
    assert resp.status_code == 200
    assert resp.json() == {"category": "STUDY"}
    assert len(captured_payloads) == 1
    sent = captured_payloads[0]
    assert sent["generationConfig"]["responseMimeType"] == "application/json"  # type: ignore[index]
    assert sent["contents"][0]["parts"][0]["text"] == json.dumps(  # type: ignore[index]
        {"description": "mua giáo trình tiếng Anh"}, ensure_ascii=False
    )

    def error_handler(_request: httpx.Request) -> httpx.Response:
        return httpx.Response(500, json={"error": "upstream error"})

    monkeypatch.setattr(httpx, "AsyncClient", make_client(error_handler))
    resp_err = client.post("/v1/classify", json={"description": "quán cô Ba"})
    assert resp_err.status_code == 503
    assert resp_err.json() == {"code": "PROVIDER_UNAVAILABLE"}

    def timeout_handler(request: httpx.Request) -> httpx.Response:
        raise httpx.ReadTimeout("timeout", request=request)

    monkeypatch.setattr(httpx, "AsyncClient", make_client(timeout_handler))
    resp_timeout = client.post("/v1/classify", json={"description": "quán cô Ba"})
    assert resp_timeout.status_code == 503
    assert resp_timeout.json() == {"code": "PROVIDER_UNAVAILABLE"}
