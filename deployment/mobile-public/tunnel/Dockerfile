FROM cloudflare/cloudflared:latest@sha256:1984c699f48667554b8249e4f4953bf3d217ec20a9f6974a3770fb79712087e4 AS cloudflared
FROM python:3.15-slim@sha256:0f67aa500f18586fe4e9bb124c4431661e28e5254fddab76027fc8b8fc751b8a
COPY --from=cloudflared /usr/local/bin/cloudflared /usr/local/bin/cloudflared
COPY run.py /opt/tunnel/run.py
USER 65532:65532
ENTRYPOINT ["python", "-u", "/opt/tunnel/run.py"]
