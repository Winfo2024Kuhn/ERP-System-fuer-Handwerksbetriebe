package org.example.kalkulationsprogramm.service.wareneingang;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.example.kalkulationsprogramm.config.FrontendUserPrincipal;
import org.example.kalkulationsprogramm.domain.LieferantReklamation;
import org.example.kalkulationsprogramm.domain.Mitarbeiter;
import org.example.kalkulationsprogramm.domain.WareneingangKontrolle;
import org.example.kalkulationsprogramm.domain.WareneingangVerlauf;
import org.example.kalkulationsprogramm.domain.WareneingangVerlaufArt;
import org.example.kalkulationsprogramm.dto.Seite;
import org.example.kalkulationsprogramm.dto.WareneingangBueroDto.Eintrag;
import org.example.kalkulationsprogramm.repository.WareneingangVerlaufRepository;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;

/** Schreibt und liest den Verlauf einer Kontrolle: wer hat wann was geändert. Es kommt nur dazu, nie etwas weg. */
@Component
@RequiredArgsConstructor
public class WareneingangVerlaufBuch {

    private static final String KONTROLLIERT = "Ware am Handy kontrolliert.";
    private static final String UNBEKANNT = "Unbekannt";
    private static final String AUTOMATISCH = "Automatisch";

    private final WareneingangVerlaufRepository verlauf;

    /** In der Transaktion der Änderung: Entweder steht beides in der Datenbank oder nichts. */
    void schreibe(WareneingangKontrolle kontrolle, Mitarbeiter von, WareneingangVerlaufArt art, String text) {
        schreibe(kontrolle, von, name(von), art, text);
    }

    /** @param von darf fehlen, dann steht der Name aus der Anmeldung da */
    void schreibe(WareneingangKontrolle kontrolle, Mitarbeiter von, Authentication anmeldung,
                  WareneingangVerlaufArt art, String text) {
        String name = von != null ? name(von) : FrontendUserPrincipal.anzeigenameAus(anmeldung);
        schreibe(kontrolle, von, name == null ? UNBEKANNT : name, art, text);
    }

    /** Zusammengeführt wird auf Knopfdruck, beim Korrigieren eines Belegs oder von selbst in der Nacht. */
    void schreibeUmzug(WareneingangKontrolle kontrolle, String text) {
        Authentication anmeldung = SecurityContextHolder.getContext().getAuthentication();
        String name = anmeldung instanceof AnonymousAuthenticationToken ? null
                : FrontendUserPrincipal.anzeigenameAus(anmeldung);
        schreibe(kontrolle, null, name == null ? AUTOMATISCH : name, WareneingangVerlaufArt.UMGEZOGEN, text);
    }

    private void schreibe(WareneingangKontrolle kontrolle, Mitarbeiter von, String name, WareneingangVerlaufArt art,
                          String text) {
        verlauf.save(new WareneingangVerlauf(kontrolle, LocalDateTime.now(), von, name, art, text));
    }

    /** Neueste zuerst. Die Kontrolle selbst ist nicht gespeichert und steht als allerletzter Eintrag da. */
    Seite<Eintrag> seite(WareneingangKontrolle kontrolle, Pageable seite) {
        Page<WareneingangVerlauf> gespeichert =
                verlauf.findByKontrolle_IdOrderByAmDescIdDesc(kontrolle.getId(), seite);
        long anzahl = gespeichert.getTotalElements();
        List<Eintrag> eintraege = new ArrayList<>(gespeichert.stream()
                .map(v -> new Eintrag(v.getId(), v.getAm(), v.getVonName(), v.getArt(), v.getText())).toList());
        if (seite.getOffset() <= anzahl && eintraege.size() < seite.getPageSize()) {
            eintraege.add(new Eintrag(0L, kontrolle.getKontrolliertAm(), name(kontrolle.getMitarbeiter()),
                    WareneingangVerlaufArt.KONTROLLIERT, KONTROLLIERT));
        }
        return new Seite<>(eintraege, anzahl + 1, seite.getPageNumber(), seite.getPageSize());
    }

    /** „Reklamation Nr. 12“: Eine Kontrolle kann nacheinander mehrere haben. */
    static String reklamation(LieferantReklamation r) {
        return "Reklamation Nr. " + r.getId();
    }

    static String name(Mitarbeiter m) {
        return m.getVorname() + " " + m.getNachname();
    }
}
