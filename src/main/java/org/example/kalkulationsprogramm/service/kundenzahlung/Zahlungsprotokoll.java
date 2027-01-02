package org.example.kalkulationsprogramm.service.kundenzahlung;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.Optional;

import org.example.kalkulationsprogramm.domain.AusgangsGeschaeftsDokument;
import org.example.kalkulationsprogramm.domain.AusgangsGeschaeftsDokumentAuditAktion;
import org.example.kalkulationsprogramm.domain.KundenabzugArt;
import org.example.kalkulationsprogramm.domain.KundenzahlungProtokoll;
import org.example.kalkulationsprogramm.domain.ProjektGeschaeftsdokument;
import org.example.kalkulationsprogramm.repository.AusgangsGeschaeftsDokumentRepository;
import org.example.kalkulationsprogramm.repository.KundenzahlungProtokollRepository;
import org.example.kalkulationsprogramm.service.AusgangsGeschaeftsDokumentAuditService;
import org.example.kalkulationsprogramm.util.Geldtext;
import org.springframework.stereotype.Component;

import lombok.RequiredArgsConstructor;

/**
 * Hält jede Zahlung, Änderung und Rücknahme fest: eigene Rechnungen in der GoBD-Hash-Kette, hochgeladene oder von
 * Hand erfasste in {@link KundenzahlungProtokoll}.
 */
@Component
@RequiredArgsConstructor
public class Zahlungsprotokoll {

    private static final DateTimeFormatter TAG = DateTimeFormatter.ofPattern("dd.MM.yyyy");

    private final AusgangsGeschaeftsDokumentRepository dokumente;
    private final AusgangsGeschaeftsDokumentAuditService audit;
    private final KundenzahlungProtokollRepository protokoll;

    /** Zahlung vor der Änderung, damit beide Stände im Protokoll stehen. */
    record Zahlung(LocalDate am, BigDecimal gezahlt, BigDecimal abzug, KundenabzugArt art) {

        static Zahlung von(ProjektGeschaeftsdokument posten) {
            return new Zahlung(posten.getBezahltAm(), posten.getGezahltBrutto(), posten.getAbzugBrutto(),
                    posten.getAbzugArt());
        }

        String text() {
            if (gezahlt == null) {
                return "bezahlt ohne Datum und Betrag";
            }
            String abzugText = abzug == null ? "" : ", " + (art == KundenabzugArt.SKONTO ? "Skonto " : "Nachlass ")
                    + Geldtext.euro(abzug);
            return Geldtext.euro(gezahlt) + " am " + TAG.format(am) + abzugText;
        }
    }

    void erfasst(ProjektGeschaeftsdokument posten, Zahlungsbearbeiter wer, String anlass) {
        schreibe(posten, AusgangsGeschaeftsDokumentAuditAktion.ZAHLUNG_ERFASST,
                anlass + ": " + Zahlung.von(posten).text(), wer);
    }

    void geaendert(ProjektGeschaeftsdokument posten, Zahlung vorher, Zahlungsbearbeiter wer, String anlass) {
        schreibe(posten, AusgangsGeschaeftsDokumentAuditAktion.ZAHLUNG_GEAENDERT,
                anlass + ": vorher " + vorher.text() + "; jetzt " + Zahlung.von(posten).text(), wer);
    }

    void zurueckgenommen(ProjektGeschaeftsdokument posten, Zahlung vorher, Zahlungsbearbeiter wer, String anlass) {
        schreibe(posten, AusgangsGeschaeftsDokumentAuditAktion.ZAHLUNG_ZURUECK,
                anlass + ": vorher " + vorher.text(), wer);
    }

    private void schreibe(ProjektGeschaeftsdokument posten, AusgangsGeschaeftsDokumentAuditAktion aktion, String grund,
            Zahlungsbearbeiter wer) {
        Optional<AusgangsGeschaeftsDokument> eigenes = dokumente.findByDokumentNummer(posten.getDokumentid());
        if (eigenes.isPresent()) {
            audit.protokolliereZahlung(eigenes.get(), aktion, wer.profil(), grund, wer.ipAdresse());
        } else {
            protokoll.save(new KundenzahlungProtokoll(posten, aktion, grund,
                    wer.profil() == null ? null : wer.profil().getId(), wer.ipAdresse()));
        }
    }
}
