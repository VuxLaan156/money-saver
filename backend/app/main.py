from __future__ import annotations

from fastapi import FastAPI, Request
from fastapi.exceptions import RequestValidationError
from fastapi.responses import JSONResponse

from .provider import ClassificationProvider, GeminiFlashProvider, ProviderError
from .rate_limit import RateLimitConfig, SlidingWindowRateLimiter
from .schemas import ClassifyRequest, ClassifyResult, ErrorCodeEnum, ErrorResponse

DEFAULT_MAX_BODY_BYTES = 1024


def create_app(
    provider: ClassificationProvider | None = None,
    rate_limiter: SlidingWindowRateLimiter | None = None,
    max_body_bytes: int = DEFAULT_MAX_BODY_BYTES,
) -> FastAPI:
    app = FastAPI(
        title="Student Expense Tracker Classification API",
        version="1.0.0",
        description="Expense category inference for sanitized VND transaction descriptions.",
    )

    active_provider: ClassificationProvider = provider or GeminiFlashProvider()
    active_limiter = rate_limiter or SlidingWindowRateLimiter(RateLimitConfig())

    @app.exception_handler(RequestValidationError)
    async def validation_exception_handler(
        _request: Request,
        _exc: RequestValidationError,
    ) -> JSONResponse:
        return JSONResponse(
            status_code=422,
            content=ErrorResponse(code=ErrorCodeEnum.INVALID_INPUT).model_dump(),
        )

    @app.post(
        "/v1/classify",
        response_model=ClassifyResult,
        responses={
            413: {"description": "Request body exceeds the configured limit"},
            422: {"model": ErrorResponse},
            429: {"model": ErrorResponse},
            503: {"model": ErrorResponse},
        },
    )
    async def classify_expense(request: Request) -> JSONResponse:
        raw_body = bytearray()
        async for chunk in request.stream():
            if len(raw_body) + len(chunk) > max_body_bytes:
                return JSONResponse(status_code=413, content={"detail": "Payload too large"})
            raw_body.extend(chunk)

        client_key = request.client.host if request.client else "unknown"
        if not active_limiter.allow(client_key):
            return JSONResponse(
                status_code=429,
                content=ErrorResponse(code=ErrorCodeEnum.RATE_LIMITED).model_dump(),
            )

        try:
            payload = ClassifyRequest.model_validate_json(raw_body)
        except Exception:
            return JSONResponse(
                status_code=422,
                content=ErrorResponse(code=ErrorCodeEnum.INVALID_INPUT).model_dump(),
            )

        try:
            category = await active_provider.classify(payload.description)
            result = ClassifyResult(category=category)
        except (ProviderError, ValueError):
            return JSONResponse(
                status_code=503,
                content=ErrorResponse(code=ErrorCodeEnum.PROVIDER_UNAVAILABLE).model_dump(),
            )

        return JSONResponse(status_code=200, content=result.model_dump())

    return app


app = create_app()
