FROM python:3.12-slim

ENV PYTHONDONTWRITEBYTECODE=1 \
    PYTHONUNBUFFERED=1 \
    PIP_NO_CACHE_DIR=1

WORKDIR /app

RUN groupadd --system simap && useradd --system --gid simap simap

COPY pyproject.toml README.md ./
COPY src ./src

RUN pip install --no-cache-dir .

USER simap

EXPOSE 8001

HEALTHCHECK --interval=15s --timeout=5s --start-period=10s --retries=3 \
  CMD python -c "import urllib.request; urllib.request.urlopen('http://127.0.0.1:8001/health', timeout=3)" || exit 1

CMD ["uvicorn", "simap_ai.infrastructure.main:app", "--host", "0.0.0.0", "--port", "8001"]
