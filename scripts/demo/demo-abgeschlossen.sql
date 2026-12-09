-- Demo: abgeschlossene Projekte der letzten zwei Jahre (Teil nach demo-daten.sql, nur wenn
-- Teil 1 in derselben psql-Sitzung geladen hat).
--
-- Datenbasis für die Kategorie-Analyse (Leistungen → Ordner → Auswertung): Sie liest je
-- abgeschlossenem Projekt die Menge aus projekt_produktkategorie und die Summe der
-- Zeitbuchungen auf diese Zeile und legt eine Gerade hindurch:
-- Zeit = Grundzeit (Rüsten, Anfahrt, Aufmaß) + Stunden je Einheit × Menge.
-- Fünf Ordner mit je sechs Projekten unterschiedlicher Größe:
--   Treppengeländer   3 h + 2,1 h je m
--   Balkongeländer    6 h + 1,6 h je m
--   Zaunanlage        4 h + 0,45 h je m
--   Hoftor           10 h + 3,5 h je m Torbreite
--   Vordach           5 h + 2,4 h je m² Dachfläche
-- Die Zeiten streuen um höchstens ± 4,5 % um die Gerade, dadurch R² deutlich über 0,95.
--
-- Jedes Projekt ist vollständig wie im echten Betrieb: Angebot → Auftragsbestätigung →
-- Rechnung (gebucht, verschickt, bezahlt, PDF aus demo-pdfs.sql), Zeiten, Material,
-- zwei kurze Bautagebuch-Einträge. Die Rechnungen ergeben den Umsatz der Erfolgsanalyse.
-- Aufmaß und Planung bucht das Büro (Max Mustermann, Erika Musterfrau), Zuschnitt bis
-- Oberfläche die Werkstatt (Jonas, Lena, Paul): So hat jeder Mitarbeiter Zeiten.

DO $$
DECLARE
    kunden bigint[];
    buero bigint[];
    werkstatt bigint[];
    gaenge bigint[];
    anteile CONSTANT numeric[] := ARRAY[0.12, 0.15, 0.30, 0.30, 0.13];
    lf_stahl bigint;
    k record;
    menge numeric; gesamt numeric; std numeric;
    tag date;
    arbeitstag date;
    p bigint; ppk bigint; ag bigint; ab bigint;
    kd bigint; wer bigint;
    titel text; ort text;
    i int; d int; nr int;
BEGIN
    IF current_setting('demo.geladen', true) IS DISTINCT FROM 'ja' THEN
        RAISE NOTICE 'Teil 1 der Demo-Daten wurde nicht geladen, abgeschlossene Projekte werden nicht angelegt.';
        RETURN;
    END IF;

    SELECT array_agg(id ORDER BY kundennummer) INTO kunden FROM kunde;
    buero := ARRAY[pg_temp.demo_ma('Max'), pg_temp.demo_ma('Erika')];
    werkstatt := ARRAY[pg_temp.demo_ma('Jonas'), pg_temp.demo_ma('Lena'), pg_temp.demo_ma('Paul')];
    SELECT array_agg(id ORDER BY array_position(ARRAY['Planung & Aufmaß', 'Zuschnitt', 'Schweißen', 'Montage', 'Oberfläche'],
                                                beschreibung::text))
    INTO gaenge FROM arbeitsgang
    WHERE beschreibung IN ('Planung & Aufmaß', 'Zuschnitt', 'Schweißen', 'Montage', 'Oberfläche');
    SELECT id INTO STRICT lf_stahl FROM lieferanten WHERE lieferantenname = 'Stahlhandel Beispiel KG';

    -- Projekt i gehört zum Ordner (i - 1) % 5 + 1 und nimmt dort die Menge Nummer (i - 1) / 5 + 1:
    -- So wechseln sich die Ordner über die zwei Jahre ab.
    FOR i IN 1..30 LOOP
        nr := (i - 1) / 5 + 1;
        SELECT * INTO STRICT k FROM (VALUES
            (1, 'Treppengeländer', 'lfm', 3.0, 2.1, 289, 62, ARRAY[4, 6, 9, 12, 16, 21]::numeric[],
             'Treppengeländer Flachstahl, feuerverzinkt', 'Pfosten 40x10, Handlauf Rundrohr 42,4, Füllung Rundstab. Feuerverzinkt und pulverbeschichtet, inklusive Montage.'),
            (2, 'Balkongeländer', 'lfm', 6.0, 1.6, 410, 95, ARRAY[6, 10, 14, 19, 25, 32]::numeric[],
             'Balkongeländer mit Lochblechfüllung', 'Feuerverzinkt und pulverbeschichtet, Pfosten seitlich an der Balkonplatte, inklusive Montage.'),
            (3, 'Zaunanlage', 'lfm', 4.0, 0.45, 95, 38, ARRAY[15, 25, 40, 55, 70, 90]::numeric[],
             'Stabgitterzaun 8/6/8, Höhe 1,23 m', 'Pfosten 60x40 in Punktfundamenten, feuerverzinkt und pulverbeschichtet RAL 7016.'),
            (4, 'Hoftor', 'lfm', 10.0, 3.5, 1150, 420, ARRAY[2.5, 3, 3.5, 4.5, 5.5, 7]::numeric[],
             'Drehtor zweiflügelig nach Maß (je m Torbreite)', 'Rahmen 60x40, Füllung Flachstahl senkrecht, Torpfosten 120x120, Bodenriegel und Feststeller.'),
            (5, 'Vordach', 'm²', 5.0, 2.4, 990, 380, ARRAY[1.5, 2.4, 3, 4.5, 6, 8]::numeric[],
             'Vordach Stahl/VSG (je m² Dachfläche)', 'Tragkonstruktion Stahl feuerverzinkt, Wandkonsolen und Zugstangen, Glas VSG 2 x 8 mm.')
        ) AS t(nr, kategorie, einheit, grundzeit, je_einheit, preis, material, mengen, position, text)
        WHERE t.nr = (i - 1) % 5 + 1;

        menge := k.mengen[nr];
        gesamt := round((k.grundzeit + k.je_einheit * menge) * (1 + ((i * 37) % 7 - 3) * 0.015), 1);
        tag := CURRENT_DATE - 75 - i * 22;
        kd := kunden[1 + i % array_length(kunden, 1)];
        ort := (ARRAY['Musterweg', 'Am Hang', 'Lindenstraße', 'Schulstraße', 'Mühlbach', 'Bergstraße', 'Talblick',
                      'Am Markt', 'Gartenweg', 'Wiesengrund', 'Ahornweg', 'Kirchplatz', 'Feldstraße'])[1 + (i - 1) % 13]
               || ' ' || (i + 2);
        titel := k.kategorie || ' ' || ort;

        INSERT INTO projekt (auftragsnummer, bauvorhaben, kurzbeschreibung, kunden_id, strasse, plz, ort, projekt_art,
                             brutto_preis, anlegedatum, abgeschlossen, abschlussdatum, bezahlt, version)
        VALUES (pg_temp.demo_auftragsnummer(tag), titel,
                format('%s %s %s. %s', replace(menge::text, '.', ','), k.einheit, k.position, k.text),
                kd, ort, '12345', 'Musterstadt', 'PAUSCHAL', round(menge * k.preis * 1.19, 2), tag, true, tag + 30, true, 0)
        RETURNING id INTO p;

        INSERT INTO projekt_produktkategorie (projekt_id, produktkategorie_id, menge)
        SELECT p, pk.id, menge FROM produktkategorie pk WHERE pk.bezeichnung = k.kategorie
        RETURNING id INTO STRICT ppk;

        -- Dokumentkette: Angebot eine Woche vor dem Auftrag, AB am Auftragstag, Rechnung nach der Montage
        ag := pg_temp.demo_dokument('ANGEBOT', tag - 7, p, NULL, kd, NULL, titel,
                  jsonb_build_array(jsonb_build_object('t', k.position, 'b', k.text, 'm', menge, 'e', k.einheit, 'p', k.preis)));
        ab := pg_temp.demo_dokument('AUFTRAGSBESTAETIGUNG', tag, p, NULL, kd, ag, titel,
                  jsonb_build_array(jsonb_build_object('t', k.position, 'b', k.text, 'm', menge, 'e', k.einheit, 'p', k.preis)));
        PERFORM pg_temp.demo_dokument('RECHNUNG', tag + 30, p, NULL, kd, ab, titel,
                  jsonb_build_array(jsonb_build_object('t', k.position, 'b', 'Ausgeführt laut Auftragsbestätigung.',
                                                       'm', menge, 'e', k.einheit, 'p', k.preis)),
                  p_bezahlt => true);

        FOR d IN 1..5 LOOP
            std := round(gesamt * anteile[d], 1);
            wer := CASE WHEN d = 1 THEN buero[1 + i % 2] ELSE werkstatt[1 + (d + i) % 3] END;
            -- Arbeitsschritte alle zwei Tage; fällt einer auf Wochenende oder Feiertag, auf den nächsten Werktag
            arbeitstag := tag + d * 2;
            WHILE EXTRACT(ISODOW FROM arbeitstag) > 5 OR EXISTS (SELECT 1 FROM feiertag f WHERE f.datum = arbeitstag AND f.aktiv) LOOP
                arbeitstag := arbeitstag + 1;
            END LOOP;
            INSERT INTO zeitbuchung (mitarbeiter_id, projekt_id, projekt_produktkategorie_id, arbeitsgang_id,
                                     arbeitsgang_stundensatz_id, start_zeit, ende_zeit, anzahl_in_stunden, typ,
                                     erfasst_via, erfasst_am, erfasst_von_mitarbeiter_id, version)
            SELECT wer, p, ppk, gaenge[d], s.id,
                   arbeitstag + time '07:00', arbeitstag + time '07:00' + std * interval '1 hour', std, 'ARBEIT',
                   'MOBILE_APP', arbeitstag + time '07:00', wer, 0
            FROM arbeitsgang_stundensatz s
            WHERE s.arbeitsgang_id = gaenge[d] AND s.jahr = EXTRACT(YEAR FROM arbeitstag)::int;
        END LOOP;

        INSERT INTO materialkosten (projekt_id, lieferant_id, beschreibung, betrag, rechnungsnummer)
        VALUES (p, lf_stahl, 'Stahl und Verzinkung', round(menge * k.material, 2), 'SB-' || (23000 + i));

        INSERT INTO projekt_notiz (projekt_id, mitarbeiter_id, notiz, erstellt_am, mobile_sichtbar, nur_fuer_ersteller)
        VALUES (p, buero[1 + i % 2], (ARRAY[
                    'Aufmaß gemacht, Anschluss an die Wand mit Schwerlastankern.',
                    'Aufmaß gemacht. Kunde wünscht Farbe RAL 7016 wie die Fenster.',
                    'Aufmaß gemacht, Untergrund ist Beton, keine Besonderheiten.',
                    'Aufmaß gemacht, Zufahrt eng: Material mit dem kleinen Transporter bringen.'])[1 + i % 4],
                (tag + 1) + time '16:00', true, false),
               (p, werkstatt[1 + i % 3], (ARRAY[
                    'Montage fertig, Kunde hat abgenommen. Keine Mängel.',
                    'Montiert und Abdeckkappen gesetzt. Kunde sehr zufrieden.',
                    'Montage fertig, ein Pfosten musste vor Ort gekürzt werden.'])[1 + i % 3],
                (tag + 12) + time '15:30', true, false);
    END LOOP;

    RAISE NOTICE 'Abgeschlossene Projekte geladen: 30 in fünf Ordnern, mit Angebot, Auftragsbestätigung und bezahlter Rechnung.';
END $$;
