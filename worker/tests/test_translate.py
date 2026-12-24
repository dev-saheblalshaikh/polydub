import json
from unittest.mock import patch

import pytest

from dubber.models import Segment
from dubber.translate import translate_segments


class FakeResponse:
    def __init__(self, payload):
        self.text = json.dumps(payload)


class FakeClient:
    def __init__(self, responses):
        self.responses = iter(responses)
        self.prompts = []
        self.models = self

    def generate_content(self, **kwargs):
        self.prompts.append(kwargs)
        response = next(self.responses)
        if isinstance(response, Exception):
            raise response
        return FakeResponse(response)


def segments(count):
    return [Segment(start=i, end=i + 1, speaker="A", text=f"text {i}") for i in range(count)]


def test_translation_batches_by_20_and_includes_durations():
    items = [{"id": str(i), "text": f"hi {i}"} for i in range(20)]
    client = FakeClient([{"translations": items}, {"translations": [{"id": "0", "text": "last"}]}])
    result = translate_segments(segments(21), "hi", "en", api_key="secret", client=client)
    assert len(client.prompts) == 2
    assert '"duration": 1' in client.prompts[0]["contents"]
    assert result[-1].translation == "last"


def test_translation_retries_missing_ids():
    client = FakeClient([{"translations": [{"id": "0", "text": "only"}]}] * 5)
    with patch("dubber.translate.time.sleep") as sleep, pytest.raises(RuntimeError, match="after retries"):
        translate_segments(segments(2), "hi", "en", api_key="secret", client=client)
    assert len(client.prompts) == 5
    assert [call.args[0] for call in sleep.call_args_list] == [2, 4, 8, 16]


def test_translation_retries_rate_limit():
    error = RuntimeError("rate limit")
    error.status_code = 429
    client = FakeClient([error, {"translations": [{"id": "0", "text": "ok"}]}])
    assert translate_segments(segments(1), "hi", "en", api_key="secret", client=client)[0].translation == "ok"


def test_same_language_does_not_call_api():
    client = FakeClient([])
    result = translate_segments(segments(1), "en", "EN", api_key=None, client=client)
    assert result[0].translation == result[0].text
    assert not client.prompts


def test_missing_key():
    with pytest.raises(RuntimeError, match="GEMINI_API_KEY"):
        translate_segments(segments(1), "hi", "en", api_key="", client=FakeClient([]))


def test_empty_model_uses_new_default(monkeypatch):
    monkeypatch.setenv("GEMINI_MODEL", "")
    client = FakeClient([{"translations": [{"id": "0", "text": "ok"}]}])
    translate_segments(segments(1), "hi", "en", api_key="secret", client=client)
    assert client.prompts[0]["model"] == "gemini-3.8-flash"


def test_client_error_400_is_not_retried():
    error = RuntimeError("bad request")
    error.status_code = 400
    client = FakeClient([error])
    with pytest.raises(RuntimeError, match="after retries"):
        translate_segments(segments(1), "hi", "en", api_key="secret", client=client)
    assert len(client.prompts) == 1
