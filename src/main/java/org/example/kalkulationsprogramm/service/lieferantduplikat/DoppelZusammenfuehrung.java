package org.example.kalkulationsprogramm.service.lieferantduplikat;

import java.util.Comparator;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import org.example.kalkulationsprogramm.domain.LieferantDokument;
import org.example.kalkulationsprogramm.domain.LieferantDokumentTyp;
import org.example.kalkulationsprogramm.domain.LieferantDokumentVerknuepfungSperre;
import org.example.kalkulationsprogramm.domain.LieferantGeschaeftsdokument;
import org.example.kalkulationsprogramm.repository.EmailAttachmentRepository;
import org.example.kalkulationsprogramm.repository.LieferantDokumentRepository;
import org.example.kalkulationsprogramm.repository.LieferantDokumentVerknuepfungSperreRepository;
import org.example.kalkulationsprogramm.repository.LieferantReklamationRepository;
import org.example.kalkulationsprogramm.repository.ZeugnisAufteilungRepository;
import org.example.kalkulationsprogramm.repository.ZeugnisZeileRepository;
import org.example.kalkulationsprogramm.service.erechnung.ERechnungBelegDateien;
import org.example.kalkulationsprogramm.service.textbezug.BelegEingeordnet;
import org.example.kalkulationsprogramm.service.fassung.ErsetzungUmzug;
import org.example.kalkulationsprogramm.service.wareneingang.WareneingangSchutz;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import lombok.RequiredArgsConstructor;

/**
 * Die eine Stelle, die über doppelte Lieferantenbelege entscheidet: welcher Beleg einer Gruppe bleibt
 * ({@link #entscheide}) und was er von den anderen übernimmt, bevor sie gelöscht werden
 * ({@link #fuehreZusammen}). Genutzt vom Aufräumlauf beim Start ({@code LieferantDokumentDuplikatService})
 * und beim Löschen von Belegen mit gleicher Nummer ({@link NummernDoppelBereinigung}).
 *
 * <p>Von Hand Gepflegtes geht nicht verloren: Ist genau ein Beleg von Hand geprüft
 * ({@code LieferantGeschaeftsdokument.istVonHandGeprueft()}), bezahlt, freigegeben, als Lagerbestellung markiert,
 * zugeordnet, reklamiert, aus einem Scan entstanden oder als Werkstoffzeugnis von Hand aufgeteilt oder zugeordnet,
 * bleibt dieser. Sind es mehrere, bleibt die ganze Gruppe unangetastet und jemand muss sie von Hand prüfen. Von Hand zu einem Zeugnis gewählte Positionen zeigen danach auf den bleibenden Beleg. Eine
 * Wareneingangskontrolle vom Handy zieht zum bleibenden Lieferschein um; sind mehrere kontrolliert, gilt
 * dasselbe wie bei mehreren gepflegten.
 */
@Service
@RequiredArgsConstructor
public class DoppelZusammenfuehrung {

    /** Grund, wenn mehrere Belege einer Gruppe von Hand gepflegt sind. */
    public static final String GRUND_MEHRERE_GEPFLEGT = "Mehrere Belege dieser Gruppe sind schon bearbeitet, zum"
            + " Beispiel bezahlt, freigegeben oder einem Projekt zugeordnet. Bitte selbst prüfen, welcher bleiben"
            + " soll.";

    private final LieferantDokumentRepository dokumentRepository;
    private final EmailAttachmentRepository attachmentRepository;
    private final LieferantReklamationRepository reklamationRepository;
    private final LieferantDokumentVerknuepfungSperreRepository sperreRepository;
    private final ERechnungBelegDateien belegDateien;
    private final WareneingangSchutz wareneingang;
    private final ErsetzungUmzug ersetzungUmzug;
    private final ZeugnisAufteilungRepository zeugnisse;
    private final ZeugnisZeileRepository zeugnisZeilen;
    private final ApplicationEventPublisher eventPublisher;

    /** Woran die Belege als Doppel erkannt wurden. Davon hängt ab, welche Dateien übergehen. */
    public enum Art {
        /** Gleiche Datei oder gleicher Inhalt ist nachgewiesen. */
        GLEICHES_PAPIER,
        /** Nur die Nummer ist gleich, jeder Beleg hat seine eigene Datei. */
        GLEICHE_NUMMER
    }

    /**
     * Was mit einer Gruppe geschieht.
     *
     * @param behalten {@code null}, wenn die Gruppe stehen bleibt
     * @param loeschen leer, wenn die Gruppe stehen bleibt
     * @param grund    warum sie stehen bleibt (Satz für die Nutzer), sonst {@code null}
     */
    public record Entscheidung(LieferantDokument behalten, List<LieferantDokument> loeschen, String grund) {

        static Entscheidung vonHand(String grund) {
            return new Entscheidung(null, List.of(), grund);
        }

        public boolean vonHandPruefen() {
            return behalten == null;
        }
    }

    /** Ein Doppel ließ sich nicht löschen; die Transaktion muss zurückgerollt werden. */
    public static class NichtLoeschbar extends RuntimeException {

        private final Long dokumentId;

        NichtLoeschbar(Long dokumentId, RuntimeException ursache) {
            super("Dokument " + dokumentId + " nicht gelöscht", ursache);
            this.dokumentId = dokumentId;
        }

        public Long dokumentId() {
            return dokumentId;
        }
    }

    /** Entscheidet für die Belege einer Gruppe (mindestens zwei, ein Lieferant). Ändert nichts. */
    public Entscheidung entscheide(List<LieferantDokument> dokumente) {
        List<LieferantDokument> vonHandGepflegt = dokumente.stream().filter(this::istVonHandGepflegt).toList();
        if (vonHandGepflegt.size() > 1) {
            return Entscheidung.vonHand(GRUND_MEHRERE_GEPFLEGT);
        }
        LieferantDokument behalten = vonHandGepflegt.isEmpty() ? waehleBehalten(dokumente) : vonHandGepflegt.get(0);
        if (kontrollenPassenNicht(dokumente, behalten)) {
            return Entscheidung.vonHand(GRUND_MEHRERE_GEPFLEGT);
        }
        return new Entscheidung(behalten, dokumente.stream().filter(d -> d != behalten).toList(), null);
    }

    /** Mehrere Kontrollen, oder die einzige könnte nicht umziehen, weil der bleibende Beleg kein Lieferschein ist. */
    private boolean kontrollenPassenNicht(List<LieferantDokument> dokumente, LieferantDokument behalten) {
        Set<Long> kontrolliert = wareneingang.kontrollierte(dokumente.stream().map(LieferantDokument::getId).toList());
        return kontrolliert.size() > 1 || !kontrolliert.isEmpty() && !kontrolliert.contains(behalten.getId())
                && behalten.getTyp() != LieferantDokumentTyp.LIEFERSCHEIN;
    }

    /**
     * Überträgt Sperren, Verknüpfungen, Wareneingangskontrolle, Ersetzungen, Zeugnis-Zuordnungen, Mail-Anhänge und
     * Dateien der Doppel auf den bleibenden Beleg und löscht sie. In der Transaktion, in der die Belege geladen wurden.
     *
     * @return Anzahl gelöschter Belege
     * @throws NichtLoeschbar wenn ein Doppel scheitert; der Aufrufer rollt dann alles zurück
     */
    @Transactional(propagation = Propagation.MANDATORY)
    public int fuehreZusammen(Entscheidung entscheidung, Art art) {
        LieferantDokument behalten = entscheidung.behalten();
        Set<Long> gruppenIds = Stream.concat(Stream.of(behalten), entscheidung.loeschen().stream())
                .map(LieferantDokument::getId).collect(Collectors.toSet());
        Set<Long> gesperrtMitBehalten = sperrPartner(behalten.getId());
        String anzeigeVorher = behalten.getEffektiverGespeicherterDateiname();
        boolean lesefassungVorher = behalten.isLesefassung();
        for (LieferantDokument duplikat : entscheidung.loeschen()) {
            try {
                uebernimmSperren(duplikat, behalten, gruppenIds, gesperrtMitBehalten);
                uebernimmVerknuepfungen(duplikat, behalten, gruppenIds, gesperrtMitBehalten);
                uebernimmMailAnhaenge(duplikat, behalten);
                uebernimmDateien(duplikat, behalten, art);
                wareneingang.zieheUm(duplikat, behalten);
                ersetzungUmzug.zieheUm(duplikat.getId(), behalten.getId());
                zeugnisZeilen.haengeUm(duplikat.getId(), behalten.getId());
                loesche(duplikat);
            } catch (RuntimeException e) {
                throw new NichtLoeschbar(duplikat.getId(), e);
            }
        }
        dokumentRepository.save(behalten);
        if (!behalten.isLesefassung() && (lesefassungVorher
                || !Objects.equals(anzeigeVorher, behalten.getEffektiverGespeicherterDateiname()))) {
            // Das PDF des Lieferanten ist neu am Beleg und nennt vielleicht die Auftragsnummer
            eventPublisher.publishEvent(new BelegEingeordnet(behalten.getId()));
        }
        return entscheidung.loeschen().size();
    }

    /**
     * Welches Exemplar bleibt, wenn keins von Hand gepflegt ist: ein sichtbares vor einem
     * ausgeblendeten (Duplikate wurden oft von Hand weggeblendet), ein von Hand
     * umgestellter Typ vor „Sonstiges“, das mit dem Mail-Anhang verknüpfte, sonst das älteste.
     */
    private LieferantDokument waehleBehalten(List<LieferantDokument> dokumente) {
        Map<LieferantDokument, Boolean> hatAnhang = new IdentityHashMap<>();
        dokumente.forEach(d -> hatAnhang.put(d, hatAnhang(d)));
        return dokumente.stream()
                .min(Comparator.comparing(LieferantDokument::isAusgeblendet)
                        .thenComparing(d -> d.getTyp() == null || d.getTyp() == LieferantDokumentTyp.SONSTIG)
                        .thenComparing(d -> !hatAnhang.get(d))
                        .thenComparing(LieferantDokument::getId))
                .orElseThrow();
    }

    private boolean hatAnhang(LieferantDokument dokument) {
        return dokument.getAttachment() != null
                || !attachmentRepository.findByLieferantDokumentId(dokument.getId()).isEmpty();
    }

    private boolean istVonHandGepflegt(LieferantDokument dokument) {
        LieferantGeschaeftsdokument gd = dokument.getGeschaeftsdaten();
        boolean gdGepflegt = gd != null && (gd.istVonHandGeprueft()
                || Boolean.TRUE.equals(gd.getBezahlt())
                || Boolean.TRUE.equals(gd.getGenehmigt())
                || Boolean.TRUE.equals(gd.getLagerbestellung()));
        return gdGepflegt
                || !dokument.getProjektAnteile().isEmpty()
                || dokument.getBeleg() != null
                || reklamationRepository.existsByLieferscheinId(dokument.getId())
                || zeugnisse.istVonHandGepflegt(dokument.getId());
    }

    /** IDs der Dokumente, mit denen dieses Dokument nicht verknüpft werden darf (von Hand gelöst). */
    private Set<Long> sperrPartner(Long dokumentId) {
        Set<Long> partner = new HashSet<>();
        for (LieferantDokumentVerknuepfungSperre sperre : sperreRepository.findByBeteiligtemDokument(dokumentId)) {
            partner.add(dokumentId.equals(sperre.getDokumentId()) ? sperre.getVerknuepftId() : sperre.getDokumentId());
        }
        return partner;
    }

    /**
     * Schreibt die Sperren des Duplikats (in gleicher Richtung) auf das behaltene Dokument
     * um – die alten löscht die Datenbank mit dem Duplikat.
     */
    private void uebernimmSperren(LieferantDokument duplikat, LieferantDokument behalten, Set<Long> gruppenIds,
            Set<Long> gesperrtMitBehalten) {
        Long duplikatId = duplikat.getId();
        for (LieferantDokumentVerknuepfungSperre sperre : sperreRepository.findByBeteiligtemDokument(duplikatId)) {
            boolean duplikatIstNachfolger = duplikatId.equals(sperre.getDokumentId());
            Long partner = duplikatIstNachfolger ? sperre.getVerknuepftId() : sperre.getDokumentId();
            // Ist das behaltene Dokument mit dem Partner verknüpft, gilt diese Verknüpfung
            if (gruppenIds.contains(partner) || istVerknuepft(behalten, partner)
                    || !gesperrtMitBehalten.add(partner)) {
                continue;
            }
            sperreRepository.save(duplikatIstNachfolger
                    ? new LieferantDokumentVerknuepfungSperre(behalten.getId(), partner, sperre.getGesperrtAm())
                    : new LieferantDokumentVerknuepfungSperre(partner, behalten.getId(), sperre.getGesperrtAm()));
        }
    }

    private static boolean istVerknuepft(LieferantDokument dokument, Long partnerId) {
        return dokument.getVerknuepfteDokumente().stream().anyMatch(d -> partnerId.equals(d.getId()))
                || dokument.getVerknuepftVon().stream().anyMatch(d -> partnerId.equals(d.getId()));
    }

    private static void uebernimmVerknuepfungen(LieferantDokument duplikat, LieferantDokument behalten,
            Set<Long> gruppenIds, Set<Long> gesperrtMitBehalten) {
        for (LieferantDokument ziel : duplikat.getVerknuepfteDokumente()) {
            if (darfVerknuepftWerden(ziel, gruppenIds, gesperrtMitBehalten)) {
                verknuepfe(behalten, ziel);
            }
        }
        for (LieferantDokument quelle : List.copyOf(duplikat.getVerknuepftVon())) {
            if (darfVerknuepftWerden(quelle, gruppenIds, gesperrtMitBehalten)) {
                verknuepfe(quelle, behalten);
            }
        }
    }

    /**
     * Beide Seiten setzen: Ist der Partner selbst ein Doppel und wird in derselben Transaktion gelöscht,
     * muss er die neue Verknüpfung schon kennen. Sonst bliebe sie stehen und sein Löschen scheiterte.
     */
    private static void verknuepfe(LieferantDokument quelle, LieferantDokument ziel) {
        quelle.getVerknuepfteDokumente().add(ziel);
        ziel.getVerknuepftVon().add(quelle);
    }

    private static boolean darfVerknuepftWerden(LieferantDokument partner, Set<Long> gruppenIds,
            Set<Long> gesperrtMitBehalten) {
        return !gruppenIds.contains(partner.getId()) && !gesperrtMitBehalten.contains(partner.getId());
    }

    /** Umhängen statt lösen: {@code aiProcessed} bleibt, sonst läse der nächste Mail-Lauf sie neu aus. */
    private void uebernimmMailAnhaenge(LieferantDokument duplikat, LieferantDokument behalten) {
        attachmentRepository.findByLieferantDokumentId(duplikat.getId()).forEach(anhang -> {
            anhang.setLieferantDokument(behalten);
            attachmentRepository.save(anhang);
        });
    }

    /**
     * Solange das {@code attachment} noch am Doppel hängt. Bei gleicher Nummer setzt es nur
     * {@link ERechnungBelegDateien}: Es geht dem eigenen Dateinamen vor, der bleibende Beleg zeigte
     * sonst die Datei des Doppels.
     */
    private void uebernimmDateien(LieferantDokument duplikat, LieferantDokument behalten, Art art) {
        if (art == Art.GLEICHE_NUMMER) {
            belegDateien.uebernimmVomDoppel(behalten, duplikat);
            return;
        }
        if (behalten.getAttachment() == null && duplikat.getAttachment() != null) {
            behalten.setAttachment(duplikat.getAttachment());
        }
        belegDateien.uebernimmVonInhaltsgleichem(behalten, duplikat);
    }

    /** Wie das Löschen von Hand, nur ohne die Dateien: Darum kümmert sich {@link ERechnungBelegDateien}. */
    private void loesche(LieferantDokument duplikat) {
        duplikat.getVerknuepfteDokumente().forEach(ziel -> ziel.getVerknuepftVon().remove(duplikat));
        duplikat.getVerknuepfteDokumente().clear();
        List.copyOf(duplikat.getVerknuepftVon()).forEach(quelle -> quelle.getVerknuepfteDokumente().remove(duplikat));
        duplikat.setAttachment(null);
        dokumentRepository.saveAndFlush(duplikat);
        dokumentRepository.delete(duplikat);
        // Hängt noch etwas am Doppel, fällt es hier auf und nicht erst beim Commit
        dokumentRepository.flush();
    }
}
