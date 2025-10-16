from pathlib import Path

from fastapi import FastAPI, File, Form, HTTPException, UploadFile

app = FastAPI(title="File Ingest API")

UPLOAD_ROOT = Path(__file__).resolve().parent / "uploads"
UPLOAD_ROOT.mkdir(parents=True, exist_ok=True)


def _next_available_path(base_path: Path) -> Path:
    """Return a unique path, suffixing a counter when the name already exists."""
    if not base_path.exists():
        return base_path

    stem = base_path.stem
    suffix = base_path.suffix
    for idx in range(1, 1_000_000):
        candidate = base_path.with_name(f"{stem}_{idx}{suffix}")
        if not candidate.exists():
            return candidate

    raise RuntimeError("Unable to allocate unique filename.")


def _sanitize_filename(raw_name: str) -> str:
    """Drop dangerous path components and trim whitespace."""
    return Path(raw_name).name.strip()


async def _write_stream(file: UploadFile, target_path: Path) -> None:
    """Stream chunks to disk so large uploads avoid memory pressure."""
    with target_path.open("wb") as buffer:
        while True:
            chunk = await file.read(64 * 1024)
            if not chunk:
                break
            buffer.write(chunk)


@app.post("/files")
async def receive_file(
    file: UploadFile = File(..., description="Binary file stream"),
    filename: str = Form(..., description="Desired filename on disk"),
):
    """Receive a streamed upload plus filename metadata and persist it locally."""
    safe_name = _sanitize_filename(filename)
    if not safe_name:
        raise HTTPException(status_code=400, detail="Invalid filename.")

    target_path = _next_available_path(UPLOAD_ROOT / safe_name)

    await _write_stream(file, target_path)
    await file.close()

    relative_path = target_path.relative_to(UPLOAD_ROOT.parent)
    return {"status": "ok", "path": str(relative_path)}

"""
curl -X POST http://localhost:8080/files \
  -F "filename=my-audio.mp3" \
  -F "file=@/path/to/my-audio.mp3"

"""