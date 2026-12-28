FROM python:3.13-slim
ENV PYTHONDONTWRITEBYTECODE=1 PYTHONUNBUFFERED=1
WORKDIR /app
COPY cloud/server.py /app/server.py
RUN useradd --system --uid 10001 --create-home aura && mkdir -p /data && chown -R aura:aura /app /data
USER aura
ENV AURA_CLOUD_HOST=0.0.0.0 AURA_CLOUD_PORT=8080 AURA_CLOUD_DATA=/data
EXPOSE 8080
HEALTHCHECK --interval=30s --timeout=5s --start-period=10s --retries=3 CMD python -c "import urllib.request; urllib.request.urlopen('http://127.0.0.1:8080/healthz', timeout=3).read()"
CMD ["python", "-u", "/app/server.py"]
