from pydantic import BaseModel


class Segment(BaseModel):
    start: float
    end: float
    speaker: str
    text: str
    translation: str | None = None


class JobManifest(BaseModel):
    source: str
    work_dir: str
    audio_path: str | None
