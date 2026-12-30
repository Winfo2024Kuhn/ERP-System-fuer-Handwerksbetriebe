package org.example.kalkulationsprogramm.service.wareneingang;

import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.example.kalkulationsprogramm.domain.LieferantDokument;
import org.example.kalkulationsprogramm.domain.LieferantGeschaeftsdokument;
import org.example.kalkulationsprogramm.domain.Mitarbeiter;
import org.example.kalkulationsprogramm.domain.ReklamationStatus;
import org.example.kalkulationsprogramm.domain.WareneingangHinweis;
import org.example.kalkulationsprogramm.domain.WareneingangKontrolle;
import org.example.kalkulationsprogramm.domain.WareneingangPosition;
import org.example.kalkulationsprogramm.service.reklamation.ReklamationErfassung;
import org.springframework.stereotype.Component;

/** Macht aus neu gemeldeten Mängeln einer Kontrolle eine Reklamation. Verschickt wird nichts, das macht das Büro. */
@Component
@RequiredArgsConstructor
class MangelReklamation {

    private static final DateTimeFormatter TAG = DateTimeFormatter.ofPattern("dd.MM.yyyy");

    private final ReklamationErfassung reklamationen;

    /**
     * In der Transaktion der Kontrolle.
     *
     * @param maengel nur die neuen, mindestens einer; was schon geklärt ist, bleibt bei der alten Reklamation
     * @param von     wer den Mangel gemeldet hat, am Handy oder später im Büro
     */
    void legeAn(WareneingangKontrolle kontrolle, List<WareneingangPosition> maengel, Mitarbeiter von) {
        LieferantDokument lieferschein = kontrolle.getLieferschein();
        kontrolle.reklamiere(reklamationen.legeAn(lieferschein.getLieferant(), lieferschein, von,
                beschreibung(kontrolle, maengel), ReklamationStatus.OFFEN), maengel);
    }

    /** Das Büro hat Mängel berichtigt; die offene Reklamation soll dasselbe sagen. */
    void schreibeNeu(WareneingangKontrolle kontrolle) {
        kontrolle.getReklamation().setBeschreibung(beschreibung(kontrolle, kontrolle.offeneMaengel()));
    }

    private static String beschreibung(WareneingangKontrolle kontrolle, List<WareneingangPosition> maengel) {
        LieferantGeschaeftsdokument daten = kontrolle.getLieferschein().getGeschaeftsdaten();
        String nummer = daten == null ? null : daten.getDokumentNummer();
        return "Mängel bei der Wareneingangskontrolle am " + TAG.format(kontrolle.getKontrolliertAm())
                + (nummer == null || nummer.isBlank() ? "" : ", Lieferschein " + nummer) + ":\n"
                + maengel.stream().map(MangelReklamation::zeile).collect(Collectors.joining("\n"));
    }

    private static String zeile(WareneingangPosition p) {
        StringBuilder zeile = new StringBuilder("- ").append(MengenText.einzeilig(p.getBezeichnung()));
        if (p.getArtikelnummer() != null) {
            zeile.append(" (Artikelnummer ").append(MengenText.einzeilig(p.getArtikelnummer())).append(')');
        }
        zeile.append(": ").append(p.getMangel().text()).append(". ").append(lautLieferschein(p));
        if (p.getAngekommen() != null) {
            zeile.append(", angekommen ").append(MengenText.menge(p.getAngekommen(), p.getEinheit()));
        }
        zeile.append('.');
        if (p.getBemerkung() != null) {
            zeile.append(' ').append(MengenText.einzeilig(p.getBemerkung()));
        }
        return zeile.toString();
    }

    private static String lautLieferschein(WareneingangPosition p) {
        if (p.getLautLieferschein() != null) {
            return "Laut Lieferschein " + MengenText.menge(p.getLautLieferschein(), p.getEinheit());
        }
        return p.getHinweis() == WareneingangHinweis.UNSICHER ? "Menge auf dem Lieferschein nicht lesbar"
                : "Steht nicht auf dem Lieferschein";
    }
}
