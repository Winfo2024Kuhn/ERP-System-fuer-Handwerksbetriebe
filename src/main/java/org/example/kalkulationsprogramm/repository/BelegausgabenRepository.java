package org.example.kalkulationsprogramm.repository;

import java.time.LocalDate;
import java.util.List;

import org.example.kalkulationsprogramm.domain.Beleg;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;
import org.springframework.data.repository.query.Param;

/**
 * „Kassenbons & Barausgaben“ der Erfolgsanalyse: die einzige Stelle, die festlegt, welche Belege dort zählen. Liest
 * nur Summen. Die Regeln zu Beleg {@code b}, Konto {@code sk} und Lieferant {@code l} kommen, wo es sie schon gibt,
 * aus {@link BelegRepository}. Konto, Kontonummer und Dokumentart dürfen fehlen, deshalb die Prüfungen auf NULL.
 */
public interface BelegausgabenRepository extends Repository<Beleg, Long> {

    /**
     * Löhne, Sozialabgaben, Berufsgenossenschaft und Aushilfslöhne gehören in der Erfolgsanalyse zu „Löhne“, egal wie
     * sie bezahlt wurden. „Löhne“ liest nur Lohnabrechnungen: Ein bar gezahlter Lohn ohne Abrechnung fehlt deshalb in
     * beiden Posten. Vom Typ her müssen es Kosten sein, nicht privat, neutral oder Ertrag.
     */
    String KOSTENKONTO_OHNE_LOHN = "(sk.nummer IS NULL OR sk.nummer NOT IN ('4120', '4130', '4140', '4150')) "
            + "AND (sk.id IS NULL OR sk.kontoTyp = org.example.kalkulationsprogramm.domain.SachkontoTyp.AUFWAND) ";

    /** Angebot, Auftragsbestätigung und Zeugnis sind keine Zahlung, ein Lieferschein nur, wenn er bar bezahlt wurde. */
    String IST_ZAHLUNG = "(b.dokumentTyp IS NULL OR b.dokumentTyp NOT IN ("
            + "  org.example.kalkulationsprogramm.domain.LieferantDokumentTyp.ANGEBOT, "
            + "  org.example.kalkulationsprogramm.domain.LieferantDokumentTyp.AUFTRAGSBESTAETIGUNG, "
            + "  org.example.kalkulationsprogramm.domain.LieferantDokumentTyp.WERKSTOFFZEUGNIS, "
            + "  org.example.kalkulationsprogramm.domain.LieferantDokumentTyp.LIEFERSCHEIN) "
            + "OR b.dokumentTyp = org.example.kalkulationsprogramm.domain.LieferantDokumentTyp.LIEFERSCHEIN "
            + "  AND b.belegKategorie = org.example.kalkulationsprogramm.domain.BelegKategorie.KASSE_AUSGABE) ";

    /**
     * Ausdrücklich „noch nicht bezahlt“ zählt nicht, wie beim Einkauf. Ohne Wahl ({@code NULL}, auch alle Belege vor
     * V492) gilt der Beleg als bezahlt; Bares und Kassenbons sind es immer ({@code BelegZahlstand.istImmerBezahlt}).
     */
    String NICHT_OFFEN = "(b.bezahlt IS NULL OR b.bezahlt = true OR " + BelegRepository.BAR
            + " OR " + BelegRepository.KASSENBON + ") ";

    /** Arten, die „Einkauf“ zählt ({@link LieferantGeschaeftsdokumentRepository#findRechnungenByDatumBetween}). */
    String ZAEHLT_IM_EINKAUF = " IN (org.example.kalkulationsprogramm.domain.LieferantDokumentTyp.RECHNUNG, "
            + "org.example.kalkulationsprogramm.domain.LieferantDokumentTyp.GUTSCHRIFT) ";

    /**
     * Weder am Beleg noch als gleiches Papier gibt es eine Lieferantenrechnung, auch keine offene: Sie zählt unter
     * „Einkauf“, sobald sie bezahlt ist. Andere Dokumentarten schließen nicht aus, sonst fiele die Ausgabe ganz heraus.
     */
    String KEINE_LIEFERANTENRECHNUNG = "NOT EXISTS (SELECT d.id FROM LieferantDokument d WHERE d.beleg = b "
            + "    AND d.typ" + ZAEHLT_IM_EINKAUF + ") "
            + "AND NOT EXISTS (SELECT g.id FROM LieferantGeschaeftsdokument g JOIN g.dokument gd WHERE "
            + BelegRepository.GLEICHES_PAPIER + " AND gd.typ" + ZAEHLT_IM_EINKAUF + ") ";

    /** Wie {@code Beleg.getBuchungsbetragNetto()}: beim gemischten Bon der Firmenanteil, ohne Netto der Bruttobetrag. */
    String NETTO = "(CASE WHEN b.aufteilungsModus = "
            + "org.example.kalkulationsprogramm.domain.BelegAufteilungsModus.TEILWEISE "
            + "THEN COALESCE(b.betragFirmaNetto, b.betragFirmaBrutto, b.betragNetto, b.betragBrutto) "
            + "ELSE COALESCE(b.betragNetto, b.betragBrutto) END)";

    /** Wie {@code Beleg.getBuchungsbetragBrutto()}, ohne Brutto der Nettobetrag. */
    String BRUTTO = "COALESCE(" + BelegRepository.BUCHUNGSBETRAG_BRUTTO + ", " + NETTO + ")";

    /** Eine Gutschrift zieht ab, egal mit welchem Vorzeichen sie erfasst ist. */
    String WENN_GUTSCHRIFT = "SUM(CASE WHEN b.dokumentTyp = "
            + "org.example.kalkulationsprogramm.domain.LieferantDokumentTyp.GUTSCHRIFT THEN -ABS(";

    /**
     * Geprüfte Ausgaben ohne Lieferantenrechnung, summiert je Monat des Belegdatums; Monate ohne Belege fehlen. Über
     * mehrere Jahre verteilte Belege zählen voll in ihrem Monat.
     */
    @Query("SELECT new org.example.kalkulationsprogramm.repository.BelegausgabenJeMonat(month(b.belegDatum), "
            + WENN_GUTSCHRIFT + NETTO + ") ELSE " + NETTO + " END), "
            + WENN_GUTSCHRIFT + BRUTTO + ") ELSE " + BRUTTO + " END)) "
            + "FROM Beleg b LEFT JOIN b.sachkonto sk LEFT JOIN b.lieferant l "
            + "WHERE b.status = org.example.kalkulationsprogramm.domain.BelegStatus.VALIDIERT "
            + "AND b.belegDatum BETWEEN :von AND :bis "
            + "AND " + BelegRepository.KOSTENRELEVANT
            + "AND " + KOSTENKONTO_OHNE_LOHN
            + "AND " + IST_ZAHLUNG
            + "AND " + NICHT_OFFEN
            + "AND " + KEINE_LIEFERANTENRECHNUNG
            + "GROUP BY month(b.belegDatum)")
    List<BelegausgabenJeMonat> summeJeMonat(@Param("von") LocalDate von, @Param("bis") LocalDate bis);
}
