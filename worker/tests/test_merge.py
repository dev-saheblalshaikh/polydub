from dubber.merge import merge_words


def test_merge_uses_largest_overlap_and_nearest_fallback():
    words = [
        {"start": 1, "end": 2, "text": "one"},
        {"start": 4, "end": 5, "text": "two"},
    ]
    turns = [
        {"start": 0, "end": 1.5, "speaker": "A"},
        {"start": 1.5, "end": 3, "speaker": "B"},
    ]
    result = merge_words(words, turns)
    assert [segment.speaker for segment in result] == ["A", "B"]


def test_merge_splits_on_pause_and_duration():
    words = [{"start": i, "end": i + 1, "text": str(i)} for i in range(16)]
    result = merge_words(words, [{"start": 0, "end": 20, "speaker": "A"}])
    assert len(result) == 2
    assert result[0].end - result[0].start <= 15


def test_merge_splits_after_sentence_punctuation():
    words = [
        {"start": 0, "end": 0.2, "text": "Hello."},
        {"start": 0.2, "end": 0.4, "text": "Next"},
    ]
    result = merge_words(words, [{"start": 0, "end": 1, "speaker": "A"}])
    assert [segment.text for segment in result] == ["Hello.", "Next"]


def test_merge_keeps_single_middle_word_with_surrounding_speaker():
    words = [
        {"start": 0, "end": 1, "text": "Hello"},
        {"start": 1, "end": 2, "text": "there"},
        {"start": 2, "end": 3, "text": "friend."},
    ]
    turns = [
        {"start": 0, "end": 1, "speaker": "A"},
        {"start": 1, "end": 2, "speaker": "B"},
        {"start": 2, "end": 3, "speaker": "A"},
    ]
    result = merge_words(words, turns)
    assert len(result) == 1
    assert result[0].speaker == "A"


def test_zero_length_word_inside_turn_uses_containing_speaker():
    turns = [
        {"start": 54.064, "end": 54.132, "speaker": "SPEAKER_01"},
        {"start": 54.132, "end": 59.937, "speaker": "SPEAKER_00"},
    ]
    words = [{"start": 56.66, "end": 56.66, "text": "word"}]
    result = merge_words(words, turns)
    assert result[0].speaker == "SPEAKER_00"
