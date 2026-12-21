FROM python:3.12-slim AS builder
RUN apt-get update && apt-get install -y --no-install-recommends git ca-certificates
COPY zfsoft/requirements.txt /build/requirements.txt
RUN python -m venv /opt/venv && /opt/venv/bin/pip install --no-cache-dir -r /build/requirements.txt

FROM python:3.12-slim
ENV PYTHONDONTWRITEBYTECODE=1
COPY --from=builder /opt/venv /opt/venv
WORKDIR /srv/adapter
COPY common/ adapters/common/
COPY zfsoft/app/ adapters/zfsoft/app/
USER 10001:10001
EXPOSE 8000
CMD ["/opt/venv/bin/uvicorn", "adapters.zfsoft.app.main:create_app", "--factory", "--host", "0.0.0.0", "--port", "8000", "--no-access-log"]
