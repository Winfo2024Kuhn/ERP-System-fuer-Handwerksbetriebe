package org.example.kalkulationsprogramm.service.lieferantduplikat;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

import org.example.kalkulationsprogramm.domain.AusgelesenePosition;
import org.example.kalkulationsprogramm.domain.LieferantDokument;
import org.example.kalkulationsprogramm.domain.LieferantGeschaeftsdokument;
import org.example.kalkulationsprogramm.dto.lieferantduplikat.NummernDoppelErgebnisDto;
import org.example.kalkulationsprogramm.dto.lieferantduplikat.NummernDoppelGruppeDto;
import org.example.kalkulationsprogramm.dto.lieferantduplikat.NummernDoppelVorschauDto;
import org.example.kalkulationsprogramm.repository.LieferantDokumentRepository;
import org.example.kalkulationsprogramm.repository.LieferantGeschaeftsdokumentRepository;
import org.example.kalkulationsprogramm.service.fassung.Fassungen;
import org.example.kalkulationsprogramm.service.fassung.FassungsVergleich;
import org.example.kalkulationsprogramm.service.fassung.NummernPruefung;
import org.example.kalkulationsprogramm.service.lieferantduplikat.DoppelZusammenfuehrung.Entscheidung;
import org.example.kalkulationsprogramm.service.offeneposten.FreigegebeneRechnungSperre;
import org.springframework.dao.PessimisticLockingFailureException;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * Doppelte Lieferantenbelege mit gleicher Nummer (gleicher Lieferant, gleiche Dokumentart): ansehen
 * und löschen. Vorschau und Löschen treffen beide ihre Entscheidung in {@link #gruppen}, bevor sich
 * etwas ändert. Deshalb wird genau das gelöscht, was die Vorschau zeigt, solange sich dazwischen an den
 * Belegen nichts ändert.
 *
 * <p>Welcher Beleg bleibt und was er übernimmt, regelt {@link DoppelZusammenfuehrung}. Dazu kommt hier
 * die {@link FreigegebeneRechnungSperre}: Wer nicht genehmigen darf, löscht keinen freigegebenen Beleg. Geänderte
 * Angebote und Auftragsbestätigungen mit gleicher Nummer sind Fassungen und keine Doppel ({@link FassungsVergleich}).
 *
 * <p>Ohne Seiten: Ein Admin prüft alle Doppel auf einmal, und das Löschen braucht ohnehin alle.
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class NummernDoppelBereinigung {

    /**
     * Grund, wenn ein freigegebener Beleg gelöscht würde und das Recht fehlt. Nur zweites Netz: Freigegeben
     * zählt schon als von Hand gepflegt, der Beleg bleibt also. Erst wenn sich eine der beiden Regeln
     * ändert, greift dieser Grund.
     */
    public static final String GRUND_FREIGEGEBEN = "Ein Beleg dieser Gruppe ist schon freigegeben. Löschen dürfen ihn"
            + " nur Mitarbeiter, die Rechnungen genehmigen dürfen.";

    /** 409, wenn ein Beleg zu lange von jemand anderem gesperrt ist. */
    public static final String GERADE_IN_BEARBEITUNG = "Einer der doppelten Belege wird gerade bearbeitet, bitte"
            + " gleich noch einmal versuchen. Es wurde nichts gelöscht.";

    private static final String KEINE = "Keine Duplikate gefunden";

    private final LieferantGeschaeftsdokumentRepository geschaeftsdokumentRepository;
    private final LieferantDokumentRepository dokumentRepository;
    private final DoppelZusammenfuehrung zusammenfuehrung;
    private final FreigegebeneRechnungSperre freigabeSperre;
    private final NummernPruefung nummernPruefung;

    private record Schluessel(Long lieferantId, String typ, String dokumentNummer) {
    }

    private record Gruppe(NummernDoppelGruppeDto dto, Entscheidung entscheidung) {
    }

    /** Zeigt je Gruppe, was {@link #loesche} mit ihr tun würde. Ändert nichts. */
    @Transactional(readOnly = true)
    public NummernDoppelVorschauDto vorschau(Authentication authentication) {
        List<NummernDoppelGruppeDto> gruppen = gruppen(geschaeftsdokumentRepository.findAllDuplicates(), authentication)
                .stream().map(Gruppe::dto).toList();
        int zuLoeschen = gruppen.stream().mapToInt(gruppe -> gruppe.loescheIds().size()).sum();
        int vonHand = (int) gruppen.stream().filter(NummernDoppelGruppeDto::vonHandPruefen).count();
        String meldung = gruppen.isEmpty() ? KEINE
                : anzahl(zuLoeschen, "Duplikat", "Duplikate") + " in " + anzahl(gruppen.size() - vonHand, "Gruppe",
                        "Gruppen") + " gefunden" + hinweisVonHand(vonHand);
        return new NummernDoppelVorschauDto(meldung, zuLoeschen, vonHand, gruppen);
    }

    /**
     * Löscht die Doppel aller Gruppen, die nicht von Hand zu prüfen sind. Alles oder nichts: Lässt sich
     * ein Beleg nicht löschen, rollt die Ausnahme (409) die ganze Transaktion zurück, auch das Löschen
     * der Dateien. Speichert gerade jemand einen der Belege, wartet der Lauf darauf und entscheidet nach
     * dem neuen Stand; dauert es zu lange, kommt ebenfalls 409.
     */
    @Transactional
    public NummernDoppelErgebnisDto loesche(Authentication authentication) {
        List<Gruppe> gruppen = gruppen(gesperrteDoppel(), authentication);
        int geloescht = 0;
        for (Gruppe gruppe : gruppen) {
            if (!gruppe.entscheidung().vonHandPruefen()) {
                geloescht += fuehreZusammen(gruppe.entscheidung());
            }
        }
        List<NummernDoppelGruppeDto> vonHand = gruppen.stream().map(Gruppe::dto)
                .filter(NummernDoppelGruppeDto::vonHandPruefen).toList();
        // Auch die Änderungen an den bleibenden Belegen schreiben, bevor das Log „gelöscht“ meldet
        dokumentRepository.flush();
        // Nur IDs: Nummern und Namen gehören nicht ins Log (DSGVO)
        gruppen.stream().map(Gruppe::dto).filter(gruppe -> !gruppe.vonHandPruefen()).forEach(gruppe -> log.info(
                "Duplikat-Bereinigung: Beleg {} bleibt, gelöscht: {}", gruppe.behalteId(), gruppe.loescheIds()));
        log.info("Duplikat-Bereinigung: {} Belege gelöscht, {} Gruppen von Hand zu prüfen", geloescht,
                vonHand.size());
        String meldung = gruppen.isEmpty() ? KEINE
                : anzahl(geloescht, "Duplikat", "Duplikate") + " gelöscht" + hinweisVonHand(vonHand.size());
        return new NummernDoppelErgebnisDto(meldung, geloescht, vonHand.size(), gruppen.size() - vonHand.size(),
                vonHand);
    }

    private int fuehreZusammen(Entscheidung entscheidung) {
        try {
            return zusammenfuehrung.fuehreZusammen(entscheidung, DoppelZusammenfuehrung.Art.GLEICHE_NUMMER);
        } catch (DoppelZusammenfuehrung.NichtLoeschbar e) {
            // Nur ID und Fehlerart: Meldungen können Nummern und Namen tragen (DSGVO)
            log.error("Duplikat-Bereinigung abgebrochen, nichts gelöscht. Dokument {}: {}", e.dokumentId(),
                    e.getCause().getClass().getSimpleName());
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Dokument " + e.dokumentId()
                    + " lässt sich nicht löschen, weil noch andere Daten daran hängen oder beim Übernehmen etwas"
                    + " schiefging. Es wurde nichts gelöscht.");
        }
    }

    /**
     * Sperrt alle Doppel und sucht danach noch einmal: Während des Wartens kann eine Nummer berichtigt
     * worden sein. Erst suchen, dann sperren, dann laden, sonst gälte der Stand vor der Sperre.
     */
    private List<Object[]> gesperrteDoppel() {
        List<Long> ids = geschaeftsdokumentRepository.findAllDuplicates().stream()
                .map(NummernDoppelBereinigung::id).toList();
        if (ids.isEmpty()) {
            return List.of();
        }
        try {
            Set<Long> gesperrt = geschaeftsdokumentRepository.sperreZumBereinigen(ids).stream()
                    .map(LieferantGeschaeftsdokument::getId).collect(Collectors.toSet());
            return geschaeftsdokumentRepository.findAllDuplicates().stream()
                    .filter(zeile -> gesperrt.contains(id(zeile))).toList();
        } catch (PessimisticLockingFailureException e) {
            log.warn("Duplikat-Bereinigung abgebrochen, nichts gelöscht. Belege gerade in Bearbeitung: {}",
                    e.getClass().getSimpleName());
            throw new ResponseStatusException(HttpStatus.CONFLICT, GERADE_IN_BEARBEITUNG);
        }
    }

    /** Alle Gruppen samt Entscheidung; Belege einer Gruppe aufsteigend nach ID. */
    private List<Gruppe> gruppen(List<Object[]> doppel, Authentication authentication) {
        Map<Schluessel, List<Object[]>> zeilenJeGruppe = new LinkedHashMap<>();
        for (Object[] zeile : doppel) {
            zeilenJeGruppe.computeIfAbsent(new Schluessel(((Number) zeile[2]).longValue(), (String) zeile[4],
                    (String) zeile[1]), k -> new ArrayList<>()).add(zeile);
        }
        if (zeilenJeGruppe.isEmpty()) {
            return List.of();
        }
        Map<Long, LieferantDokument> dokumente = dokumentRepository.findMitGeschaeftsdatenByIdIn(
                zeilenJeGruppe.values().stream().flatMap(List::stream).map(NummernDoppelBereinigung::id).toList())
                .stream().collect(Collectors.toMap(LieferantDokument::getId, Function.identity()));

        Map<Long, List<AusgelesenePosition>> artikel = nummernPruefung.positionen(dokumente.values().stream()
                .filter(d -> Fassungen.moeglich(d.getTyp())).map(LieferantDokument::getId).toList());
        List<Gruppe> gruppen = new ArrayList<>();
        zeilenJeGruppe.forEach((schluessel, zeilen) -> {
            List<LieferantDokument> gleicheNummer = zeilen.stream().map(zeile -> dokumente.get(id(zeile)))
                    .filter(Objects::nonNull).toList();
            for (List<LieferantDokument> belege : jeFassung(gleicheNummer, artikel)) {
                // Inzwischen anderswo gelöscht oder einzige Fassung: kein Doppel
                if (belege.size() > 1) {
                    Entscheidung entscheidung = entscheide(belege, authentication);
                    gruppen.add(new Gruppe(dto(schluessel, (String) zeilen.get(0)[3], belege, entscheidung),
                            entscheidung));
                }
            }
        });
        return gruppen;
    }

    /**
     * Teilt gleiche Nummern nach echten Fassungen: Ein geändertes Angebot und eine geänderte Auftragsbestätigung sind
     * kein Doppel und werden nie gelöscht. Bei allen anderen Arten bleibt es bei einer Gruppe.
     */
    private static List<List<LieferantDokument>> jeFassung(List<LieferantDokument> gleicheNummer,
            Map<Long, List<AusgelesenePosition>> artikel) {
        List<List<LieferantDokument>> fassungen = new ArrayList<>();
        for (LieferantDokument d : gleicheNummer) {
            var stand = FassungsVergleich.Stand.von(d, artikel.get(d.getId()));
            fassungen.stream()
                    .filter(f -> f.stream().noneMatch(anderes -> FassungsVergleich.istAndereFassung(stand,
                            FassungsVergleich.Stand.von(anderes, artikel.get(anderes.getId())))))
                    .findFirst().orElseGet(() -> {
                        fassungen.add(new ArrayList<>());
                        return fassungen.getLast();
                    }).add(d);
        }
        return fassungen;
    }

    private Entscheidung entscheide(List<LieferantDokument> belege, Authentication authentication) {
        Entscheidung entscheidung = zusammenfuehrung.entscheide(belege);
        boolean gesperrt = entscheidung.loeschen().stream()
                .anyMatch(doppel -> freigabeSperre.istGesperrt(doppel, null, authentication));
        return gesperrt ? Entscheidung.vonHand(GRUND_FREIGEGEBEN) : entscheidung;
    }

    private static NummernDoppelGruppeDto dto(Schluessel schluessel, String lieferantName,
            List<LieferantDokument> belege, Entscheidung entscheidung) {
        return new NummernDoppelGruppeDto(schluessel.dokumentNummer(), schluessel.typ(), lieferantName,
                entscheidung.vonHandPruefen() ? null : entscheidung.behalten().getId(),
                ids(entscheidung.loeschen()), belege.size(), ids(belege), entscheidung.vonHandPruefen(),
                entscheidung.grund());
    }

    private static List<Long> ids(List<LieferantDokument> belege) {
        return belege.stream().map(LieferantDokument::getId).toList();
    }

    private static Long id(Object[] zeile) {
        return ((Number) zeile[0]).longValue();
    }

    private static String hinweisVonHand(int gruppen) {
        return gruppen == 0 ? "" : ", " + anzahl(gruppen, "Gruppe", "Gruppen") + " bitte von Hand prüfen";
    }

    private static String anzahl(int anzahl, String einzahl, String mehrzahl) {
        return anzahl + " " + (anzahl == 1 ? einzahl : mehrzahl);
    }
}
