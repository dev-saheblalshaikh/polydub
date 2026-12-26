FROM python:3.11-slim
ENV DEBIAN_FRONTEND=noninteractive \
    PIP_NO_CACHE_DIR=1 \
    PYTHONUNBUFFERED=1 \
    HF_HOME=/home/polydub/.cache/huggingface
RUN apt-get update && apt-get install -y --no-install-recommends ffmpeg curl ca-certificates unzip \
    && curl -fsSL https://deno.land/install.sh | sh \
    && mv /root/.deno/bin/deno /usr/local/bin/deno \
    && rm -rf /var/lib/apt/lists/*
RUN useradd --system --create-home --uid 10001 polydub
WORKDIR /app
COPY worker/requirements.txt worker/requirements-ml.txt /tmp/
RUN pip install --index-url https://download.pytorch.org/whl/cpu torch torchaudio \
    && pip install -r /tmp/requirements.txt -r /tmp/requirements-ml.txt
COPY worker /app/worker
RUN pip install -e /app/worker && mkdir -p /app/work /home/polydub/.cache/huggingface /home/polydub/.cache/torch \
    && chown -R polydub:polydub /app /home/polydub/.cache
USER polydub
WORKDIR /app/worker
EXPOSE 8000
CMD ["uvicorn", "dubber.api:app", "--host", "0.0.0.0", "--port", "8000"]
