FROM python:3.12-slim

WORKDIR /app

COPY requirements.txt ./
RUN pip install --no-cache-dir -r requirements.txt

COPY simulador ./simulador
COPY simulador_lecturas.py escenarios.example.json ./

ENV PYTHONUNBUFFERED=1

ENTRYPOINT ["python", "-m", "simulador"]
