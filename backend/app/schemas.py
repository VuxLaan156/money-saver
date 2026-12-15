from __future__ import annotations

from enum import Enum
from pydantic import BaseModel, ConfigDict, Field, field_validator


class ExpenseCategoryEnum(str, Enum):
    FOOD_DINING = "FOOD_DINING"
    TRANSPORTATION = "TRANSPORTATION"
    SHOPPING = "SHOPPING"
    STUDY = "STUDY"
    UTILITIES = "UTILITIES"
    OTHER = "OTHER"
    UNCATEGORIZED = "UNCATEGORIZED"


class ErrorCodeEnum(str, Enum):
    INVALID_INPUT = "INVALID_INPUT"
    RATE_LIMITED = "RATE_LIMITED"
    PROVIDER_UNAVAILABLE = "PROVIDER_UNAVAILABLE"


class ClassifyRequest(BaseModel):
    model_config = ConfigDict(extra="forbid")

    description: str = Field(..., min_length=1, max_length=160)

    @field_validator("description")
    @classmethod
    def must_contain_non_whitespace(cls, value: str) -> str:
        if not any(not ch.isspace() for ch in value):
            raise ValueError("description must contain non-whitespace characters")
        return value


class ClassifyResult(BaseModel):
    model_config = ConfigDict(extra="forbid")

    category: ExpenseCategoryEnum


class ErrorResponse(BaseModel):
    model_config = ConfigDict(extra="forbid")

    code: ErrorCodeEnum
