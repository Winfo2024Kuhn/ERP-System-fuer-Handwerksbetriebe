package org.example.kalkulationsprogramm.service.wareneingang;

import java.math.BigDecimal;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Optional;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.example.kalkulationsprogramm.domain.LieferantDokument;
import org.example.kalkulationsprogramm.domain.LieferantGeschaeftsdokument;
import org.example.kalkulationsprogramm.domain.LieferantReklamation;
import org.example.kalkulationsprogramm.domain.ReklamationStatus;
import org.example.kalkulationsprogramm.domain.WareneingangHinweis;
import org.example.kalkulationsprogramm.domain.WareneingangKontrolle;
import org.example.kalkulationsprogramm.domain.WareneingangPosition;
import org.example.kalkulationsprogramm.service.reklamation.ReklamationErfassung;
import org.springframework.stereotype.Component;

/** Macht aus den Mängeln einer Kontrolle genau eine Reklamation. Verschickt wird nichts, das macht das Büro. */
@Component
@RequiredArgsConstructor
class MangelReklamation {

    private static final DateTimeFormatter TAG = DateTimeFormatter.ofPattern("dd.MM.yyyy");

    private final ReklamationErfassung reklamationen;

    /** In der Transaktion der Kontrolle; leer, wenn alles passt. */
    Optional<LieferantReklamation> legeAn(WareneingangKontrolle kontrolle) {
        List<WareneingangPosition> maengel = kontrolle.getPositionen().stream().filter(p -> p.getMangel() != null)
                .toList();
        if (maengel.isEmpty()) {
            return Optional.empty();
        }
        LieferantDokument lieferschein = kontrolle.getLieferschein();
        return Optional.of(reklamationen.legeAn(lieferschein.getLieferant(), lieferschein, kontrolle.getMitarbeiter(),
                beschreibung(kontrolle, maengel), ReklamationStatus.OFFEN));
    }

    private static String beschreibung(WareneingangKontrolle kontrolle, List<WareneingangPosition> maengel) {
        LieferantGeschaeftsdokument daten = kontrolle.getLieferschein().getGeschaeftsdaten();
        String nummer = daten == null ? null : daten.getDokumentNummer();
        return "Mängel bei der Wareneingangskontrolle am " + TAG.format(kontrolle.getKontrolliertAm())
                + (nummer == null || nummer.isBlank() ? "" : ", Lieferschein " + nummer) + ":\n"
                + maengel.stream().map(MangelReklamation::zeile).collect(Collectors.joining("\n"));
    }

    private static String zeile(WareneingangPosition p) {
        StringBuilder zeile = new StringBuilder("- ").append(einzeilig(p.getBezeichnung()));
        if (p.getArtikelnummer() != null) {
            zeile.append(" (Artikelnummer ").append(einzeilig(p.getArtikelnummer())).append(')');
        }
        zeile.append(": ").append(p.getMangel().text()).append(". ").append(lautLieferschein(p));
        if (p.getAngekommen() != null) {
            zeile.append(", angekommen ").append(menge(p.getAngekommen(), p));
        }
        zeile.append('.');
        if (p.getBemerkung() != null) {
            zeile.append(' ').append(einzeilig(p.getBemerkung()));
        }
        return zeile.toString();
    }

    private static String lautLieferschein(WareneingangPosition p) {
        if (p.getLautLieferschein() != null) {
            return "Laut Lieferschein " + menge(p.getLautLieferschein(), p);
        }
        return p.getHinweis() == WareneingangHinweis.UNSICHER ? "Menge auf dem Lieferschein nicht lesbar"
                : "Steht nicht auf dem Lieferschein";
    }

    private static String menge(BigDecimal menge, WareneingangPosition p) {
        String zahl = menge.stripTrailingZeros().toPlainString().replace('.', ',');
        return p.getEinheit() == null ? zahl : zahl + " " + einzeilig(p.getEinheit());
    }

    private static String einzeilig(String text) {
        return text.strip().replaceAll("\\s++", " ");
    }
}
