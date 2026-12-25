package org.example.kalkulationsprogramm.service.nachkalkulation;

import java.math.BigDecimal;

import org.example.kalkulationsprogramm.domain.ArtikelInProjekt;

/** Was eine Artikelposition am Projekt insgesamt kostet (rein, ohne Spring). */
public final class ArtikelGesamtpreis {

    private ArtikelGesamtpreis() {
    }

    /**
     * Menge der Position in ihrer Verrechnungseinheit - Stück, Meter oder Kilogramm, je nachdem, wie der
     * Artikel abgerechnet wird. Fehlt die Einheit oder die Menge, 0.
     */
    public static BigDecimal menge(ArtikelInProjekt position) {
        if (position.getArtikel() == null || position.getArtikel().getVerrechnungseinheit() == null) {
            return BigDecimal.ZERO;
        }
        BigDecimal menge = switch (position.getArtikel().getVerrechnungseinheit()) {
            case STUECK -> position.getStueckzahl() == null ? null : BigDecimal.valueOf(position.getStueckzahl());
            case LAUFENDE_METER, QUADRATMETER -> position.getMeter();
            case KILOGRAMM -> position.getKilogramm();
        };
        return menge == null ? BigDecimal.ZERO : menge;
    }

    /**
     * Gesamtpreis der Position, {@code null} ohne jeden Preis.
     *
     * <p>Der Knackpunkt ist {@code preisProStueck}: Das Feld trägt je nach Herkunft zwei verschiedene
     * Bedeutungen.
     *
     * <ul>
     *   <li>Hakt der Einkäufer eine Bestellung ab, rechnet {@code BestellungService.setBestellt} die Summe
     *       aus und schreibt sie dort hinein - der Wert ist dann bereits der Gesamtpreis und darf nicht noch
     *       einmal mit der Menge multipliziert werden.</li>
     *   <li>Über {@code fuegeArtikelMaterialkosten} angelegte Positionen (Lagerware und offene Bedarfe)
     *       tragen dort den Preis je Einheit.</li>
     * </ul>
     *
     * <p>Unterschieden wird an {@code bestellt}/{@code ausLager}, nicht am hängenden Preisstand: V339 hat den
     * Preisbezug nachträglich auch an längst abgehakte Bestellungen zurückgehängt, deren
     * {@code preisProStueck} trotzdem die eingefrorene Summe blieb.
     */
    public static BigDecimal fuer(ArtikelInProjekt position) {
        // Abgehakte Bestellung - die Summe steht fest. Lagerware läuft nie über diesen Weg, sie ist nur
        // deshalb "bestellt", damit sie aus der offenen Bestellliste fällt.
        if (position.isBestellt() && !position.isAusLager()) {
            return position.getPreisProStueck();
        }
        // Sonst je Einheit: Der verknüpfte Preisstand hat Vorrang. Fehlt er oder sein Preis, bleibt der beim
        // Anlegen festgehaltene Einzelpreis.
        BigDecimal jeEinheit = position.getLieferantenArtikelPreis() != null
                && position.getLieferantenArtikelPreis().getPreis() != null
                ? position.getLieferantenArtikelPreis().getPreis()
                : position.getPreisProStueck();
        return jeEinheit == null ? null : jeEinheit.multiply(menge(position));
    }
}
