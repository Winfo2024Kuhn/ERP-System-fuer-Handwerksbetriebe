-- Demo-Daten für eine frische, leere Datenbank: ein erfundener Metallbaubetrieb.
-- Alle Namen sind erfunden. Datumswerte hängen an CURRENT_DATE, damit Auswertungen
-- aktuelle Monate zeigen. Nur für eine lokale Demo: Das Skript setzt feste, öffentlich
-- bekannte Handy-Anmelde-Codes (Max Mustermann, Jonas Beispiel) und gehört deshalb nie in
-- eine Installation, die von außen erreichbar ist.
--
-- scripts/demo/demo-starten.sh lädt nach dem ersten Start in EINER psql-Sitzung:
--   demo-bausteine.sql          Hilfsfunktionen (pg_temp)
--   demo-daten.sql              Teil 1: Firma, Mitarbeiter, Stundensätze, Leistungen, Lieferanten, Kostenstellen, Kunden, Zeitkonten
--   demo-abgeschlossen.sql      30 abgeschlossene Projekte in fünf Ordnern (Kategorie-Analyse, Umsatz)
--   demo-laufend.sql            laufende Projekte mit Dokumentkette, Tagebuch, Dateien, E-Mails
--   demo-anfragen.sql           drei Anfragen mit Angebot, Notizen, Datei, E-Mails
--   demo-einkauf.sql            Lieferantenrechnungen, Lieferanten-Mails, Ansprechpartner
--   demo-kostenstellen.sql      Rechnungen auf Kostenstellen (Werkstatt, Werkzeug, Maschinen, Lager)
--   demo-termine.sql            Termine im Kalender (PC und Handy-App)
--   demo-zeiten-auffuellen.sql  Arbeitstage der Zeitkonten bis gestern (auch nach demo-zuruecksetzen.sh)
--   demo-pdfs.sql               PDFs zu den Dokumenten (eigener Aufruf, gibt Dateien aus)
-- Teil 1 meldet über die Sitzungsvariable demo.geladen, dass er wirklich geladen hat;
-- alle folgenden Teile laufen nur dann.

-- Ältere Demo-Datenbanken bekamen einen unbrauchbaren KI-Schlüssel als Platzhalter.
-- Er schaltete die KI scheinbar ein, jeder Aufruf scheiterte aber. Nur genau diesen
-- Platzhalter entfernen (auch in schon gefüllten Demos), echte Schlüssel bleiben.
DELETE FROM system_setting
WHERE setting_key = 'ai.gemini.api-key' AND setting_value = 'nur-demo-kein-schluessel';

DO $$
DECLARE
    abt_buero bigint; abt_werkstatt bigint; abt_montage bigint;
    ma_max bigint; ma_erika bigint; ma_jonas bigint; ma_lena bigint; ma_paul bigint;
    ag_planung bigint; ag_zuschnitt bigint; ag_schweissen bigint; ag_montage bigint; ag_oberflaeche bigint;
    pk_gelaender bigint; pk_balkon bigint; pk_vordach bigint; pk_tor bigint; pk_zaun bigint;
    lf_stahl bigint; lf_schrauben bigint; lf_verzinkerei bigint; lf_glas bigint; lf_werkzeug bigint;
    k bigint[];
    zk_start date; zk_modell bigint;
    demo_benutzer bigint; signatur bigint;
BEGIN
    -- Nur in eine frische Datenbank: Sobald jemand Stammdaten oder Zeiten
    -- angelegt hat, bleibt alles unverändert.
    IF EXISTS (SELECT 1 FROM kunde) OR EXISTS (SELECT 1 FROM projekt) OR EXISTS (SELECT 1 FROM lieferanten)
       OR EXISTS (SELECT 1 FROM abteilung) OR EXISTS (SELECT 1 FROM zeitbuchung)
       OR EXISTS (SELECT 1 FROM mitarbeiter WHERE art = 'MENSCH') THEN
        RAISE NOTICE 'Die Datenbank ist nicht leer, Demo-Daten werden nicht geladen.';
        RETURN;
    END IF;

    -- Firma ------------------------------------------------------------------
    INSERT INTO firmeninformation (id, version, firmenname, strasse, plz, ort, telefon, email, website,
                                   geschaeftsfuehrer, steuernummer, ust_id_nr, bank_name, iban, bic, gewerk_id,
                                   firmenfarbe, logo_dateiname, handelsregister, handelsregister_nummer)
    VALUES (1, 0, 'Mustermann Metallbau GmbH', 'Musterstraße 1', '12345', 'Musterstadt', '01234 567890',
            'info@mustermann-metallbau.example', 'www.mustermann-metallbau.example', 'Max Mustermann',
            '123/456/78901', 'DE123456789', 'Musterbank', 'DE00 1234 5678 9012 3456 78', 'MUSTDEFFXXX',
            (SELECT id FROM gewerk WHERE name LIKE 'Metallbau%' ORDER BY id LIMIT 1), '#e11d48', 'logo.png',
            'Amtsgericht Musterstadt', 'HRB 12345')
    ON CONFLICT (id) DO NOTHING;

    -- Formular-Vorlage "Standard" (Briefbogen mit Logo, scripts/demo/formular) für alle
    -- Geschäftsdokumente. Die Datei legt demo-gemeinsam.sh (dateien_kopieren) in die Ablage.
    INSERT INTO formular_template_assignment (user_id, dokumenttyp_enum, template_name)
    SELECT NULL, t, 'Standard'
    FROM unnest(ARRAY['ANGEBOT', 'NACHTRAGSANGEBOT', 'AUFTRAGSBESTAETIGUNG', 'RECHNUNG', 'TEILRECHNUNG',
                      'ABSCHLAGSRECHNUNG', 'SCHLUSSRECHNUNG', 'ZAHLUNGSERINNERUNG', 'ERSTE_MAHNUNG',
                      'ZWEITE_MAHNUNG', 'STORNORECHNUNG', 'GUTSCHRIFT']) AS t;

    -- Mailserver = Mailpit aus scripts/demo/docker-compose.demo.yml (SMTPS auf 1025,
    -- nimmt jede Anmeldung an). Mails kommen dort an und gehen nicht nach außen.
    -- Keine Kopie in einen IMAP-Ordner "Gesendet" (der Abruf bliebe sonst an einem
    -- fremden Standard-Server hängen). Ein KI-Schlüssel fehlt bewusst: Die
    -- KI-Funktionen bleiben in der Demo aus.
    INSERT INTO system_setting (setting_key, setting_value, beschreibung)
    VALUES ('smtp.host', 'mailpit', 'Demo: Mailpit'), ('smtp.port', '1025', 'Demo: Mailpit'),
           ('smtp.username', 'buero@mustermann-metallbau.test', 'Demo: Mailpit'),
           ('smtp.password', 'nur-demo-mailpit', 'Demo: Mailpit'),
           ('mail.from-address', 'buero@mustermann-metallbau.test', 'Demo'),
           ('mail.absender-name', 'Mustermann Metallbau GmbH', 'Demo'),
           ('mail.sent-kopie.aktiv', 'false', 'Demo: keine Kopie per IMAP'),
           -- Ohne Eintrag fiele der Posteingang auf secureimap.t-online.de mit den Demo-
           -- Zugangsdaten zurück. Mailpit hat kein IMAP, ein Abruf scheitert sofort.
           ('imap.host', 'mailpit', 'Demo: kein Posteingang'),
           -- Kennzeichen der Demo: Nur hier arbeiten demo-zeiten-auffuellen.sql und
           -- demo-datum-verschieben.sql (scripts/demo/demo-zuruecksetzen.sh).
           ('demo.instanz', 'erp-demo', 'Demo-Datenbank aus scripts/demo, nie in einer echten Installation')
    ON CONFLICT (setting_key) DO UPDATE SET setting_value = excluded.setting_value;

    -- Abteilungen und Mitarbeiter ----------------------------------------------
    INSERT INTO abteilung (name, darf_rechnungen_genehmigen, darf_rechnungen_sehen, darf_monat_abschliessen)
    VALUES ('Büro', true, true, true) RETURNING id INTO abt_buero;
    INSERT INTO abteilung (name, darf_rechnungen_genehmigen, darf_rechnungen_sehen)
    VALUES ('Werkstatt', false, false) RETURNING id INTO abt_werkstatt;
    INSERT INTO abteilung (name, darf_rechnungen_genehmigen, darf_rechnungen_sehen)
    VALUES ('Montage', false, false) RETURNING id INTO abt_montage;

    INSERT INTO mitarbeiter (vorname, nachname, aktiv, art, beschaeftigungsart, qualifikation, stundenlohn,
                             jahres_urlaub, eintrittsdatum, fuehrt_zeitkonto, ist_geschaeftsfuehrer, email, version)
    VALUES ('Max', 'Mustermann', true, 'MENSCH', 'GF_SV_FREI', 'MEISTER', 45, 30, DATE '2012-04-01', false, true,
            'max@mustermann-metallbau.example', 0) RETURNING id INTO ma_max;
    INSERT INTO mitarbeiter (vorname, nachname, aktiv, art, beschaeftigungsart, qualifikation, stundenlohn,
                             jahres_urlaub, eintrittsdatum, fuehrt_zeitkonto, version)
    VALUES ('Erika', 'Musterfrau', true, 'MENSCH', 'REGULAER', 'FACHARBEITER', 22, 30, DATE '2016-09-01', true, 0)
    RETURNING id INTO ma_erika;
    INSERT INTO mitarbeiter (vorname, nachname, aktiv, art, beschaeftigungsart, qualifikation, stundenlohn,
                             jahres_urlaub, eintrittsdatum, fuehrt_zeitkonto, version)
    VALUES ('Jonas', 'Beispiel', true, 'MENSCH', 'REGULAER', 'FACHARBEITER', 24, 28, DATE '2018-08-01', true, 0)
    RETURNING id INTO ma_jonas;
    INSERT INTO mitarbeiter (vorname, nachname, aktiv, art, beschaeftigungsart, qualifikation, stundenlohn,
                             jahres_urlaub, eintrittsdatum, fuehrt_zeitkonto, version)
    VALUES ('Lena', 'Probe', true, 'MENSCH', 'REGULAER', 'FACHARBEITER', 23, 28, DATE '2020-02-15', true, 0)
    RETURNING id INTO ma_lena;
    INSERT INTO mitarbeiter (vorname, nachname, aktiv, art, beschaeftigungsart, qualifikation, stundenlohn,
                             jahres_urlaub, eintrittsdatum, fuehrt_zeitkonto, version)
    VALUES ('Paul', 'Platzhalter', true, 'MENSCH', 'REGULAER', 'AUSZUBILDENDER', 14, 28, DATE '2023-09-01', true, 0)
    RETURNING id INTO ma_paul;

    -- Anmelde-Code für die Handy-App (QR-Code in der Mitarbeiterverwaltung). Angemeldet wird nur über
    -- den Hash (wie Migration V461). Den Klartext in login_token verschlüsselt und löscht das ERP beim
    -- nächsten Start (AnmeldeCodeUmstellung); erst dann zeigt die Mitarbeiterverwaltung den Code an.
    -- Feste Demo-Codes: Max Mustermann für die Vorführung (seine Termine im Kalender der
    -- Handy-App), Jonas Beispiel für scripts/demo/rundgang-mobil-aufnehmen.mjs.
    UPDATE mitarbeiter SET login_token = CASE id WHEN ma_max THEN 'de300000-0000-4000-8000-000000000002'
                                                 WHEN ma_jonas THEN 'de300000-0000-4000-8000-000000000001'
                                                 ELSE gen_random_uuid()::text END
     WHERE art = 'MENSCH' AND login_token IS NULL AND anmelde_code_hash IS NULL;
    UPDATE mitarbeiter SET anmelde_code_hash = encode(sha256(convert_to(lower(login_token), 'UTF8')), 'hex')
     WHERE art = 'MENSCH' AND login_token IS NOT NULL AND anmelde_code_hash IS NULL;

    INSERT INTO mitarbeiter_abteilung (mitarbeiter_id, abteilung_id) VALUES
        (ma_max, abt_buero), (ma_erika, abt_buero), (ma_jonas, abt_werkstatt),
        (ma_lena, abt_werkstatt), (ma_paul, abt_montage), (ma_jonas, abt_montage);

    INSERT INTO mitarbeiter_stundenlohn (mitarbeiter_id, gueltig_ab, stundenlohn)
    SELECT id, make_date(EXTRACT(YEAR FROM CURRENT_DATE)::int - 3, 1, 1), stundenlohn FROM mitarbeiter WHERE id IN (ma_max, ma_erika, ma_jonas, ma_lena, ma_paul);

    -- Zeiterfassung seit Anfang des Vormonats: ältere Monate muss niemand abschließen
    INSERT INTO system_setting (setting_key, setting_value, beschreibung)
    VALUES ('zeiterfassung.eingefuehrt-am', to_char(date_trunc('month', CURRENT_DATE) - interval '1 month', 'YYYY-MM-DD'),
            'Ab diesem Tag nutzt der Betrieb die Zeiterfassung; frühere Monate müssen nicht abgeschlossen werden')
    ON CONFLICT (setting_key) DO NOTHING;

    -- Arbeitsgänge mit Stundensätzen ------------------------------------------
    INSERT INTO arbeitsgang (beschreibung, abteilung_id, version) VALUES ('Planung & Aufmaß', abt_buero, 0) RETURNING id INTO ag_planung;
    INSERT INTO arbeitsgang (beschreibung, abteilung_id, version) VALUES ('Zuschnitt', abt_werkstatt, 0) RETURNING id INTO ag_zuschnitt;
    INSERT INTO arbeitsgang (beschreibung, abteilung_id, version) VALUES ('Schweißen', abt_werkstatt, 0) RETURNING id INTO ag_schweissen;
    INSERT INTO arbeitsgang (beschreibung, abteilung_id, version) VALUES ('Montage', abt_montage, 0) RETURNING id INTO ag_montage;
    INSERT INTO arbeitsgang (beschreibung, abteilung_id, version) VALUES ('Oberfläche', abt_werkstatt, 0) RETURNING id INTO ag_oberflaeche;

    -- Sätze wie im echten Betrieb: aktuelles Jahr 49,53 €, Vorjahre 43 € (siehe demo-betrieb.sql)
    INSERT INTO arbeitsgang_stundensatz (arbeitsgang_id, jahr, satz)
    SELECT a.id, j.jahr,
           CASE WHEN j.jahr = EXTRACT(YEAR FROM CURRENT_DATE)::int THEN 49.53 ELSE 43.00 END
    FROM arbeitsgang a
    CROSS JOIN generate_series(EXTRACT(YEAR FROM CURRENT_DATE)::int - 3, EXTRACT(YEAR FROM CURRENT_DATE)::int) AS j(jahr)
    WHERE a.id IN (ag_planung, ag_zuschnitt, ag_schweissen, ag_montage, ag_oberflaeche);

    -- Produktkategorien und Leistungen ----------------------------------------
    INSERT INTO produktkategorie (bezeichnung, verrechnungseinheit, beschreibung, version)
    VALUES ('Treppengeländer', 'LAUFENDE_METER', 'Geländer innen und außen, Stahl oder Edelstahl', 0) RETURNING id INTO pk_gelaender;
    INSERT INTO produktkategorie (bezeichnung, verrechnungseinheit, beschreibung, version)
    VALUES ('Balkongeländer', 'LAUFENDE_METER', 'Balkon- und Brüstungsgeländer, feuerverzinkt', 0) RETURNING id INTO pk_balkon;
    INSERT INTO produktkategorie (bezeichnung, verrechnungseinheit, beschreibung, version)
    VALUES ('Vordach', 'QUADRATMETER', 'Vordächer aus Stahl und Glas, nach Dachfläche', 0) RETURNING id INTO pk_vordach;
    INSERT INTO produktkategorie (bezeichnung, verrechnungseinheit, beschreibung, version)
    VALUES ('Hoftor', 'LAUFENDE_METER', 'Dreh- und Schiebetore, nach Torbreite', 0) RETURNING id INTO pk_tor;
    INSERT INTO produktkategorie (bezeichnung, verrechnungseinheit, beschreibung, version)
    VALUES ('Zaunanlage', 'LAUFENDE_METER', 'Stabgitter- und Designzäune', 0) RETURNING id INTO pk_zaun;

    INSERT INTO leistung (bezeichnung, einheit, preis, kategorie_id, beschreibung) VALUES
        ('Treppengeländer Flachstahl, feuerverzinkt', 'm', 289.00, pk_gelaender, 'Pfosten 40x10, Handlauf Rundrohr 42,4, Füllung Rundstab'),
        ('Edelstahl-Handlauf Ø 42,4 mm', 'm', 145.00, pk_gelaender, 'V2A geschliffen, inkl. Wandhalter'),
        ('Balkongeländer mit Lochblechfüllung', 'm', 410.00, pk_balkon, 'feuerverzinkt und pulverbeschichtet RAL 7016'),
        ('Vordach Stahl/VSG (je m² Dachfläche)', 'm²', 990.00, pk_vordach, 'Konsolen und Zugstangen, VSG 2x8 mm'),
        ('Drehtor zweiflügelig (je m Torbreite)', 'm', 1150.00, pk_tor, 'inkl. Pfosten, Bodenriegel und Schloss'),
        ('Stabgitterzaun 1,4 m hoch', 'm', 96.00, pk_zaun, 'Doppelstabmatte 8/6/8, RAL 6005');

    -- Lieferanten -------------------------------------------------------------
    INSERT INTO lieferanten (lieferantenname, lieferanten_typ, strasse, plz, ort, telefon, ist_aktiv, start_zusammenarbeit, version)
    VALUES ('Stahlhandel Beispiel KG', 'Lieferant', 'Industriestraße 5', '12345', 'Musterstadt', '01234 1111', true, TIMESTAMP '2015-01-01', 0) RETURNING id INTO lf_stahl;
    INSERT INTO lieferanten (lieferantenname, lieferanten_typ, strasse, plz, ort, telefon, ist_aktiv, start_zusammenarbeit, version)
    VALUES ('Schrauben Muster GmbH', 'Lieferant', 'Am Lager 12', '23456', 'Beispielheim', '01234 2222', true, TIMESTAMP '2017-05-01', 0) RETURNING id INTO lf_schrauben;
    INSERT INTO lieferanten (lieferantenname, lieferanten_typ, strasse, plz, ort, telefon, ist_aktiv, start_zusammenarbeit, version)
    VALUES ('Verzinkerei Probe', 'Dienstleister', 'Zinkweg 3', '34567', 'Probstadt', '01234 3333', true, TIMESTAMP '2014-03-01', 0) RETURNING id INTO lf_verzinkerei;
    INSERT INTO lieferanten (lieferantenname, lieferanten_typ, strasse, plz, ort, telefon, ist_aktiv, start_zusammenarbeit, version)
    VALUES ('Glas Exempel GmbH', 'Lieferant', 'Scheibenallee 8', '45678', 'Exempelburg', '01234 4444', true, TIMESTAMP '2019-07-01', 0) RETURNING id INTO lf_glas;
    INSERT INTO lieferanten (lieferantenname, lieferanten_typ, strasse, plz, ort, telefon, ist_aktiv, start_zusammenarbeit, version)
    VALUES ('Werkzeug & Gase Muster GmbH', 'Lieferant', 'Gewerbering 21', '12345', 'Musterstadt', '01234 5555', true, TIMESTAMP '2016-02-01', 0) RETURNING id INTO lf_werkzeug;

    -- Kostenstellen: Was keinem Auftrag gehört, landet hier (demo-kostenstellen.sql bucht die
    -- Rechnungen dazu). Die drei Fixkosten-Stellen gehen als laufende Kosten in den Stundensatz-
    -- Rechner, das Lager zählt dort nicht (Vorrat, kein Verbrauch).
    INSERT INTO firma_kostenstelle (name, typ, beschreibung, ist_fixkosten, ist_investition, aktiv, sortierung)
    VALUES ('Werkstatt & Verbrauch', 'GEMEINKOSTEN', 'Schweißgas, Draht, Trenn- und Schleifscheiben', true, false, true, 1),
           ('Werkzeug & Maschinenpflege', 'GEMEINKOSTEN', 'Handwerkzeug, Ersatzteile, Wartung der Maschinen', true, false, true, 2),
           ('Neue Maschinen', 'GEMEINKOSTEN', 'Anschaffungen, über die Nutzungsjahre verteilt', true, false, true, 3),
           ('Lager & Kleinteile', 'LAGER', 'Schrauben, Dübel und Kleinteile auf Vorrat', false, true, true, 4);
    UPDATE lieferanten SET standard_kostenstelle_id = (SELECT id FROM firma_kostenstelle WHERE name = 'Werkstatt & Verbrauch')
    WHERE id = lf_werkzeug;

    -- Kunden ------------------------------------------------------------------
    -- Nur so viele, wie die Projekte und Anfragen brauchen: Jeder Kunde hat Projekte,
    -- Dokumente und E-Mails.
    WITH neu AS (
        INSERT INTO kunde (kundennummer, anrede, name, ansprechspartner, strasse, plz, ort, telefon, zahlungsziel, version)
        VALUES
            ('1001', 'FRAU', 'Erika Beispiel', NULL, 'Gartenstraße 17', '12347', 'Musterstadt', '01234 100100', 14, 0),
            ('1002', 'FIRMA', 'Wohnbau Exempel GmbH', 'Herr Probe', 'Hafenstraße 2', '23456', 'Beispielheim', '01234 100200', 30, 0),
            ('1003', 'FAMILIE', 'Familie Muster', NULL, 'Am Bach 9', '34567', 'Probstadt', '01234 100300', 14, 0),
            ('1004', 'HERR', 'Jan Probe', NULL, 'Kirchplatz 1', '45678', 'Exempelburg', '01234 100400', 14, 0),
            ('1005', 'FIRMA', 'Gemeinde Musterdorf', 'Bauamt', 'Rathausplatz 1', '56789', 'Musterdorf', '01234 100500', 30, 0),
            ('1006', 'FRAU', 'Anna Exempel', NULL, 'Sonnenhang 5', '12349', 'Musterstadt', '01234 100600', 14, 0)
        RETURNING id, kundennummer
    )
    SELECT array_agg(id ORDER BY kundennummer) INTO k FROM neu;

    INSERT INTO kunden_emails (kunden_id, email)
    SELECT k[n], 'kunde' || n || '@example.com' FROM generate_series(1, 6) AS n;

    UPDATE kunden_zaehler SET naechste_nummer = 1007 WHERE naechste_nummer < 1007;

    -- Kunden-Notizen (Reiter "Notizen" im Kunden)
    INSERT INTO kunde_notiz (kunde_id, text, erstellt_am)
    SELECT k[n], t.text, now() - (t.tage || ' days')::interval
    FROM (VALUES (1, 'Zahlt immer pünktlich. Wünscht Termine nur vormittags.', 120),
                 (2, 'Rahmenvertrag für Balkongeländer, Ansprechpartner Herr Probe (Bauleitung).', 300),
                 (3, 'Stammkunde seit Jahren, Hund im Garten: vor Betreten klingeln.', 200),
                 (4, 'Kam über Empfehlung von Familie Muster.', 12),
                 (5, 'Aufträge über 5.000 € nur nach Gemeinderatsbeschluss, Rechnung an das Bauamt.', 400),
                 (6, 'Möchte Angebote per E-Mail, ruft selten zurück.', 15)) AS t(n, text, tage);

    -- Feiertage (Bayern) vom Vorjahr bis zum nächsten Jahr, genau wie GesetzlicheFeiertage sie anlegt.
    -- Die App lädt sie erst beim ersten Zugriff; demo-jahr.sql und demo-zeiten-auffuellen.sql
    -- brauchen sie aber schon jetzt, sonst bucht die Demo an Feiertagen. Ein Jahr, das schon
    -- Feiertage hat, bleibt unverändert (wie loadAndSaveFeiertage).
    INSERT INTO feiertag (datum, halb_tag, bundesland, bezeichnung, aktiv, eigener, angepasst)
    SELECT f.datum, false, 'BY', f.name, true, false, false
    FROM generate_series(EXTRACT(YEAR FROM CURRENT_DATE)::int - 1, EXTRACT(YEAR FROM CURRENT_DATE)::int + 1) AS j(jahr)
    -- Ostersonntag nach Meeus/Jones/Butcher (gregorianisch)
    CROSS JOIN LATERAL (SELECT j.jahr % 19 AS a, j.jahr / 100 AS b, j.jahr % 100 AS c) s1
    CROSS JOIN LATERAL (SELECT (19 * s1.a + s1.b - s1.b / 4 - (s1.b - (s1.b + 8) / 25 + 1) / 3 + 15) % 30 AS h) s2
    CROSS JOIN LATERAL (SELECT (32 + 2 * (s1.b % 4) + 2 * (s1.c / 4) - s2.h - s1.c % 4) % 7 AS l) s3
    CROSS JOIN LATERAL (SELECT (s1.a + 11 * s2.h + 22 * s3.l) / 451 AS m) s4
    CROSS JOIN LATERAL (SELECT make_date(j.jahr, (s2.h + s3.l - 7 * s4.m + 114) / 31,
                                         (s2.h + s3.l - 7 * s4.m + 114) % 31 + 1) AS ostern) o
    CROSS JOIN LATERAL (VALUES (make_date(j.jahr, 1, 1), 'Neujahr'), (make_date(j.jahr, 1, 6), 'Heilige Drei Könige'),
                               (o.ostern - 2, 'Karfreitag'), (o.ostern + 1, 'Ostermontag'),
                               (make_date(j.jahr, 5, 1), 'Tag der Arbeit'), (o.ostern + 39, 'Christi Himmelfahrt'),
                               (o.ostern + 50, 'Pfingstmontag'), (o.ostern + 60, 'Fronleichnam'),
                               (make_date(j.jahr, 8, 15), 'Mariä Himmelfahrt'),
                               (make_date(j.jahr, 10, 3), 'Tag der Deutschen Einheit'),
                               (make_date(j.jahr, 11, 1), 'Allerheiligen'), (make_date(j.jahr, 12, 25), '1. Weihnachtstag'),
                               (make_date(j.jahr, 12, 26), '2. Weihnachtstag')) AS f(datum, name)
    WHERE NOT EXISTS (SELECT 1 FROM feiertag x WHERE x.bundesland = 'BY' AND EXTRACT(YEAR FROM x.datum) = j.jahr);

    -- Zeitkonten seit dem 1. Januar des Vorjahres (Werkstatt 40 h, Erika halbtags): ein volles
    -- Geschäftsjahr für Stundensatz-Rechner und Erfolgsanalyse. Die Arbeitstage bucht
    -- demo-jahr.sql (bis die laufenden Projekte beginnen) und danach demo-zeiten-auffuellen.sql.
    zk_start := make_date(EXTRACT(YEAR FROM CURRENT_DATE)::int - 1, 1, 1);
    INSERT INTO zeitkontenmodell (bezeichnung, montag_stunden, dienstag_stunden, mittwoch_stunden, donnerstag_stunden,
                                  freitag_stunden, samstag_stunden, sonntag_stunden, version)
    VALUES ('Vollzeit 40 Stunden', 8, 8, 8, 8, 8, 0, 0, 0)
    RETURNING id INTO zk_modell;
    INSERT INTO zeitkonto_version (mitarbeiter_id, gueltig_von, montag_stunden, dienstag_stunden, mittwoch_stunden,
                                   donnerstag_stunden, freitag_stunden, samstag_stunden, sonntag_stunden,
                                   vorlage_id, version)
    SELECT m.id, zk_start, 8, 8, 8, 8, 8, 0, 0, zk_modell, 0
    FROM mitarbeiter m WHERE m.id IN (ma_jonas, ma_lena, ma_paul);
    -- Erika Musterfrau arbeitet halbtags im Büro (vormittags 4,5 Stunden)
    INSERT INTO zeitkontenmodell (bezeichnung, montag_stunden, dienstag_stunden, mittwoch_stunden, donnerstag_stunden,
                                  freitag_stunden, samstag_stunden, sonntag_stunden, version)
    VALUES ('Teilzeit vormittags', 4.5, 4.5, 4.5, 4.5, 4.5, 0, 0, 0)
    RETURNING id INTO zk_modell;
    INSERT INTO zeitkonto_version (mitarbeiter_id, gueltig_von, montag_stunden, dienstag_stunden, mittwoch_stunden,
                                   donnerstag_stunden, freitag_stunden, samstag_stunden, sonntag_stunden,
                                   vorlage_id, version)
    VALUES (ma_erika, zk_start, 4.5, 4.5, 4.5, 4.5, 4.5, 0, 0, zk_modell, 0);
    -- Der Gesamtsaldo zählt ab dem Eintrittsdatum. Ältere Demo-Buchungen ohne Soll
    -- würden sonst als Überstunden erscheinen.
    UPDATE mitarbeiter SET eintrittsdatum = zk_start WHERE id IN (ma_erika, ma_jonas, ma_lena, ma_paul);
    -- Der Chef arbeitet etwa die Hälfte der Woche selbst mit (Aufmaß, Montage); der Rest ist Büro.
    -- Ohne diese Angabe rechnet der Stundensatz-Rechner mit 8 h je Werktag und zeigt einen Hinweis.
    -- Sein Unternehmerlohn (kalkulatorisch, wie ein angestellter Meister) gehört in den Stundensatz.
    UPDATE mitarbeiter SET produktive_stunden_woche = 20, kalkulatorischer_lohn_monat = 5500 WHERE id = ma_max;

    -- Anmeldung für die Vorführung, damit der Start einfach ist: Benutzer "demo", Passwort "demo123",
    -- Admin, mit Max Mustermann verknüpft (Rechnungen freigeben, Bautagebuch unter eigenem Namen).
    -- Nur Demo: Das Passwort steht öffentlich in scripts/demo/README.md. Der Hash ist BCrypt wie in
    -- SecurityConfig (htpasswd -bnBC 10, Präfix $2y$ → $2a$).
    INSERT INTO frontend_user_profile (active, username, display_name, password_hash, mitarbeiter_id)
    VALUES (true, 'demo', 'Max Mustermann', '$2a$10$o5K2a8IKy5JkO0fTiWWWRexl2WXj1pKf5ztdVX8MN77Uz/kf2m2me', ma_max)
    RETURNING id INTO demo_benutzer;
    INSERT INTO frontend_user_profile_role (frontend_user_profile_id, role_name)
    VALUES (demo_benutzer, 'USER'), (demo_benutzer, 'ADMIN');

    -- E-Mail-Signaturen: eigene für den Demo-Benutzer (Standard beim Schreiben) und die System-
    -- Signatur für automatische Mails statt des Platzhalters aus dem Basis-Schema.
    INSERT INTO email_signature (is_system_default, created_at, updated_at, name, html, besitzer_id, firmen_vorlage)
    VALUES (false, now(), now(), 'Max Mustermann', '<table cellpadding="0" cellspacing="0" style="font-family:Arial,Helvetica,sans-serif;font-size:13px;color:#334155;"><tr><td style="border-left:3px solid #e11d48;padding-left:10px;"><p style="margin:0;font-weight:bold;color:#0f172a;">Max Mustermann</p><p style="margin:0 0 6px 0;">Metallbaumeister, Geschäftsführer</p><p style="margin:0;font-weight:bold;color:#e11d48;">Mustermann Metallbau GmbH</p><p style="margin:0;">Musterstraße 1 · 12345 Musterstadt</p><p style="margin:0;">Telefon 01234 567890 · <a href="mailto:max@mustermann-metallbau.example" style="color:#334155;">max@mustermann-metallbau.example</a></p><p style="margin:0;"><a href="https://www.mustermann-metallbau.example" style="color:#334155;">www.mustermann-metallbau.example</a></p></td></tr></table>', demo_benutzer, false)
    RETURNING id INTO signatur;
    UPDATE frontend_user_profile SET default_signature_id = signatur WHERE id = demo_benutzer;
    UPDATE email_signature
    SET name = 'Mustermann Metallbau (automatische E-Mails)', updated_at = now(),
        html = '<table cellpadding="0" cellspacing="0" style="font-family:Arial,Helvetica,sans-serif;font-size:13px;color:#334155;"><tr><td style="border-left:3px solid #e11d48;padding-left:10px;"><p style="margin:0 0 6px 0;">Mit freundlichen Grüßen<br>Ihr Team von Mustermann Metallbau</p><p style="margin:0;font-weight:bold;color:#e11d48;">Mustermann Metallbau GmbH</p><p style="margin:0;">Musterstraße 1 · 12345 Musterstadt · Telefon 01234 567890</p><p style="margin:0;"><a href="mailto:info@mustermann-metallbau.example" style="color:#334155;">info@mustermann-metallbau.example</a> · <a href="https://www.mustermann-metallbau.example" style="color:#334155;">www.mustermann-metallbau.example</a></p><p style="margin:6px 0 0 0;font-size:11px;color:#64748b;">Geschäftsführer Max Mustermann · Amtsgericht Musterstadt HRB 12345 · USt-IdNr. DE123456789</p></td></tr></table>'
    WHERE is_system_default AND html LIKE '%data-system-placeholder%';

    -- Feste Kosten ohne Eingangsrechnung (Miete, Leasing, Versicherungen …): Sie gehen in die
    -- Erfolgsanalyse und als laufende Kosten in den Stundensatz-Rechner (keine BWA in der Demo).
    -- Schweißgas und Werkzeug stehen nicht hier: Sie kommen als Rechnungen auf die Kostenstellen.
    INSERT INTO feste_kosten (bezeichnung, betrag, rhythmus, kostengruppe, ab_monat, version)
    SELECT f.bezeichnung, f.betrag, f.rhythmus, f.gruppe, make_date(EXTRACT(YEAR FROM CURRENT_DATE)::int - 3, 1, 1), 0
    FROM (VALUES ('Miete Werkstatt und Büro', 2400.00, 'MONATLICH', 'RAUM'),
                 ('Strom und Gas', 650.00, 'MONATLICH', 'RAUM'),
                 ('Leasing zwei Transporter', 890.00, 'MONATLICH', 'FAHRZEUG'),
                 ('Diesel', 700.00, 'MONATLICH', 'FAHRZEUG'),
                 ('Kfz-Versicherung und Kfz-Steuer', 2100.00, 'JAEHRLICH', 'FAHRZEUG'),
                 ('Betriebshaftpflicht und Inhaltsversicherung', 3200.00, 'JAEHRLICH', 'VERSICHERUNG_BEITRAG'),
                 ('Handwerkskammer und Innung', 950.00, 'JAEHRLICH', 'VERSICHERUNG_BEITRAG'),
                 ('Steuerberater', 480.00, 'MONATLICH', 'BERATUNG'),
                 ('Telefon, Internet und Software', 260.00, 'MONATLICH', 'BUERO_TELEFON'),
                 ('Website und Anzeigen', 600.00, 'VIERTELJAEHRLICH', 'WERBUNG'),
                 ('Kontoführung', 45.00, 'MONATLICH', 'ZINSEN_BANK'),
                 ('Abschreibung Fahrzeuge und ältere Maschinen', 16000.00, 'JAEHRLICH', 'ABSCHREIBUNG'))
         AS f(bezeichnung, betrag, rhythmus, gruppe);

    -- Für die folgenden Teile in derselben psql-Sitzung: Teil 1 hat geladen.
    PERFORM set_config('demo.geladen', 'ja', false);
    RAISE NOTICE 'Demo-Daten Teil 1 geladen: 5 Mitarbeiter, 6 Kunden, 5 Lieferanten, 4 Kostenstellen.';
END $$;
