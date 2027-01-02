package org.example.kalkulationsprogramm.service.dokumentanalyse;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

import org.example.kalkulationsprogramm.domain.LieferantDokument;
import org.example.kalkulationsprogramm.domain.LieferantDokumentTyp;
import org.example.kalkulationsprogramm.domain.LieferantDokumentVerknuepfungSperre;
import org.example.kalkulationsprogramm.domain.LieferantGeschaeftsdokument;
import org.example.kalkulationsprogramm.domain.Lieferanten;
import org.example.kalkulationsprogramm.repository.LieferantDokumentRepository;
import org.example.kalkulationsprogramm.repository.LieferantDokumentVerknuepfungSperreRepository;
import org.example.kalkulationsprogramm.service.LieferantDokumentAbgleich;
import org.example.kalkulationsprogramm.service.fassung.FassungsVerknuepfung;
import org.example.kalkulationsprogramm.service.textbezug.BelegEingeordnet;
import org.example.kalkulationsprogramm.service.textbezug.LieferantNeuVerknuepft;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Hängt Belege eines Lieferanten zur Dokumentenkette zusammen: einen neuen Beleg oder nachträglich alle. */
@Slf4j
@Service
@RequiredArgsConstructor
public class BelegVerknuepfung {

    private final LieferantDokumentRepository dokumentRepository;
    private final LieferantDokumentAbgleich dokumentAbgleich;
    private final LieferantDokumentVerknuepfungSperreRepository sperreRepository;
    private final ApplicationEventPublisher eventPublisher;

    /**
     * Hängt die Vorgänger eines Dokuments an (Angebot ← AB ← Lieferschein ←
     * Rechnung ← Gutschrift). Entschieden wird im {@link LieferantDokumentAbgleich}.
     */
    public void automatischeVerknuepfung(LieferantDokument dokument, LieferantGeschaeftsdokument geschaeftsdaten) {
        if (dokument.getLieferant() == null) {
            log.warn("[Verknüpfung] Dokument {} hat keinen Lieferanten!", dokument.getId());
            return;
        }
        Long lieferantId = dokument.getLieferant().getId();
        // Alle Dokumente des Lieferanten, nicht nur die Vorgänger-Typen: Erst über alle
        // Belege zeigt sich, ob eine gemeinsame Nummer trennscharf ist (Kundennummer).
        automatischeVerknuepfung(dokument, geschaeftsdaten,
                dokumentRepository.findByLieferantIdOrderByUploadDatumDesc(lieferantId),
                speicherMitSperren(sperreRepository.findByLieferantId(lieferantId)));
    }

    /**
     * Neuer Merkmal-Speicher, der die von Hand gelösten Paare kennt – der
     * Abgleich verknüpft sie dann nicht wieder.
     */
    private LieferantDokumentAbgleich.Merkmalspeicher speicherMitSperren(
            Collection<LieferantDokumentVerknuepfungSperre> sperren) {
        LieferantDokumentAbgleich.Merkmalspeicher speicher = dokumentAbgleich.neuerSpeicher();
        if (sperren != null) {
            sperren.forEach(s -> speicher.sperre(s.getDokumentId(), s.getVerknuepftId()));
        }
        return speicher;
    }

    private LieferantDokumentAbgleich.Merkmalspeicher speicherFuerLieferant(LieferantDokument dokument) {
        Long lieferantId = dokument.getLieferant() != null ? dokument.getLieferant().getId() : null;
        return speicherMitSperren(lieferantId != null ? sperreRepository.findByLieferantId(lieferantId) : List.of());
    }

    private void automatischeVerknuepfung(LieferantDokument dokument, LieferantGeschaeftsdokument geschaeftsdaten,
            List<LieferantDokument> kandidaten, LieferantDokumentAbgleich.Merkmalspeicher speicher) {
        if (dokument.getLieferant() == null) {
            log.warn("[Verknüpfung] Dokument {} hat keinen Lieferanten!", dokument.getId());
            return;
        }
        // Geänderte Fassung mit gleicher Nummer: gehört auch ohne Angebot zur selben Bestellung
        FassungsVerknuepfung.suche(dokument, geschaeftsdaten, kandidaten, speicher::istGesperrt).aeltere()
                .ifPresent(dokument.getVerknuepfteDokumente()::add);
        if (LieferantDokumentAbgleich.vorgaengerTypen(dokument.getTyp()).isEmpty()) {
            log.debug("[Verknüpfung] Dokumenttyp {} hat keine Vorgängertypen definiert", dokument.getTyp());
            return;
        }

        var ergebnis = dokumentAbgleich.findeVorgaenger(dokument, geschaeftsdaten, kandidaten, speicher);
        dokument.getVerknuepfteDokumente().addAll(ergebnis.sicher());
        // Ein Hinweis-Treffer ergänzt nur eine Lücke: Steht schon ein Vorgänger dieses
        // Typs fest (z. B. von Hand gesetzt), bleibt die Zuordnung unverfälscht.
        LieferantDokument hinweis = ergebnis.hinweis();
        if (hinweis != null && !hatVorgaengerVomTyp(dokument, hinweis.getTyp())) {
            dokument.getVerknuepfteDokumente().add(hinweis);
        }
    }

    private static boolean hatVorgaengerVomTyp(LieferantDokument dokument, LieferantDokumentTyp typ) {
        return dokument.getVerknuepfteDokumente().stream().anyMatch(v -> v.getTyp() == typ);
    }

    /**
     * Verknüpft ein (neues oder neu analysiertes) Dokument in beide Richtungen:
     * mit seinen Vorgängern und mit vorhandenen Nachfolgern, die auf es warten.
     */
    public void performRelink(LieferantDokument dokument) {
        if (dokument.getLieferant() == null)
            return;
        List<LieferantDokument> alleDokumente = dokumentRepository.findByLieferantIdOrderByUploadDatumDesc(
                dokument.getLieferant().getId());
        performRelink(dokument, alleDokumente);
        eventPublisher.publishEvent(new BelegEingeordnet(dokument.getId())); // sucht im PDF-Text weiter
    }

    /**
     * Wie {@link #performRelink(LieferantDokument)}, mit bereits geladenen
     * Dokumenten desselben Lieferanten.
     */
    public void performRelink(LieferantDokument dokument, List<LieferantDokument> alleDokumente) {
        if (dokument.getLieferant() == null || dokument.getGeschaeftsdaten() == null) {
            return;
        }
        LieferantDokumentAbgleich.Merkmalspeicher speicher = speicherFuerLieferant(dokument);

        // 1. Vorgänger dieses Dokuments (z. B. Rechnung -> AB)
        automatischeVerknuepfung(dokument, dokument.getGeschaeftsdaten(), alleDokumente, speicher);

        // 2. Nachfolger, zu denen dieses Dokument als Vorgänger gehört. Typischer Fall:
        // Das Angebot kommt erst nach der Auftragsbestätigung ins Postfach. Alle
        // Dokumente als Kandidaten: Der Abgleich filtert die Typen selbst, braucht aber
        // alle Belege, um Kundennummern von Auftragsnummern zu unterscheiden.
        FassungsVerknuepfung.suche(dokument, dokument.getGeschaeftsdaten(), alleDokumente, speicher::istGesperrt)
                .neuere().ifPresent(neuere -> {
                    if (neuere.getVerknuepfteDokumente().add(dokument)) {
                        dokumentRepository.save(neuere);
                    }
                });
        LieferantDokumentTyp meinTyp = dokument.getTyp();
        for (LieferantDokument anderes : alleDokumente) {
            if (anderes == dokument || anderes.getGeschaeftsdaten() == null
                    || (anderes.getId() != null && anderes.getId().equals(dokument.getId()))
                    || !LieferantDokumentAbgleich.vorgaengerTypen(anderes.getTyp()).contains(meinTyp)
                    || anderes.getVerknuepfteDokumente().contains(dokument)) {
                continue;
            }
            var ergebnis = dokumentAbgleich.findeVorgaenger(
                    anderes, anderes.getGeschaeftsdaten(), alleDokumente, speicher);
            boolean passt = ergebnis.sicher().contains(dokument)
                    || (ergebnis.hinweis() == dokument && !hatVorgaengerVomTyp(anderes, meinTyp));
            if (passt) {
                anderes.getVerknuepfteDokumente().add(dokument);
                dokumentRepository.save(anderes);
                log.info("[Relink] Dokument {} -> {} nachträglich verknüpft", anderes.getId(), dokument.getId());
            }
        }
    }

    /**
     * Verknüpft alle Dokumente eines Lieferanten neu (bestehende Verknüpfungen
     * bleiben). Prüft nur die Vorgänger-Richtung: Weil jedes Dokument einmal an
     * der Reihe ist und der Nummernbezug beidseitig zählt, ist die Rückrichtung
     * aus {@link #performRelink(LieferantDokument, List)} hier überflüssig.
     *
     * @return Anzahl neu entstandener Verknüpfungen
     */
    public int verknuepfeDokumenteNeu(List<LieferantDokument> dokumente) {
        Set<Long> lieferanten = dokumente.stream()
                .filter(d -> d.getLieferant() != null && d.getLieferant().getId() != null)
                .map(d -> d.getLieferant().getId())
                .collect(Collectors.toSet());
        List<LieferantDokumentVerknuepfungSperre> sperren = new ArrayList<>();
        lieferanten.forEach(id -> sperren.addAll(sperreRepository.findByLieferantId(id)));
        return verknuepfeDokumenteNeu(dokumente, sperren);
    }

    /**
     * Wie {@link #verknuepfeDokumenteNeu(List)}, mit bereits geladenen Sperren.
     */
    int verknuepfeDokumenteNeu(List<LieferantDokument> dokumente,
            Collection<LieferantDokumentVerknuepfungSperre> sperren) {
        LieferantDokumentAbgleich.Merkmalspeicher speicher = speicherMitSperren(sperren);
        // In Kettenreihenfolge und je Typ vom ältesten zum neuesten: So hängen
        // Angebots-Fassungen schon aneinander, wenn die AB ihr Angebot sucht.
        List<LieferantDokument> reihenfolge = dokumente.stream()
                .sorted(Comparator
                        .comparing((LieferantDokument d) -> LieferantDokumentAbgleich.kettenRang(d.getTyp()))
                        .thenComparing(d -> d.getGeschaeftsdaten() != null ? d.getGeschaeftsdaten().getDokumentDatum() : null,
                                Comparator.nullsLast(Comparator.naturalOrder()))
                        .thenComparing(LieferantDokument::getId, Comparator.nullsLast(Comparator.naturalOrder())))
                .toList();
        int neu = 0;
        for (LieferantDokument dokument : reihenfolge) {
            if (dokument.getLieferant() == null || dokument.getGeschaeftsdaten() == null) {
                continue;
            }
            int vorher = dokument.getVerknuepfteDokumente().size();
            automatischeVerknuepfung(dokument, dokument.getGeschaeftsdaten(), dokumente, speicher);
            neu += dokument.getVerknuepfteDokumente().size() - vorher;
        }
        return neu;
    }

    /**
     * Backfill für alle Lieferanten: ergänzt fehlende Verknüpfungen in den
     * Dokumentenketten. Bestehende (auch von Hand gesetzte) Verknüpfungen bleiben
     * erhalten – es wird nur hinzugefügt, nie gelöscht. Danach sucht der Hintergrund je
     * Lieferant noch im PDF-Text der E-Rechnungen; das zählt hier nicht mit.
     *
     * @return Anzahl neu entstandener Verknüpfungen
     */
    @Transactional
    public int relinkAlleDokumente() {
        return relinkAlleDokumente(true);
    }

    /**
     * Wie {@link #relinkAlleDokumente()}, ohne die Suche im PDF-Text: für den Start, denn dort
     * übernimmt sie der {@code TextbezugNachlauf}.
     */
    @Transactional
    public int relinkAlleDokumenteOhneTextsuche() {
        return relinkAlleDokumente(false);
    }

    private int relinkAlleDokumente(boolean textsuche) {
        log.info("[Backfill] Ergänze Verknüpfungen für alle Lieferanten...");
        Map<Long, List<LieferantDokument>> jeLieferant = dokumentRepository.findAll().stream()
                .filter(d -> d.getLieferant() != null && d.getLieferant().getId() != null)
                .collect(Collectors.groupingBy(d -> d.getLieferant().getId()));
        // Sperren einmal für alle laden – es sind wenige, von Hand gelöste Paare.
        List<LieferantDokumentVerknuepfungSperre> sperren = sperreRepository.findAll();
        int neu = jeLieferant.values().stream().mapToInt(d -> verknuepfeDokumenteNeu(d, sperren)).sum();
        if (textsuche) {
            jeLieferant.keySet().forEach(id -> eventPublisher.publishEvent(new LieferantNeuVerknuepft(id)));
        }
        log.info("[Backfill] Fertig: {} neue Verknüpfungen bei {} Lieferanten.", neu, jeLieferant.size());
        return neu;
    }

    /**
     * Backfill für einen Lieferanten, siehe {@link #relinkAlleDokumente()}.
     *
     * @return Anzahl neu entstandener Verknüpfungen
     */
    @Transactional
    public int relinkDokumenteByLieferant(Long lieferantId) {
        int neu = verknuepfeDokumenteNeu(dokumentRepository.findByLieferantIdOrderByUploadDatumDesc(lieferantId));
        eventPublisher.publishEvent(new LieferantNeuVerknuepft(lieferantId));
        log.info("[Backfill] Lieferant {}: {} neue Verknüpfungen.", lieferantId, neu);
        return neu;
    }
}
