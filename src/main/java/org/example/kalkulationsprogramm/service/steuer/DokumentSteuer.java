package org.example.kalkulationsprogramm.service.steuer;

import java.math.BigDecimal;
import java.util.Arrays;
import java.util.Objects;

import org.example.kalkulationsprogramm.domain.AusgangsDokumentStand;
import org.example.kalkulationsprogramm.domain.AusgangsGeschaeftsDokument;
import org.example.kalkulationsprogramm.domain.Steuerart;

/**
 * Umsatzsteuer, wie sie auf einem bestimmten Dokument steht: Steuerart und wirklich gespeicherter
 * Satz (rein, ohne Spring). Beide können auseinanderliegen: Altbestand trägt z. B. 16 % aus 2020.
 * Druck, E-Rechnung und Anzeige nehmen deshalb diesen Satz, nie {@link Steuerart#getSatz()} direkt.
 *
 * @param steuerart Steuerart des Dokuments
 * @param satz      Satz als Anteil; ohne Angabe der Satz der Steuerart, bei einer Steuerart ohne
 *                  Umsatzsteuer immer 0
 */
public record DokumentSteuer(Steuerart steuerart, BigDecimal satz) {

    public DokumentSteuer {
        Objects.requireNonNull(steuerart, "Die Steuerart fehlt");
        satz = satz == null || !steuerart.weistSteuerAus() ? steuerart.getSatz() : satz;
    }

    /** Neues oder nicht gespeichertes Dokument: der Satz der Steuerart. */
    public static DokumentSteuer fuer(Steuerart steuerart) {
        return new DokumentSteuer(steuerart, null);
    }

    /** Gespeicherter Satz des Dokuments, sonst der seines Vorgängers, sonst der der Steuerart. */
    public static DokumentSteuer aus(AusgangsGeschaeftsDokument dokument) {
        AusgangsGeschaeftsDokument vorgaenger = dokument.getVorgaenger();
        return new DokumentSteuer(dokument.getSteuerart(), dokument.getMwstSatz() != null || vorgaenger == null
                ? dokument.getMwstSatz() : vorgaenger.getMwstSatz());
    }

    /** Gespeicherter Satz dieses Stands, sonst der seiner Steuerart. */
    public static DokumentSteuer aus(AusgangsDokumentStand stand) {
        return new DokumentSteuer(stand.getSteuerart(), stand.getMwstSatz());
    }

    /**
     * Umsatzsteuer, mit der ein Kunde ein Dokument digital angenommen hat. Die Freigabe friert beim
     * Versand Steuerart und Satz ein; beides zählt, auch wenn das Dokument danach umgestellt wurde.
     *
     * <p>Alt-Freigaben (vor V475) kennen nur den Satz. Dann kommt die Steuerart vom Dokument, solange
     * dessen Satz noch passt, sonst ist es die erste Steuerart mit diesem Satz. § 13b UStG wird es mit
     * eingefrorenem Satz nie: Die Art gab es damals nicht, der Kunde hat sie also nie angenommen.
     *
     * @param eingefroreneArt   Steuerart der Freigabe; {@code null} bei Alt-Freigaben
     * @param eingefrorenerSatz Satz der Freigabe; {@code null} bei Alt-Freigaben
     * @param dokument          Quelldokument; {@code null}, wenn es nicht mehr da ist
     */
    public static DokumentSteuer angenommen(Steuerart eingefroreneArt, BigDecimal eingefrorenerSatz,
                                            AusgangsGeschaeftsDokument dokument) {
        if (eingefroreneArt != null) {
            return new DokumentSteuer(eingefroreneArt, eingefrorenerSatz);
        }
        if (dokument != null) {
            DokumentSteuer jetzt = aus(dokument);
            if (eingefrorenerSatz == null || (jetzt.steuerart != Steuerart.BAULEISTUNG_13B
                    && jetzt.satz.compareTo(eingefrorenerSatz) == 0)) {
                return jetzt;
            }
        }
        if (eingefrorenerSatz == null) {
            return fuer(Steuerart.REGEL);
        }
        Steuerart passend = Arrays.stream(Steuerart.values())
                .filter(art -> art.getSatz().compareTo(eingefrorenerSatz) == 0)
                .findFirst().orElse(Steuerart.REGEL);
        return new DokumentSteuer(passend, eingefrorenerSatz);
    }

    /** Satz in Prozent ohne Nachkommanullen, z. B. {@code 19} oder {@code 13.53}. */
    public BigDecimal prozent() {
        return new BigDecimal(satz.movePointRight(2).stripTrailingZeros().toPlainString());
    }

    /** Satz zum Drucken, z. B. „19“ oder „13,53“ (ohne Prozentzeichen). */
    public String prozentText() {
        return prozent().toPlainString().replace('.', ',');
    }

    /** Steht auf dem Dokument eine Zeile „Umsatzsteuer“? */
    public boolean weistSteuerAus() {
        return steuerart.weistSteuerAus();
    }

    /** Pflichthinweis unter der Summe; {@code null} = keiner. */
    public String hinweis() {
        return steuerart.getHinweis();
    }
}
