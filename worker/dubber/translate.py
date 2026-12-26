import json
import os
import time
from pathlib import Path
from typing import Any

from dubber.models import Segment


def group_segments(segments: list[Segment]) -> list[Segment]:
    """Join nearby same-speaker segments without changing the source JSON."""
    grouped: list[Segment] = []
    for segment in segments:
        if grouped:
            previous = grouped[-1]
            gap = segment.start - previous.end
            duration = segment.end - previous.start
            if previous.speaker == segment.speaker and gap <= 1.2 and duration <= 30:
                grouped[-1] = previous.model_copy(
                    update={
                        "end": segment.end,
                        "text": f"{previous.text} {segment.text}".strip(),
                    }
                )
                continue
        grouped.append(segment)
    return grouped


def _glossary() -> list[str]:
    path = Path(__file__).parent.parent / "glossary.txt"
    return [
        line.strip()
        for line in path.read_text(encoding="utf-8").splitlines()
        if line.strip()
    ]


def _is_retryable(exc: Exception) -> bool:
    status = getattr(exc, "status_code", None) or getattr(exc, "code", None)
    return status == 429 or (isinstance(status, int) and status >= 500)


def _parse_response(response: Any, expected_ids: set[str]) -> dict[str, str]:
    payload = json.loads(response.text)
    items = (
        payload.get("translations", payload) if isinstance(payload, dict) else payload
    )
    if not isinstance(items, list):
        raise ValueError("translation response must contain a list")
    result: dict[str, str] = {}
    for item in items:
        item_id, text = str(item.get("id", "")), str(item.get("text", "")).strip()
        if item_id in result or item_id not in expected_ids or not text:
            raise ValueError("translation response has invalid or duplicate IDs")
        result[item_id] = text
    if set(result) != expected_ids:
        raise ValueError("translation response is missing segment IDs")
    return result


def _translate_batch(
    client: Any,
    batch: list[Segment],
    target: str,
    model: str,
    glossary: list[str],
    speaker_genders: dict[str, str],
) -> dict[str, str]:
    items = [
        {
            "id": str(index),
            "speaker": segment.speaker,
            "speaker_gender": speaker_genders[segment.speaker],
            "duration": round(segment.end - segment.start, 3),
            "text": segment.text,
        }
        for index, segment in enumerate(batch)
    ]
    prompt = (
        f"Translate the following segments to {target}. Return JSON only as "
        '{"translations":[{"id":"...","text":"..."}]}. Keep every id exactly once. '
        "Use natural spoken language that can be said within each duration. "
        "First-person verbs and adjectives must agree with speaker_gender. Forms addressing or "
        "describing the other speaker must agree with that person's gender. Do not include speaker "
        "or speaker_gender in the output. Use formal 'aap' style in Hindi and the equivalent formal "
        "style in Marathi. "
        f"Keep these terms in English: {', '.join(glossary)}. Segments: {json.dumps(items, ensure_ascii=False)}"
    )
    expected = {item["id"] for item in items}
    last_error: Exception | None = None
    for attempt in range(5):
        try:
            response = client.models.generate_content(
                model=model,
                contents=prompt,
                config={"response_mime_type": "application/json"},
            )
            return _parse_response(response, expected)
        except Exception as exc:
            last_error = exc
            if attempt == 4 or (
                not _is_retryable(exc) and not isinstance(exc, ValueError)
            ):
                break
            time.sleep(2 ** (attempt + 1))
    raise RuntimeError(
        f"translation failed after retries: {last_error}"
    ) from last_error


def translate_segments(
    segments: list[Segment],
    target: str,
    source_language: str,
    api_key: str | None = None,
    client: Any | None = None,
    model: str | None = None,
    speaker_genders: dict[str, str] | None = None,
) -> list[Segment]:
    """Translate segments in batches, preserving IDs and source segment metadata."""
    if target not in {"en", "hi", "mr"}:
        raise ValueError(f"Unsupported target language: {target}")
    if source_language.lower() == target:
        return [
            segment.model_copy(update={"translation": segment.text})
            for segment in segments
        ]
    key = api_key or os.getenv("GEMINI_API_KEY")
    if not key:
        raise RuntimeError("GEMINI_API_KEY is required for translation")
    if client is None:
        try:
            from google import genai
        except ImportError as exc:
            raise RuntimeError("google-genai is required for translation") from exc
        client = genai.Client(api_key=key)
    chosen_model = model or os.getenv("GEMINI_MODEL") or "gemini-3.8-flash"
    glossary = _glossary()
    genders = speaker_genders or {segment.speaker: "male" for segment in segments}
    translated: list[Segment] = []
    for offset in range(0, len(segments), 20):
        batch = segments[offset : offset + 20]
        values = _translate_batch(
            client, batch, target, chosen_model, glossary, genders
        )
        translated.extend(
            segment.model_copy(update={"translation": values[str(index)]})
            for index, segment in enumerate(batch)
        )
    return translated
