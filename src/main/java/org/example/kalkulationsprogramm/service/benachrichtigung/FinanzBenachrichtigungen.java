package org.example.kalkulationsprogramm.service.benachrichtigung;

import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.Comparator;
import java.util.List;

import org.example.kalkulationsprogramm.domain.LieferantGeschaeftsdokument;
import org.example.kalkulationsprogramm.domain.ProjektGeschaeftsdokument;
import org.example.kalkulationsprogramm.dto.Benachrichtigung.BenachrichtigungEintragDto;
import org.example.kalkulationsprogramm.repository.LieferantGeschaeftsdokumentRepository;
import org.example.kalkulationsprogramm.repository.ProjektDokumentRepository;
import org.springframework.stereotype.Component;

import lombok.RequiredArgsConstructor;

/**
 * Die Geld-Quellen der Glocke: Eingangsrechnungen bald fällig, Ausgangsrechnungen überfällig und
 * neue Lieferantenrechnungen. Jede Quelle lädt ihre Rechnungen mit einer Abfrage und filtert dann
 * im Speicher (offene Posten sind überschaubar). Läuft in der Transaktion, die
 * {@link BenachrichtigungService} je Quelle öffnet.
 */
@Component
@RequiredArgsConstructor
public class FinanzBenachrichtigungen {

    private static final int ANZEIGE_LIMIT = 3;

    private final LieferantGeschaeftsdokumentRepository lieferantGeschaeftsdokumentRepository;
    private final ProjektDokumentRepository projektDokumentRepository;

    /** Eingangsrechnungen bald fällig (≤ 3 Tage). */
    BenachrichtigungService.Quelle<?> eingangsrechnungenFaellig(LocalDate heute) {
        LocalDate dreiTageVoraus = heute.plusDays(3);
        List<LieferantGeschaeftsdokument> baldFaellig = lieferantGeschaeftsdokumentRepository
                .findAllOffeneEingangsrechnungen().stream()
                .filter(gd -> gd.getZahlungsziel() != null)
                .filter(gd -> !gd.getZahlungsziel().isAfter(dreiTageVoraus))
                .toList();
        return BenachrichtigungService.Quelle.von("EINGANG_FAELLIG", "Eingangsrechnungen bald fällig",
                "AlertTriangle", "/offeneposten?tab=eingang", baldFaellig,
                gd -> "EINGANG_FAELLIG:" + gd.getId(),
                gd -> {
                    long tage = ChronoUnit.DAYS.between(heute, gd.getZahlungsziel());
                    String fristText = tage < 0 ? "Überfällig seit " + Math.abs(tage) + " Tagen"
                            : tage == 0 ? "Heute fällig" : "In " + tage + " Tagen fällig";
                    return new BenachrichtigungEintragDto("EINGANG_FAELLIG:" + gd.getId(), "EINGANG_FAELLIG",
                            gd.getDokumentNummer() != null ? gd.getDokumentNummer() : "Rechnung",
                            lieferantName(gd) + " – " + fristText, gd.getZahlungsziel().toString(),
                            "/offeneposten?tab=eingang&dokumentId=" + gd.getId());
                }, ANZEIGE_LIMIT);
    }

    /** Ausgangsrechnungen überfällig (nur Rechnungen, keine Mahnungen). */
    BenachrichtigungService.Quelle<?> ausgangsrechnungenUeberfaellig(LocalDate heute) {
        List<ProjektGeschaeftsdokument> ueberfaellig = projektDokumentRepository.findOffeneGeschaeftsdokumente()
                .stream()
                .filter(g -> g.getFaelligkeitsdatum() != null)
                .filter(g -> g.getFaelligkeitsdatum().isBefore(heute))
                .filter(g -> g.getMahnstufe() == null)
                .sorted(Comparator.comparing(ProjektGeschaeftsdokument::getFaelligkeitsdatum))
                .toList();
        return BenachrichtigungService.Quelle.von("AUSGANG_UEBERFAELLIG", "Ausgangsrechnungen überfällig",
                "AlertTriangle", "/offeneposten?tab=ausgang", ueberfaellig,
                g -> "AUSGANG_UEBERFAELLIG:" + g.getId(),
                g -> {
                    long tageUeber = ChronoUnit.DAYS.between(g.getFaelligkeitsdatum(), heute);
                    return new BenachrichtigungEintragDto("AUSGANG_UEBERFAELLIG:" + g.getId(), "AUSGANG_UEBERFAELLIG",
                            g.getDokumentid() + " überfällig", kundenName(g) + " – seit " + tageUeber + " Tagen",
                            g.getFaelligkeitsdatum().toString(), "/offeneposten?tab=ausgang&dokumentId=" + g.getId());
                }, ANZEIGE_LIMIT);
    }

    /** Neue Lieferantenrechnungen (letzte 7 Tage), jüngste zuerst. */
    BenachrichtigungService.Quelle<?> neueLieferantenrechnungen(LocalDate heute) {
        LocalDate siebenTage = heute.minusDays(7);
        List<LieferantGeschaeftsdokument> neue = lieferantGeschaeftsdokumentRepository
                .findAllOffeneEingangsrechnungen().stream()
                .filter(gd -> gd.getDokumentDatum() != null && gd.getDokumentDatum().isAfter(siebenTage))
                .sorted(Comparator.comparing(LieferantGeschaeftsdokument::getDokumentDatum,
                        Comparator.nullsLast(Comparator.reverseOrder())))
                .toList();
        return BenachrichtigungService.Quelle.von("RECHNUNGEN", "Neue Lieferantenrechnungen", "Truck",
                "/offeneposten?tab=eingang", neue,
                gd -> "RECHNUNG:" + gd.getId(),
                gd -> new BenachrichtigungEintragDto("RECHNUNG:" + gd.getId(), "RECHNUNG",
                        gd.getDokumentNummer() != null ? gd.getDokumentNummer() : "Rechnung",
                        lieferantName(gd), gd.getDokumentDatum() != null ? gd.getDokumentDatum().toString() : "",
                        "/offeneposten?tab=eingang&dokumentId=" + gd.getId()),
                ANZEIGE_LIMIT);
    }

    private static String kundenName(ProjektGeschaeftsdokument g) {
        try {
            if (g.getProjekt() != null && g.getProjekt().getKunde() != null) {
                return g.getProjekt().getKunde();
            }
        } catch (RuntimeException e) {
            /* lazy loading */
        }
        return "";
    }

    private static String lieferantName(LieferantGeschaeftsdokument gd) {
        try {
            if (gd.getDokument() != null && gd.getDokument().getLieferant() != null) {
                return gd.getDokument().getLieferant().getLieferantenname();
            }
        } catch (RuntimeException e) {
            /* lazy loading */
        }
        return "";
    }
}
