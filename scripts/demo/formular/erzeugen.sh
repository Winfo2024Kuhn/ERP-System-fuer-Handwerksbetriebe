#!/usr/bin/env bash
# Erzeugt Briefbogen (Seite 1, Folgeseiten) und Firmenlogo der Demo-Firma als PNG aus den
# HTML-Dateien in quelle/ (Google Chrome headless) und daraus die Formular-Vorlage
# standard.json (quelle/vorlage.py). Nur nach Änderungen an quelle/ nötig;
# PNGs und standard.json sind eingecheckt.
set -euo pipefail
cd "$(dirname "$0")"
chrome="${CHROME:-/Applications/Google Chrome.app/Contents/MacOS/Google Chrome}"
bild() { # Quelle Ziel Breite Höhe [Hintergrund]
    "$chrome" --headless=new --disable-gpu --hide-scrollbars --force-device-scale-factor=2.5 \
        --window-size="$3,$4" ${5:+--default-background-color=$5} --allow-file-access-from-files \
        --screenshot="$PWD/$2" "file://$PWD/quelle/$1" >/dev/null 2>&1
}
bild briefbogen-seite1.html briefbogen-seite1.png 595 842
bild briefbogen-folgeseite.html briefbogen-folgeseite.png 595 842
bild logo.html logo.png 220 60 00000000
echo "Briefbogen und Logo erzeugt."
python3 -I quelle/vorlage.py
