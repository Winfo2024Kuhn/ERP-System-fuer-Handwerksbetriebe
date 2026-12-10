#!/bin/bash
# Hält die ERP-Demo an (macOS und Linux). Die Eingaben bleiben erhalten; "Demo starten"
# macht dort weiter. Gegenstück für Windows: "Demo beenden.cmd".
set -u
cd "$(dirname "$0")" || exit 1
docker compose --profile laden stop
echo "Die Demo ist angehalten."
