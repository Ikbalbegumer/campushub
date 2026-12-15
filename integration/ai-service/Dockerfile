# Grup 5 (AI Service) icin GECICI entegrasyon katmani.
#
# Grup 5'in kodu GitHub'dan oldugu gibi alinir ("upstream"). Tek fark: model float16 yerine float32
# calisir. float16, Codespaces'in islemcisinde bir siniflandirmayi ~9 sn'ye cikariyordu (float32: ~1,5 sn);
# Club/Event beklemeyip her etkinlige OTHER yaziyordu. Kategoriler degismez, bellek kullanimi artar.
# Grup 5 bunu kendi reposunda duzeltince bu dosya silinip compose'da onlarin adresi kullanilabilir.
FROM python:3.11-slim

ENV PYTHONDONTWRITEBYTECODE=1 \
    PYTHONUNBUFFERED=1 \
    HOST=0.0.0.0 \
    PORT=8005

WORKDIR /app

RUN apt-get update \
    && apt-get install -y --no-install-recommends curl \
    && rm -rf /var/lib/apt/lists/*

COPY --from=upstream requirements.txt .
RUN pip install --no-cache-dir --extra-index-url https://download.pytorch.org/whl/cpu -r requirements.txt

COPY --from=upstream app ./app
RUN f=app/models/classifier.py \
    && grep -q 'self\._pipeline = loaded' "$f" \
    && sed -i 's/self\._pipeline = loaded/loaded.model.float(); self._pipeline = loaded/' "$f"

RUN useradd --create-home appuser
USER appuser

EXPOSE 8005
HEALTHCHECK --interval=10s --timeout=3s --start-period=300s --retries=3 \
    CMD curl -f http://localhost:${PORT}/health || exit 1
CMD ["sh", "-c", "uvicorn app.main:app --host ${HOST} --port ${PORT}"]
