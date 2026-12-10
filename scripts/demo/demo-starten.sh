#!/usr/bin/env bash
# Startet die Vorführ-Demo mit Images aus DIESEM Checkout (zum Entwickeln und Testen
# der Demo-Daten). Wer nur vorführen oder ausprobieren will, braucht das nicht: Das
# fertige Paket (scripts/demo/paket, als ERP-Demo.zip im GitHub-Release "demo") holt
# die veröffentlichten Images und startet per Doppelklick.
#
# Aufruf aus dem Projektordner:   scripts/demo/demo-starten.sh
# Zurücksetzen / Beenden: wie im Paket, mit denselben Images, z. B.
#   ERP_IMAGE=erp-demo-app:lokal ERP_DEMO_IMAGE=erp-demo-daten:lokal \
#       "scripts/demo/paket/Demo zuruecksetzen.command"
set -euo pipefail

cd "$(dirname "$0")/../.."

echo "ERP bauen (der erste Build dauert einige Minuten) ..."
docker build -t erp-demo-app:lokal .
echo "Demo-Image bauen ..."
docker build -t erp-demo-daten:lokal scripts/demo

export ERP_IMAGE=erp-demo-app:lokal ERP_DEMO_IMAGE=erp-demo-daten:lokal
exec "scripts/demo/paket/Demo starten.command"
