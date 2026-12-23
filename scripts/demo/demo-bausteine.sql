-- Demo: gemeinsame Bausteine für die Demo-Daten (scripts/demo/einrichten.sh lädt
-- diese Datei zuerst, alle Teile laufen in EINER psql-Sitzung). Nur Hilfsfunktionen
-- in pg_temp: Sie verschwinden mit der Sitzung und ändern selbst keine Daten.
--
--   demo_auftragsnummer   Auftragsnummer wie die App (YYYY/MM/NNNNN, je Monat fortlaufend)
--   demo_rechnungsnummer  Dokumentnummer wie die App ({PREFIX}-YYYY/MM/NNNNN, gemeinsamer Monatszähler)
--   demo_dokument         Angebot, Auftragsbestätigung oder Rechnung so, wie der Dokumenteditor
--                         sie speichert; Rechnungen gebucht, mit Offenem Posten und Audit-Zeilen
--   demo_mail             E-Mail im Verlauf eines Projekts, einer Anfrage oder eines Lieferanten

CREATE OR REPLACE FUNCTION pg_temp.demo_auftragsnummer(datum date) RETURNS text AS $f$
    SELECT to_char(datum, 'YYYY/MM/')
           || lpad((SELECT count(*) + 1 FROM projekt WHERE auftragsnummer LIKE to_char(datum, 'YYYY/MM/') || '%')::text, 5, '0');
$f$ LANGUAGE sql;

CREATE OR REPLACE FUNCTION pg_temp.demo_rechnungsnummer(praefix text, datum date) RETURNS text AS $f$
    INSERT INTO nummern_zaehler (bereich, zeitraum, kunde_id, naechste, hoechste_vergebene)
    VALUES ('DOKUMENT', to_char(datum, 'YYYY/MM'), 0, 2, 1)
    ON CONFLICT (bereich, zeitraum, kunde_id) DO UPDATE
        SET naechste = nummern_zaehler.naechste + 1, hoechste_vergebene = nummern_zaehler.naechste
    RETURNING praefix || '-' || zeitraum || '/' || lpad(hoechste_vergebene::text, 5, '0');
$f$ LANGUAGE sql;

CREATE OR REPLACE FUNCTION pg_temp.demo_ma(p_vorname text) RETURNS bigint AS $f$
    SELECT id FROM mitarbeiter WHERE vorname = p_vorname AND art = 'MENSCH' ORDER BY id LIMIT 1;
$f$ LANGUAGE sql;

-- Ein Ausgangsdokument mit Positionen. p_positionen: JSON-Array aus Objekten
-- {"t": Titel, "b": Beschreibung, "m": Menge, "e": Einheit, "p": Einzelpreis netto}.
-- p_versand: verschickt (Versanddatum und PDF-Dateiname, die PDF erzeugt demo-pdfs.sql).
-- Rechnungen (RECHNUNG, ABSCHLAGSRECHNUNG) sind immer verschickt und gebucht, wie nach
-- "Buchen und per E-Mail senden": Offener Posten (projekt_geschaeftsdokument, p_bezahlt)
-- und die Audit-Zeilen ERSTELLT/GEBUCHT/VERSENDET. Deren Hash-Kette berechnet die App
-- beim nächsten Start (AuditChainBackfillRunner), deshalb startet „Demo starten“ sie neu.
-- Angebote und Auftragsbestätigungen stehen nicht in der Hash-Kette (nur Rechnungstypen).
CREATE OR REPLACE FUNCTION pg_temp.demo_dokument(
        p_typ text, p_datum date, p_projekt bigint, p_anfrage bigint, p_kunde bigint, p_vorgaenger bigint,
        p_betreff text, p_positionen jsonb, p_versand boolean DEFAULT true, p_bezahlt boolean DEFAULT false,
        p_abschlag integer DEFAULT NULL) RETURNS bigint AS $f$
DECLARE
    rechnung CONSTANT boolean := p_typ IN ('RECHNUNG', 'ABSCHLAGSRECHNUNG');
    nr text;
    netto numeric;
    brutto numeric;
    anrede text;
    vor text;
    nach text;
    bloecke jsonb;
    html text;
    dok bigint;
    pd bigint;
BEGIN
    IF rechnung AND NOT p_versand THEN
        RAISE EXCEPTION 'Demo-Rechnungen sind immer gebucht und verschickt';
    END IF;
    nr := pg_temp.demo_rechnungsnummer(CASE p_typ WHEN 'ANGEBOT' THEN 'AG' WHEN 'AUFTRAGSBESTAETIGUNG' THEN 'AB'
                                                  WHEN 'RECHNUNG' THEN 'RE' WHEN 'ABSCHLAGSRECHNUNG' THEN 'AR' END, p_datum);
    SELECT coalesce(sum(round((x->>'m')::numeric * (x->>'p')::numeric, 2)), 0) INTO netto
    FROM jsonb_array_elements(p_positionen) x;
    brutto := round(netto * 1.19, 2);

    SELECT CASE k.anrede WHEN 'HERR' THEN 'Sehr geehrter Herr ' || split_part(k.name, ' ', 2) || ','
                         WHEN 'FRAU' THEN 'Sehr geehrte Frau ' || split_part(k.name, ' ', 2) || ','
                         WHEN 'FAMILIE' THEN 'Sehr geehrte ' || k.name || ','
                         ELSE 'Sehr geehrte Damen und Herren,' END
    INTO anrede FROM kunde k WHERE k.id = p_kunde;
    vor := '<p>' || coalesce(anrede, 'Guten Tag,') || '</p><p>' || CASE p_typ
        WHEN 'ANGEBOT' THEN 'vielen Dank für Ihre Anfrage. Gerne bieten wir Ihnen an:'
        WHEN 'AUFTRAGSBESTAETIGUNG' THEN 'vielen Dank für Ihren Auftrag. Wir bestätigen Ihnen folgende Leistungen:'
        WHEN 'ABSCHLAGSRECHNUNG' THEN format('wie vereinbart berechnen wir Ihnen die %s. Abschlagszahlung:', p_abschlag)
        ELSE 'für die ausgeführten Arbeiten berechnen wir Ihnen:' END || '</p>';
    nach := '<p>' || CASE p_typ
        WHEN 'ANGEBOT' THEN 'Wir freuen uns auf Ihren Auftrag.'
        WHEN 'AUFTRAGSBESTAETIGUNG' THEN 'Den Montagetermin stimmen wir rechtzeitig mit Ihnen ab.'
        ELSE 'Bitte überweisen Sie den Betrag innerhalb von 14 Tagen ohne Abzug.' END || '</p>';

    SELECT jsonb_build_array(jsonb_build_object('id', gen_random_uuid(), 'type', 'TEXT', 'content', vor,
                                                'fontSize', 10, 'textbausteinRolle', 'VOR'))
           || coalesce(jsonb_agg(jsonb_build_object(
                  'id', gen_random_uuid(), 'type', 'SERVICE', 'pos', n::text, 'title', x->>'t',
                  'description', CASE WHEN coalesce(x->>'b', '') = '' THEN '' ELSE '<p>' || (x->>'b') || '</p>' END,
                  'quantity', (x->>'m')::numeric, 'unit', x->>'e', 'price', (x->>'p')::numeric,
                  'fontSize', 10, 'fett', false, 'optional', false) ORDER BY n), '[]'::jsonb)
           || jsonb_build_array(jsonb_build_object('id', gen_random_uuid(), 'type', 'TEXT', 'content', nach,
                                                   'fontSize', 10, 'textbausteinRolle', 'NACH')),
           vor || coalesce(string_agg(format('<p><strong>%s. %s</strong> – %s %s × %s €</p>', n, x->>'t',
                                             x->>'m', x->>'e', x->>'p'), '' ORDER BY n), '') || nach
    INTO bloecke, html
    FROM jsonb_array_elements(p_positionen) WITH ORDINALITY AS e(x, n);

    INSERT INTO ausgangs_geschaeftsdokument (dokument_nummer, typ, datum, betreff, betrag_netto, betrag_brutto, mwst_satz,
                                             abschlags_nummer, zahlungsziel_tage, html_inhalt, positionen_json,
                                             gebucht, gebucht_am, storniert, digital_angenommen,
                                             wiederherstellungs_zaehler, version, versand_datum, pdf_dateiname,
                                             projekt_id, anfrage_id, kunde_id, vorgaenger_id, erstellt_am, geaendert_am)
    VALUES (nr, p_typ, p_datum, p_betreff, netto, brutto, 0.1900, p_abschlag, 14, html,
            jsonb_build_object('blocks', bloecke, 'globalRabatt', 0, 'abrechnungsstandBalkenAnzeigen', true)::text,
            rechnung, CASE WHEN rechnung THEN p_datum END, false, false, 0, 0,
            CASE WHEN p_versand THEN p_datum END,
            CASE WHEN p_versand THEN 'demo-' || replace(nr, '/', '-') || '.pdf' END,
            p_projekt, p_anfrage, p_kunde, p_vorgaenger,
            p_datum + time '08:00', p_datum + CASE WHEN p_versand THEN time '08:45' ELSE time '08:00' END)
    RETURNING id INTO dok;

    IF rechnung THEN
        -- Audit-Zeilen wie beim Erstellen, Buchen und Versenden in der App; chain_index,
        -- previous_hash und entry_hash bleiben leer, die App verkettet sie beim Start.
        INSERT INTO ausgangs_geschaeftsdokument_audit
            (dokument_id, aktion, dokument_nummer, typ, datum, betreff, betrag_netto, betrag_brutto, mwst_satz,
             abschlags_nummer, projekt_id, anfrage_id, kunde_id, vorgaenger_id, versand_datum, gebucht, gebucht_am,
             storniert, digital_angenommen, inhalt_hash, geaendert_am, aenderungsgrund)
        SELECT d.id, a.aktion, d.dokument_nummer, d.typ, d.datum, d.betreff, d.betrag_netto, d.betrag_brutto,
               d.mwst_satz, d.abschlags_nummer, d.projekt_id, d.anfrage_id, d.kunde_id, d.vorgaenger_id,
               CASE WHEN a.aktion = 'VERSENDET' THEN d.versand_datum END, a.aktion <> 'ERSTELLT',
               CASE WHEN a.aktion <> 'ERSTELLT' THEN d.gebucht_am END, false, false,
               encode(sha256(convert_to(d.html_inhalt, 'UTF8')), 'hex'), d.datum + a.um, a.grund
        FROM ausgangs_geschaeftsdokument d
        CROSS JOIN (VALUES ('ERSTELLT', time '08:00', 'Initiale Erstellung'),
                           ('GEBUCHT', time '08:30', 'Festschreibung/Buchung'),
                           ('VERSENDET', time '08:45', 'Versand an Kunden')) AS a(aktion, um, grund)
        WHERE d.id = dok;

        -- Offener Posten mit derselben Nummer (daraus lesen Offene Posten, Zahlstatus und
        -- Erfolgsanalyse). Die Datei ist die PDF aus demo-pdfs.sql. system_generiert = false:
        -- Nur vom System erzeugte Posten bekämen automatische Zahlungserinnerungen.
        INSERT INTO projekt_dokument (projekt, dokument_gruppe, original_dateiname, gespeicherter_dateiname, dateityp,
                                      upload_datum, email_versand_datum)
        SELECT d.projekt_id, 'GESCHAEFTSDOKUMENTE', replace(d.dokument_nummer, '/', '-') || '.pdf', d.pdf_dateiname,
               'application/pdf', d.datum, d.versand_datum
        FROM ausgangs_geschaeftsdokument d WHERE d.id = dok
        RETURNING id INTO pd;
        INSERT INTO projekt_geschaeftsdokument (id, dokumentid, geschaeftsdokumentart, rechnungsdatum, faelligkeitsdatum,
                                                brutto_betrag, bezahlt, system_generiert, gutgeschrieben)
        VALUES (pd, nr, CASE p_typ WHEN 'RECHNUNG' THEN 'Rechnung' ELSE 'Abschlagsrechnung' END, p_datum, p_datum + 14,
                brutto, p_bezahlt, false, 0);
    END IF;
    RETURN dok;
END
$f$ LANGUAGE plpgsql;

-- Eine E-Mail im Verlauf. Genau eines von p_projekt, p_anfrage, p_lieferant ist gesetzt.
-- p_anhang_dok: Ausgangsdokument, dessen PDF als Anhang dabei ist (Datei aus demo-pdfs.sql).
-- Absender und Empfänger nur Beispieladressen (example.com, .test).
CREATE OR REPLACE FUNCTION pg_temp.demo_mail(
        p_richtung text, p_von text, p_an text, p_betreff text, p_text text, p_zeit timestamp,
        p_projekt bigint, p_anfrage bigint, p_lieferant bigint, p_antwort_auf bigint DEFAULT NULL,
        p_anhang_dok bigint DEFAULT NULL) RETURNS bigint AS $f$
DECLARE
    mail bigint;
BEGIN
    INSERT INTO email (message_id, direction, from_address, sender_domain, recipient, subject, body, html_body, sent_at,
                       imap_folder, is_read, is_starred, is_potential_inquiry, inquiry_score, processing_status,
                       processed_at, zuordnung_typ, projekt_id, anfrage_id, lieferant_id, parent_email_id,
                       zustell_status, automatische_bestaetigung, einordnung_kategorie, einordnung_quelle,
                       einordnung_belege, eingeordnet_am)
    VALUES ('<demo-' || gen_random_uuid() || '@mustermann-metallbau.test>', p_richtung, p_von, split_part(p_von, '@', 2),
            p_an, p_betreff, p_text, '<p>' || replace(replace(p_text, E'\n\n', '</p><p>'), E'\n', '<br>') || '</p>',
            p_zeit, CASE WHEN p_richtung = 'IN' THEN 'INBOX' END, true, false, false, 0,
            'DONE', p_zeit, CASE WHEN p_projekt IS NOT NULL THEN 'PROJEKT' WHEN p_anfrage IS NOT NULL THEN 'ANFRAGE'
                                 ELSE 'LIEFERANT' END,
            p_projekt, p_anfrage, p_lieferant, p_antwort_auf, 'OFFEN', false,
            -- zugeordnete Mails sind wie im Echtbetrieb vor Spam geschützt (siehe V465)
            'POSTEINGANG', 'SCHUTZ', 'ZUGEORDNET', p_zeit)
    RETURNING id INTO mail;
    IF p_anhang_dok IS NOT NULL THEN
        INSERT INTO email_attachment (email_id, original_filename, stored_filename, mime_type, inline_attachment, ai_processed)
        SELECT mail, replace(d.dokument_nummer, '/', '-') || '.pdf', 'demo-mail-' || d.pdf_dateiname, 'application/pdf',
               false, false
        FROM ausgangs_geschaeftsdokument d WHERE d.id = p_anhang_dok AND d.pdf_dateiname IS NOT NULL;
    END IF;
    RETURN mail;
END
$f$ LANGUAGE plpgsql;
