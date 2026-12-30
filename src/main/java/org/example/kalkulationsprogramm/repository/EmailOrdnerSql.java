package org.example.kalkulationsprogramm.repository;

import org.example.kalkulationsprogramm.domain.EmailOrdner;

/**
 * Welche Mails gehören in welchen Ordner – als native SQL-Bedingung auf {@code email e}
 * (PostgreSQL). Grundlage der Suche „In diesem Ordner“: Treffer sind genau die Mails, die die
 * Ordnerliste ({@code GET /api/emails/{ordner}}) zeigt, eingeschränkt auf die Suchwörter.
 *
 * <p>Die Ordnerlisten selbst laufen über die JPQL-Abfragen in {@link EmailRepository}
 * ({@code findInboxFiltered}, …) bzw. für Spam, Newsletter und Papierkorb über
 * {@link FristOrdnerAbfragen}. Wer dort eine Regel ändert, ändert sie hier mit –
 * {@code DatenbankKompatibilitaetEmailSucheTest} prüft je Ordner, dass Liste und Suche dieselben
 * Mails meinen. Die Suche kennt keine Frist: Sie findet in Spam, Newsletter und Papierkorb auch
 * Mails, die die Ordnerliste nach 30 Tagen ausblendet. „Nicht zugeordnet“ ({@link #NICHT_ZUGEORDNET}) gibt es nur einmal: auch
 * {@code EmailRepository.findUnassigned} nutzt diese Konstante.</p>
 */
final class EmailOrdnerSql {

    /** Benannter Parameter des Steuerberater-Ordners: Regex der Domains, siehe {@link EmailSuchAbfrage}. */
    static final String STEUERBERATER_MUSTER = "steuerberaterMuster";

    /**
     * Adresse aus {@code "Name <adresse>"}, klein geschrieben; {@code NULL} ohne Klammern. Stehen mehrere
     * {@code <…>} im Absender, zählt das erste Paar. {@code REGEXP_SUBSTR} statt {@code SUBSTRING … FROM},
     * weil es auch die H2-Datenbank der Unit-Tests kennt.
     */
    private static final String ADRESSE_IN_KLAMMERN =
            "REGEXP_SUBSTR(LOWER(e.from_address), '<([^<>]*)>', 1, 1, 'c', 1)";

    /** Der Absender als nackte Adresse und die Adresse in Klammern, zum Vergleich mit {@code IN}. */
    private static final String ABSENDER = "(LOWER(e.from_address), " + ADRESSE_IN_KLAMMERN + ")";

    /** Alle Adressen bekannter Kunden, unabhängig von der Mail (deshalb nur einmal je Abfrage berechnet). */
    private static final String BEKANNTE_ADRESSEN = """
            (
                      SELECT LOWER(pke.email) FROM projekt_kunden_emails pke WHERE pke.email IS NOT NULL
                      UNION ALL
                      SELECT LOWER(ake.email) FROM anfrage_kunden_emails ake WHERE ake.email IS NOT NULL
                      UNION ALL
                      SELECT LOWER(ke.email) FROM kunden_emails ke WHERE ke.email IS NOT NULL
                      UNION ALL
                      SELECT LOWER(ka.email) FROM kunde_ansprechpartner ka WHERE ka.email IS NOT NULL
                  )""";

    /**
     * Schneller Vorfilter: Der Absender ist überhaupt eine bekannte Adresse. Die zwei getrennten
     * {@code IN} mit {@code OR} so lassen: Nur dann baut PostgreSQL die Liste einmal als Hash-Tabelle
     * („hashed SubPlan“) und schlägt je Mail nur nach.
     */
    private static final String ABSENDER_BEKANNT = "(LOWER(e.from_address) IN " + BEKANNTE_ADRESSEN
            + " OR " + ADRESSE_IN_KLAMMERN + " IN " + BEKANNTE_ADRESSEN + ")";

    /**
     * „Nicht zugeordnet“: unzugeordnete eingehende Mails von BEKANNTEN Kunden (Absender exakt in
     * kunden_emails, kunde_ansprechpartner, anfrage_kunden_emails oder projekt_kunden_emails), ohne Newsletter, und das
     * Sendedatum liegt innerhalb von ±1 Monat um Anlege- bzw. Abschlussdatum eines passenden
     * Projekts oder einer passenden Anfrage (Karenzzeit). Vier EXISTS-Zweige: Projekt-Kunden,
     * Anfrage-Kunden, Kunden und ihre Ansprechpartner über ihre Projekte. Ohne SQL-Kommentare, weil die Bedingung in andere
     * Abfragen eingesetzt wird.
     *
     * <p>Die EXISTS-Zweige laufen erst nach dem Vorfilter {@link #ABSENDER_BEKANNT}, also nur für die
     * wenigen Mails bekannter Absender; sonst würde jede Mail gegen jede Adresse aller vier Tabellen
     * verglichen. Das E-Mail-Center fragt den Ordner alle 30 Sekunden ab.
     * {@code DatenbankKompatibilitaetNichtZugeordnetTest} prüft Ergebnis und Plan.</p>
     *
     * <p>Verglichen wird auf Gleichheit, ohne Groß-/Kleinschreibung: {@code _} und {@code %} in einer
     * gespeicherten Adresse sind normale Zeichen, keine Platzhalter.</p>
     */
    static final String NICHT_ZUGEORDNET = """
            e.zuordnung_typ = 'KEINE'
              AND e.direction = 'IN'
              AND e.projekt_id IS NULL
              AND e.anfrage_id IS NULL
              AND e.lieferant_id IS NULL
              AND e.deleted_at IS NULL
              AND e.einordnung_kategorie IS DISTINCT FROM 'SPAM'
              AND LOWER(COALESCE(e.subject, '')) NOT LIKE '%newsletter%'
              AND LOWER(COALESCE(e.body, '')) NOT LIKE '%newsletter%'
              AND """ + " " + ABSENDER_BEKANNT + """

              AND (
                  EXISTS (
                      SELECT 1 FROM projekt_kunden_emails pke
                      JOIN projekt p ON pke.projekt_id = p.id
                      WHERE LOWER(pke.email) IN """ + " " + ABSENDER + """

                      AND (
                          (CAST(e.sent_at AS DATE) BETWEEN p.anlegedatum - INTERVAL '1' MONTH AND COALESCE(p.abschlussdatum, p.anlegedatum) + INTERVAL '1' MONTH)
                      )
                  )
                  OR
                  EXISTS (
                      SELECT 1 FROM anfrage_kunden_emails ake
                      JOIN anfrage a ON ake.anfrage_id = a.id
                      WHERE LOWER(ake.email) IN """ + " " + ABSENDER + """

                      AND (
                          CAST(e.sent_at AS DATE) BETWEEN a.anlegedatum - INTERVAL '1' MONTH AND COALESCE(a.anlegedatum, CURRENT_DATE) + INTERVAL '1' MONTH
                      )
                  )
                  OR
                  EXISTS (
                      SELECT 1 FROM kunden_emails ke
                      JOIN kunde k ON ke.kunden_id = k.id
                      JOIN projekt p ON p.kunden_id = k.id
                      WHERE LOWER(ke.email) IN """ + " " + ABSENDER + """

                      AND (
                          (CAST(e.sent_at AS DATE) BETWEEN p.anlegedatum - INTERVAL '1' MONTH AND COALESCE(p.abschlussdatum, p.anlegedatum) + INTERVAL '1' MONTH)
                      )
                  )
                  OR
                  EXISTS (
                      SELECT 1 FROM kunde_ansprechpartner ka
                      JOIN projekt p ON p.kunden_id = ka.kunde_id
                      WHERE ka.email IS NOT NULL
                      AND LOWER(ka.email) IN """ + " " + ABSENDER + """

                      AND (
                          (CAST(e.sent_at AS DATE) BETWEEN p.anlegedatum - INTERVAL '1' MONTH AND COALESCE(p.abschlussdatum, p.anlegedatum) + INTERVAL '1' MONTH)
                      )
                  )
              )
            """;

    private static final String OHNE_ZUORDNUNG = "e.zuordnung_typ = 'KEINE' AND e.projekt_id IS NULL "
            + "AND e.anfrage_id IS NULL AND e.lieferant_id IS NULL";

    /** {@code findInboxFiltered} minus „Nicht zugeordnet“ (wie {@code GET /api/emails/inbox}). */
    private static final String POSTEINGANG = "e.direction = 'IN' AND " + OHNE_ZUORDNUNG
            + " AND e.deleted_at IS NULL"
            + " AND (e.einordnung_kategorie IS NULL OR e.einordnung_kategorie = 'POSTEINGANG')"
            + " AND e.is_potential_inquiry = FALSE AND NOT COALESCE((" + NICHT_ZUGEORDNET + "), FALSE)";

    /**
     * Steuerberater-Ordner (ohne Spam): eine Adresse in Absender, Empfänger oder CC aus genau einer der Domains
     * (Regex {@code @(domain1|domain2)($|[^a-z0-9.-])} – „kanzlei.de“ trifft nicht
     * „kanzlei.de.example.org“), wie {@code SteuerberaterOrdner.emails()}.
     */
    private static final String STEUERBERATER = "e.deleted_at IS NULL"
            + " AND e.einordnung_kategorie IS DISTINCT FROM 'SPAM' AND ("
            + "LOWER(COALESCE(e.from_address, '')) ~ CAST(:" + STEUERBERATER_MUSTER + " AS text) "
            + "OR LOWER(COALESCE(e.recipient, '')) ~ CAST(:" + STEUERBERATER_MUSTER + " AS text) "
            + "OR LOWER(COALESCE(e.cc, '')) ~ CAST(:" + STEUERBERATER_MUSTER + " AS text))";

    private EmailOrdnerSql() {
    }

    /** SQL-Bedingung des Ordners; {@link EmailOrdner#ALLE} = alle Mails (auch Papierkorb). */
    static String bedingung(EmailOrdner ordner) {
        return switch (ordner) {
            case ALLE -> "TRUE";
            case INBOX -> POSTEINGANG;
            case SENT -> "e.direction = 'OUT' AND e.deleted_at IS NULL";
            case TRASH -> "e.deleted_at IS NOT NULL";
            case SPAM -> "e.einordnung_kategorie = 'SPAM' AND e.deleted_at IS NULL AND " + OHNE_ZUORDNUNG;
            case NEWSLETTER -> "e.einordnung_kategorie = 'NEWSLETTER' AND e.deleted_at IS NULL AND "
                    + OHNE_ZUORDNUNG;
            case STARRED -> "e.is_starred = TRUE AND e.deleted_at IS NULL";
            case PROJECTS -> "e.zuordnung_typ = 'PROJEKT' AND e.direction = 'IN' AND e.deleted_at IS NULL";
            case OFFERS -> "e.zuordnung_typ = 'ANFRAGE' AND e.direction = 'IN' AND e.deleted_at IS NULL";
            case SUPPLIERS -> "e.zuordnung_typ = 'LIEFERANT' AND e.direction = 'IN' AND e.deleted_at IS NULL";
            case TAX_ADVISORS -> STEUERBERATER;
            case UNASSIGNED -> "(" + NICHT_ZUGEORDNET + ")";
            case INQUIRIES -> "e.is_potential_inquiry = TRUE AND e.einordnung_kategorie IS DISTINCT FROM 'SPAM'"
                    + " AND e.deleted_at IS NULL"
                    + " AND e.direction = 'IN' AND " + OHNE_ZUORDNUNG;
        };
    }
}
