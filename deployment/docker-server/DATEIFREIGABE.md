# Ordner-Freigabe ohne Windows

Teil der Anleitung [ERP Handwerk beim Kunden](README.md). Einrichten Schritt für Schritt:
[EINRICHTEN.md](EINRICHTEN.md).

Excel-Tabellen und Zeichnungen (HiCAD, Tenado) öffnet das ERP über das Hilfsprogramm
„Dateien direkt am PC öffnen“ direkt aus dem gemeinsamen Ordner – alle arbeiten an derselben
Datei, es entstehen keine Kopien. Den Ordner dafür gibt der Dienst `dateifreigabe` frei:

- Ein eigener Container mit **Tailscale** und **Samba**. Er ist ein eigenes Gerät im
  Tailscale-Netz (`erp-dateien`) und gibt nur den Datei-Ordner der Uploads frei
  (`DATEIFREIGABE_ORDNER`, Standard `CADdrawings`), nicht den Rest.
- Erreichbar **nur über Tailscale** – im Büro wie unterwegs unter demselben Namen,
  z. B. `\\erp-dateien.<tailnet>.ts.net\CADdrawings`. Im Firmennetz ist kein Port offen,
  Windows-Freigabe, Windows-Konto und Windows-Firewall spielen keine Rolle mehr.
- Benutzer `erp-dateien` mit einem Passwort, das der Container beim ersten Start zufällig
  erzeugt. Niemand muss es kennen: Er meldet Adresse und Zugang dem ERP (Volume
  `dateifreigabe_status`, für das ERP nur lesbar). Die Einrichtung des Hilfsprogramms legt
  den Zugang auf jedem PC ab (Windows: Anmeldeinformationen per `cmdkey`, Mac: Schlüsselbund).
  Im automatischen Update, das die PCs ohne Anmeldung holen, steht er nie.
- Die [tägliche Sicherung](README.md#tägliche-sicherung) nimmt den Ordner automatisch mit – er liegt
  in den Uploads.

**Vorher in den Tailscale-Regeln** (Admin-Konsole → *Access controls*):

```jsonc
"tagOwners": { "tag:erp-dateien": ["autogroup:admin"] },
"grants": [
  // Ordner-Freigabe des ERP: eigene Geräte und Laptops für unterwegs, nur Port 445
  {"src": ["autogroup:member", "tag:remote"], "dst": ["tag:erp-dateien"], "ip": ["tcp:445"]},
],
"tests": [
  {"src": "tag:remote", "accept": ["tag:erp-dateien:445"]},
  {"src": "tag:handy",  "deny":   ["tag:erp-dateien:445"]},
],
```

Handys (`tag:handy`) bekommen keinen Zugang. Jeder PC, der Dateien öffnen soll – auch im
Büro –, braucht Tailscale und muss nach diesen Regeln dürfen.

**Einschalten** (im ERP-Ordner):

```bash
docker compose exec updater bash /erp/dateifreigabe.sh
```

Das Skript trägt `COMPOSE_PROFILES=dateifreigabe` in die `.env` ein, baut und startet den
Dienst und zeigt beim ersten Mal einen **Anmelde-Link**: im Browser öffnen und mit dem
Admin-Konto von Tailscale bestätigen (ohne Link: `DATEIFREIGABE_TS_AUTHKEY` in der `.env`).
Am Ende nennt es die Adresse. Danach:

1. `docker compose up -d` auf dem Rechner selbst.
2. Im ERP unter *Einstellungen → Dateien* auf **„Diese Adresse eintragen“** klicken und
   speichern. Die PCs mit dem Hilfsprogramm holen sich die neue Adresse beim nächsten Klick
   auf eine Datei selbst.
3. Damit die PCs den Zugang bekommen, das Hilfsprogramm einmal neu einrichten
   (*Einstellungen → Dateien → „Dateien direkt am PC öffnen“*).

**Umziehen aus einem Windows-Ordner** (`UPLOADS_ORDNER` gesetzt, z. B.
`C:\Kalkulationsprogramm\uploads`):

```bash
docker compose exec updater bash /erp/dateifreigabe.sh --umziehen
```

Das hält das ERP kurz an, kopiert alle Uploads ins Volume `app_uploads` (Besitzer: der
Benutzer des ERP), vergleicht Anzahl und Größe der Dateien, leert `UPLOADS_ORDNER` in der
`.env` (mit Datum und altem Pfad als Kommentar) und startet das ERP mit dem Volume neu.
Scheitert etwas, läuft das ERP weiter mit dem alten Ordner, und nichts ist umgestellt. **Der
alte Ordner bleibt unverändert liegen** – er wird nicht mehr benutzt. Danach unbedingt
`docker compose up -d`: Erst dann sichert auch der Updater das Volume. Bis dahin meldet die
tägliche Sicherung „Die hochgeladenen Dateien sind umgezogen …“. Eine alte Windows-Freigabe
des Ordners danach abschalten, damit niemand mehr in die Reserve speichert.

**Bestehende Installation umstellen** (z. B. bisher Windows-Freigabe von
`C:\Kalkulationsprogramm\uploads`), in dieser Reihenfolge:

1. ERP auf den neuen Stand bringen: Nachtupdate abwarten oder in Docker Desktop
   `erp-jetzt-aktualisieren` starten. Ab dieser Fassung holt sich das Hilfsprogramm an den PCs
   eine neue Ordner-Adresse beim ersten Klick selbst.
2. Die Dateien dieses Ordners auf den Rechner kopieren (siehe [Alltag](README.md#alltag), letzter
   Absatz): mindestens `docker-compose.yml`, `sicherung.sh`, `dateifreigabe.sh`,
   `dateifreigabe-aktualisieren.sh` und die Ordner `dateifreigabe/` und `updater/`. `.env`,
   `app.env`, `sicherungen/`, `logs/` und `.status/` nicht überschreiben.
3. Tailscale-Regeln ergänzen (oben).
4. `docker compose up -d` – bindet das Status-Volume im ERP und die Prüfung im Updater ein.
5. Allen sagen, dass sie offene Excel-Dateien und Zeichnungen schließen. Dann die alte
   Windows-Freigabe des Ordners entfernen (Rechtsklick auf den Ordner → *Eigenschaften →
   Freigabe → Erweiterte Freigabe* → Haken weg) und die Firewall-Regel von
   `Freigabe-Tailscale.ps1` mit `.\Freigabe-Tailscale.ps1 -Entfernen`. Was ab jetzt noch in den
   alten Ordner gespeichert würde, käme beim Umzug nicht mit.
6. `docker compose exec updater bash /erp/dateifreigabe.sh --umziehen`, Anmelde-Link bestätigen.
   Das Skript prüft vorher den freien Platz und legt eine Kopie der `.env` daneben
   (`.env.vor-dateifreigabe-…`). Unter Docker Desktop sieht es nur den Platz in Dockers
   eigener Platte; die liegt auf C: – dort muss also mindestens so viel frei sein, wie die
   Uploads groß sind. Lag im Volume schon eine gleichnamige Datei, bleibt sie als
   `<Name>.vor-umzug-<Datum>` daneben liegen; die darf man löschen, wenn klar ist, dass die
   umgezogene Fassung die richtige ist.
7. `docker compose up -d`
8. Im ERP: *Einstellungen → Dateien* → „Diese Adresse eintragen“ (bzw. „Adresse und Ordner
   eintragen“) → speichern.
9. An jedem PC das Hilfsprogramm einmal neu einrichten (bringt den Zugang mit) und eine
   Excel-Datei, eine HiCAD- und eine Tenado-Zeichnung öffnen. Der alte Ordner bleibt als
   Reserve liegen.

**Gut zu wissen:**
- Mac-Finder-Infos speichert die Freigabe als erweiterte Attribute (keine `._`-Dateien),
  wenn der Ordner das kann – im Volume immer, in einem Windows-Ordner nicht.
- Für direkte Verbindungen zu den PCs ist UDP-Port `41642` freigegeben
  (`DATEIFREIGABE_UDP_PORT`). Ohne ihn läuft alles über die Tailscale-Relais – langsamer,
  aber es geht.
- Log: `docker compose logs dateifreigabe`. Adresse und Zustand: `docker compose ps`.
- **Passwort wechseln** (z. B. wenn ein Laptop weg ist – vorher das Gerät in der
  Tailscale-Konsole entfernen): `docker compose exec dateifreigabe rm /var/lib/dateifreigabe/passwort`
  (oder ein eigenes in `DATEIFREIGABE_PASSWORT`), dann `docker compose restart dateifreigabe`
  und das Hilfsprogramm an allen PCs neu einrichten.
- **Ohne Tag** (`DATEIFREIGABE_TAG=` leer) läuft die Anmeldung des Geräts nach 180 Tagen ab,
  und der Ordner ist dann weg. In der Tailscale-Konsole beim Gerät *Disable key expiry*
  wählen. Mit Tag (Standard) läuft sie nicht ab.
- **Bewusst in Kauf genommen:** Alle PCs nutzen ein gemeinsames Konto. Während der
  Einrichtung steht das Passwort kurz in einer Befehlszeile (`cmdkey` unter Windows,
  `security` bzw. `bash -c` am Mac). Programme, die Befehlszeilen mitschreiben, können es
  dort sehen. Am Mac darf jedes Programm des angemeldeten Benutzers den Eintrag im
  Schlüsselbund ohne Rückfrage lesen (`-T /usr/bin/security`), sonst könnte das Hilfsprogramm
  nicht ohne Dialog verbinden. Die Windows-Einrichtungsdatei löscht sich nach dem Lauf
  selbst. Den Ordner erreicht trotzdem nur, wer im eigenen Tailnet ist und nach den Regeln
  auf Port 445 darf.
- Ausschalten: `dateifreigabe` aus `COMPOSE_PROFILES` in der `.env` nehmen und
  `docker compose stop dateifreigabe`. Das Gerät dann in der Tailscale-Konsole entfernen.
  Das nächtliche Update lässt eine ausgeschaltete oder angehaltene Freigabe in Ruhe.

**Updates (Tailscale, Samba, Systempakete) kommen von selbst:** Jede Nacht um 4:30 Uhr
(`DATEIFREIGABE_UPDATE_ZEITPLAN`, nach Sicherung und Nachtupdate) baut der Updater das Image
mit `dateifreigabe-aktualisieren.sh` neu – mit dem neuesten `tailscale/tailscale:stable` und
den neuesten Alpine-Paketen. Dann vergleicht er die Tailscale-Version, alle installierten
Pakete und die eigenen Dateien des Images (`dateifreigabe/start.sh`, `smb.conf.vorlage`) mit
dem laufenden Stand – eine geänderte Fassung dieser Dateien geht so ebenfalls über Nacht live:
- **Gleich:** Das alte Image bleibt, nichts wird neu gestartet.
- **Neu:** Der Container wird neu erstellt; die Freigabe ist dabei 1–2 Minuten nicht
  erreichbar. Die Anmeldung im Tailscale-Netz und das Ordner-Passwort liegen im Volume
  `dateifreigabe_daten` und bleiben erhalten – niemand muss etwas neu bestätigen.
- **Startet der neue Stand nicht sauber** (nach 3 Minuten nicht bereit oder „FEHLER:“ im
  Log), kommt das alte Image zurück, und es gibt eine Handy-Nachricht. Ebenso, wenn sich das
  Image nicht bauen lässt (z. B. kein Internet). Am nächsten Tag versucht er es neu. Ist der
  neue Stand dauerhaft kaputt, heißt das: jede Nacht ein Rückweg, also rund 3 Minuten ohne
  Ordner und eine Handy-Nachricht, bis ein reparierter Stand kommt.
- Nach dem Rückweg auf eine ältere Tailscale-Fassung bleibt die Anmeldung im Volume
  normalerweise gültig. Kommt doch ein Anmelde-Link, wird der neue Stand nicht bereit, und es
  bleibt beim Rückweg mit Handy-Nachricht; dann `docker compose logs dateifreigabe` ansehen.
- Läuft gerade ein Nachtupdate oder eine Sicherung, wartet er (dieselbe Sperre).
- Das ERP zeigt dazu nichts unter „Benachrichtigungen“ an. Log: `logs/dateifreigabe-aktualisieren-*.log`,
  Erfolg per Handy nur mit `WEBHOOK_BEI_ERFOLG=ja`.
- Sofort aktualisieren: `docker compose exec updater bash /erp/dateifreigabe-aktualisieren.sh`.
  Abschalten: `DATEIFREIGABE_UPDATE_ZEITPLAN=aus` (groß/klein egal, oder leer) in der `.env`, dann
  `docker compose up -d updater`.
- Auf einer Installation, die vor diesem Update eingerichtet wurde, gilt es erst, wenn die
  neuen Dateien kopiert sind und der Updater neu gestartet ist (siehe [Alltag](README.md#alltag),
  letzter Absatz). Vorher blieb die Freigabe auf dem Stand vom Einrichten.
