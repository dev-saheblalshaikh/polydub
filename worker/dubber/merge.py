from collections.abc import Iterable

from dubber.models import Segment


def _speaker_for_word(word: dict, turns: list[dict]) -> str:
    start, end = float(word["start"]), float(word["end"])
    overlaps = [(max(0.0, min(end, t["end"]) - max(start, t["start"])), t) for t in turns]
    if overlaps:
        best_overlap, best_turn = max(overlaps, key=lambda item: item[0])
        if best_overlap > 0:
            return str(best_turn["speaker"])
        nearest = min(turns, key=lambda t: min(abs(start - t["end"]), abs(end - t["start"])))
        return str(nearest["speaker"])
    return "unknown"


def merge_words(words: Iterable[dict], turns: Iterable[dict]) -> list[Segment]:
    """Assign words to speakers and group them by speaker, pause, and duration."""
    turn_list = list(turns)
    segments: list[Segment] = []
    current: dict | None = None
    for word in words:
        start, end = float(word["start"]), float(word["end"])
        speaker = _speaker_for_word(word, turn_list)
        sentence_end = str(word["text"]).strip().endswith((".", "?", "!", "।"))
        if current is None or speaker != current["speaker"] or start - current["end"] > 0.8 or end - current["start"] > 15:
            if current is not None:
                segments.append(Segment(**current))
            current = {"start": start, "end": end, "speaker": speaker, "text": str(word["text"]).strip()}
        else:
            current["end"] = end
            current["text"] = f'{current["text"]} {str(word["text"]).strip()}'.strip()
        if sentence_end:
            segments.append(Segment(**current))
            current = None
    if current is not None:
        segments.append(Segment(**current))
    return segments
