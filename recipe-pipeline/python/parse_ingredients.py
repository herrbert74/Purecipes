#!/usr/bin/env python3
"""Batch wrapper around ingredient-parser-nlp.

Reads a JSON array of raw ingredient strings from stdin and writes a JSON array
of structured parse objects to stdout.
"""

import json
import sys
from typing import Any

import ingredient_parser
from ingredient_parser import parse_multiple_ingredients


def _serialize_text(item: Any) -> dict[str, Any] | None:
    if item is None:
        return None
    return {
        "text": item.text,
        "confidence": round(float(item.confidence), 4),
        "starting_index": int(item.starting_index),
    }


def _serialize_amount(amount: Any) -> dict[str, Any]:
    if hasattr(amount, "amounts"):
        return {
            "composite": True,
            "text": amount.text,
            "join": getattr(amount, "join", ""),
            "subtractive": bool(getattr(amount, "subtractive", False)),
            "amounts": [_serialize_amount(sub) for sub in amount.amounts],
        }
    return {
        "composite": False,
        "text": amount.text,
        "quantity": str(amount.quantity) if amount.quantity != "" else "",
        "quantity_max": str(amount.quantity_max) if amount.quantity_max != "" else "",
        "unit": str(amount.unit) if amount.unit != "" else "",
        "confidence": round(float(amount.confidence), 4),
        "approximate": bool(getattr(amount, "APPROXIMATE", False)),
        "singular": bool(getattr(amount, "SINGULAR", False)),
        "range": bool(getattr(amount, "RANGE", False)),
        "multiplier": bool(getattr(amount, "MULTIPLIER", False)),
        "prepared_ingredient": bool(getattr(amount, "PREPARED_INGREDIENT", False)),
    }


def _serialize_foundation_food(food: Any) -> dict[str, Any]:
    return {
        "text": food.text,
        "confidence": round(float(food.confidence), 4),
        "fdc_id": food.fdc_id,
        "data_type": food.data_type,
        "name_index": int(food.name_index),
    }


def parse_batch(
    sentences: list[str],
    separate_names: bool = True,
    foundation_foods: bool = False,
) -> dict[str, Any]:
    parsed = parse_multiple_ingredients(
        sentences,
        separate_names=separate_names,
        foundation_foods=foundation_foods,
        string_units=True,
    )
    results = []
    for item in parsed:
        results.append(
            {
                "sentence": item.sentence,
                "names": [_serialize_text(n) for n in item.name],
                "size": _serialize_text(item.size),
                "amounts": [_serialize_amount(a) for a in item.amount],
                "preparation": _serialize_text(item.preparation),
                "comment": _serialize_text(item.comment),
                "purpose": _serialize_text(item.purpose),
                "foundation_foods": [
                    _serialize_foundation_food(f) for f in (item.foundation_foods or [])
                ],
            }
        )
    return {
        "parser": "ingredient-parser-nlp",
        "version": ingredient_parser.__version__,
        "results": results,
    }


def main() -> None:
    payload = json.load(sys.stdin)
    if isinstance(payload, list):
        sentences = payload
        separate_names = True
        foundation_foods = False
    else:
        sentences = payload.get("sentences", [])
        separate_names = bool(payload.get("separate_names", True))
        foundation_foods = bool(payload.get("foundation_foods", False))
    output = parse_batch(
        sentences,
        separate_names=separate_names,
        foundation_foods=foundation_foods,
    )
    json.dump(output, sys.stdout, ensure_ascii=False)
    sys.stdout.write("\n")


if __name__ == "__main__":
    main()
