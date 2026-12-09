-- Demo: abgeschlossene Projekte der letzten zwei Jahre (Teil nach demo-daten.sql, nur wenn
-- Teil 1 in derselben psql-Sitzung geladen hat).
--
-- Datenbasis für die Kategorie-Analyse (Leistungen → Auswertung): Sie liest je
-- abgeschlossenem Projekt die Menge aus projekt_produktkategorie und die Summe der
-- Zeitbuchungen auf diese Zeile und legt eine Gerade hindurch (Zeit = Fixzeit + Steigung × Menge).
--   Treppengeländer: 10 Projekte, Gerade 3 h + 2,1 h/m
--   Balkongeländer:  10 Projekte, Gerade 6 h + 1,6 h/m
-- jeweils mit kleiner Streuung (± 2,7 h), dadurch R² deutlich über 0,95.
--
-- Jedes Projekt ist vollständig wie im echten Betrieb: Angebot → Auftragsbestätigung →
-- Rechnung (gebucht, verschickt, bezahlt, PDF aus demo-pdfs.sql), Zeiten, Material,
-- zwei kurze Bautagebuch-Einträge. Die Rechnungen ergeben den Umsatz der Erfolgsanalyse.

DO $$
DECLARE
    kunden bigint[];
    arbeiter bigint[];
    gaenge bigint[];
    anteile CONSTANT numeric[] := ARRAY[0.12, 0.15, 0.30, 0.30, 0.13];
    pk_gelaender bigint; pk_balkon bigint; lf_stahl bigint;
    ist_treppe boolean;
    menge numeric; gesamt numeric; std numeric; preis numeric;
    tag date;
    p bigint; ppk bigint; ag bigint; ab bigint;
    kd bigint;
    titel text; ort text;
    i int; d int;
BEGIN
    IF current_setting('demo.geladen', true) IS DISTINCT FROM 'ja' THEN
        RAISE NOTICE 'Teil 1 der Demo-Daten wurde nicht geladen, abgeschlossene Projekte werden nicht angelegt.';
        RETURN;
    END IF;

    SELECT array_agg(id ORDER BY kundennummer) INTO kunden FROM kunde;
    arbeiter := ARRAY[pg_temp.demo_ma('Jonas'), pg_temp.demo_ma('Lena'), pg_temp.demo_ma('Paul'), pg_temp.demo_ma('Max')];
    SELECT array_agg(id ORDER BY array_position(ARRAY['Planung & Aufmaß', 'Zuschnitt', 'Schweißen', 'Montage', 'Oberfläche'],
                                                beschreibung::text))
    INTO gaenge FROM arbeitsgang;
    SELECT id INTO STRICT pk_gelaender FROM produktkategorie WHERE bezeichnung = 'Treppengeländer';
    SELECT id INTO STRICT pk_balkon FROM produktkategorie WHERE bezeichnung = 'Balkongeländer';
    SELECT id INTO STRICT lf_stahl FROM lieferanten WHERE lieferantenname = 'Stahlhandel Beispiel KG';

    FOR i IN 1..20 LOOP
        ist_treppe := i <= 10;
        menge := (ARRAY[3, 5, 7, 8, 10, 12, 14, 15, 18, 22, 6, 9, 11, 14, 17, 20, 23, 26, 32, 38])[i];
        gesamt := round(CASE WHEN ist_treppe THEN 3.0 + 2.1 * menge ELSE 6.0 + 1.6 * menge END
                        + ((i * 37) % 7 - 3) * 0.9, 1);
        preis := CASE WHEN ist_treppe THEN 289 ELSE 410 END;
        tag := CURRENT_DATE - 75 - i * 32;
        kd := kunden[1 + i % array_length(kunden, 1)];
        ort := (ARRAY['Musterweg', 'Am Hang', 'Lindenstraße', 'Schulstraße', 'Mühlbach', 'Bergstraße', 'Talblick',
                      'Am Markt', 'Gartenweg', 'Wiesengrund'])[1 + (i - 1) % 10] || ' ' || (i + 2);
        titel := CASE WHEN ist_treppe THEN 'Treppengeländer ' ELSE 'Balkongeländer ' END || ort;

        INSERT INTO projekt (auftragsnummer, bauvorhaben, kurzbeschreibung, kunden_id, strasse, plz, ort, projekt_art,
                             brutto_preis, anlegedatum, abgeschlossen, abschlussdatum, bezahlt, version)
        VALUES (pg_temp.demo_auftragsnummer(tag), titel,
                format('%s m %s, feuerverzinkt und pulverbeschichtet. Montage durch zwei Monteure.', menge,
                       CASE WHEN ist_treppe THEN 'Treppengeländer Flachstahl mit Rundstabfüllung'
                            ELSE 'Balkongeländer mit Lochblechfüllung' END),
                kd, ort, '12345', 'Musterstadt', 'PAUSCHAL', round(menge * preis * 1.19, 2), tag, true, tag + 30, true, 0)
        RETURNING id INTO p;

        INSERT INTO projekt_produktkategorie (projekt_id, produktkategorie_id, menge)
        VALUES (p, CASE WHEN ist_treppe THEN pk_gelaender ELSE pk_balkon END, menge)
        RETURNING id INTO ppk;

        -- Dokumentkette: Angebot eine Woche vor dem Auftrag, AB am Auftragstag, Rechnung nach der Montage
        ag := pg_temp.demo_dokument('ANGEBOT', tag - 7, p, NULL, kd, NULL, titel,
                  jsonb_build_array(jsonb_build_object(
                      't', CASE WHEN ist_treppe THEN 'Treppengeländer Flachstahl, feuerverzinkt'
                                ELSE 'Balkongeländer mit Lochblechfüllung' END,
                      'b', 'Feuerverzinkt und pulverbeschichtet, inklusive Montage.', 'm', menge, 'e', 'lfm', 'p', preis)));
        ab := pg_temp.demo_dokument('AUFTRAGSBESTAETIGUNG', tag, p, NULL, kd, ag, titel,
                  (SELECT jsonb_agg(jsonb_build_object('t', b->>'title', 'b', 'Feuerverzinkt und pulverbeschichtet, inklusive Montage.',
                                                       'm', b->'quantity', 'e', b->>'unit', 'p', b->'price'))
                   FROM ausgangs_geschaeftsdokument d, jsonb_array_elements(d.positionen_json::jsonb->'blocks') b
                   WHERE d.id = ag AND b->>'type' = 'SERVICE'));
        PERFORM pg_temp.demo_dokument('RECHNUNG', tag + 30, p, NULL, kd, ab, titel,
                  (SELECT jsonb_agg(jsonb_build_object('t', b->>'title', 'b', 'Ausgeführt laut Auftragsbestätigung.',
                                                       'm', b->'quantity', 'e', b->>'unit', 'p', b->'price'))
                   FROM ausgangs_geschaeftsdokument d, jsonb_array_elements(d.positionen_json::jsonb->'blocks') b
                   WHERE d.id = ab AND b->>'type' = 'SERVICE'),
                  p_bezahlt => true);

        FOR d IN 1..5 LOOP
            std := round(gesamt * anteile[d], 1);
            INSERT INTO zeitbuchung (mitarbeiter_id, projekt_id, projekt_produktkategorie_id, arbeitsgang_id,
                                     arbeitsgang_stundensatz_id, start_zeit, ende_zeit, anzahl_in_stunden, typ,
                                     erfasst_via, erfasst_am, erfasst_von_mitarbeiter_id, version)
            SELECT arbeiter[1 + (d + i) % 4], p, ppk, gaenge[d], s.id,
                   (tag + d * 2) + time '07:00', (tag + d * 2) + time '07:00' + std * interval '1 hour', std, 'ARBEIT',
                   'MOBILE_APP', (tag + d * 2) + time '07:00', arbeiter[1 + (d + i) % 4], 0
            FROM arbeitsgang_stundensatz s
            WHERE s.arbeitsgang_id = gaenge[d] AND s.jahr = EXTRACT(YEAR FROM tag + d * 2)::int;
        END LOOP;

        INSERT INTO materialkosten (projekt_id, lieferant_id, beschreibung, betrag, rechnungsnummer)
        VALUES (p, lf_stahl, 'Stahl und Verzinkung', round(menge * CASE WHEN ist_treppe THEN 62 ELSE 95 END, 2), 'SB-' || (23000 + i));

        INSERT INTO projekt_notiz (projekt_id, mitarbeiter_id, notiz, erstellt_am, mobile_sichtbar, nur_fuer_ersteller)
        VALUES (p, arbeiter[4], (ARRAY[
                    'Aufmaß gemacht, Anschluss an die Wand mit Schwerlastankern.',
                    'Aufmaß gemacht. Kunde wünscht Farbe RAL 7016 wie die Fenster.',
                    'Aufmaß gemacht, Untergrund ist Beton, keine Besonderheiten.',
                    'Aufmaß gemacht, Zufahrt eng: Material mit dem kleinen Transporter bringen.'])[1 + i % 4],
                (tag + 1) + time '16:00', true, false),
               (p, arbeiter[1 + i % 3], (ARRAY[
                    'Montage fertig, Kunde hat abgenommen. Keine Mängel.',
                    'Montiert und Abdeckkappen gesetzt. Kunde sehr zufrieden.',
                    'Montage fertig, ein Pfosten musste vor Ort gekürzt werden.'])[1 + i % 3],
                (tag + 12) + time '15:30', true, false);
    END LOOP;

    RAISE NOTICE 'Abgeschlossene Projekte geladen: 20 mit Angebot, Auftragsbestätigung und bezahlter Rechnung.';
END $$;
