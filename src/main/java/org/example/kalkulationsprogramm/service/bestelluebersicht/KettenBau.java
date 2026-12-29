package org.example.kalkulationsprogramm.service.bestelluebersicht;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

import org.example.kalkulationsprogramm.domain.LieferantDokument;
import org.example.kalkulationsprogramm.domain.LieferantDokumentTyp;
import org.example.kalkulationsprogramm.domain.Lieferanten;
import org.example.kalkulationsprogramm.dto.Bestellung.DokumentRef;
import org.example.kalkulationsprogramm.dto.Bestellung.DokumentenKette;
import org.example.kalkulationsprogramm.dto.Bestellung.Verbindung;
import org.example.kalkulationsprogramm.service.LieferantDokumentKette;

/** Macht aus Lieferanten-Dokumenten die Ketten der Bestellübersicht. Rein abbildend, ohne Datenbankzugriff. */
public final class KettenBau {

    /** Neueste zuerst (Belegdatum, sonst Eingang; ohne Datum zuletzt), bei gleichem Datum die höhere ID. */
    public static final Comparator<DokumentenKette> NEUESTE_ZUERST = Comparator
            .comparing(KettenBau::neuestesDatum).thenComparing(k -> Long.valueOf(k.id())).reversed();

    /** Reihenfolge in der Kette: Art, dann Datum, dann ID. */
    private static final Comparator<DokumentRef> ABLAUF = Comparator
            .comparingInt((DokumentRef r) -> getTypReihenfolge(r.typ))
            .thenComparing(r -> r.dokumentDatum, Comparator.nullsLast(Comparator.naturalOrder()))
            .thenComparing(r -> r.id);

    private KettenBau() {
    }

    /**
     * Bildet Dokumenten-Ketten basierend auf Verknüpfungen. Eine Kette umfasst alle
     * Dokumente, die über Verknüpfungen (egal welcher Richtung) zusammenhängen –
     * auch n:m (Teillieferungen, Teilrechnungen) und auch über Dokumente, die in
     * {@code dokumente} fehlen (nicht sichtbare Arten).
     */
    public static List<DokumentenKette> buildKetten(List<LieferantDokument> dokumente) {
        Map<Long, LieferantDokument> nachId = dokumente.stream()
                .collect(Collectors.toMap(LieferantDokument::getId, d -> d, (a, b) -> a));
        Set<Long> verarbeitet = new HashSet<>();
        List<DokumentenKette> ketten = new ArrayList<>();
        for (LieferantDokument dok : dokumente) {
            if (verarbeitet.contains(dok.getId())) {
                continue;
            }
            List<LieferantDokument> glieder = LieferantDokumentKette.sammle(dok).stream()
                    .map(d -> nachId.get(d.getId()))
                    .filter(Objects::nonNull)
                    .toList();
            glieder.forEach(d -> verarbeitet.add(d.getId()));
            ketten.add(kette(glieder, id -> LieferantDokumentKette.vorgaengerIds(nachId.get(id))));
        }
        return ketten;
    }

    /**
     * Eine Kette aus ihren sichtbaren Dokumenten. ID und Lieferant kommen vom Dokument mit der kleinsten ID, damit
     * beide zwischen zwei Aufrufen gleich bleiben.
     *
     * @param glieder    mindestens ein Dokument
     * @param vorgaenger IDs der Dokumente, auf die ein Dokument verweist
     */
    static DokumentenKette kette(Collection<LieferantDokument> glieder, Function<Long, Collection<Long>> vorgaenger) {
        LieferantDokument erstes = glieder.stream().min(Comparator.comparing(LieferantDokument::getId)).orElseThrow();
        Lieferanten lieferant = erstes.getLieferant();
        List<DokumentRef> refs = glieder.stream().map(KettenBau::toDokumentRef).sorted(ABLAUF).toList();
        return new DokumentenKette(String.valueOf(erstes.getId()),
                lieferant != null ? lieferant.getId() : null,
                lieferant != null ? lieferant.getLieferantenname() : null,
                refs, LieferantDokumentKette.verbindungen(refs.stream().map(r -> r.id).toList(), vorgaenger));
    }

    private static LocalDate neuestesDatum(DokumentenKette kette) {
        return kette.dokumente().stream()
                .map(d -> d.dokumentDatum != null ? d.dokumentDatum : d.eingangsDatum)
                .filter(Objects::nonNull)
                .max(LocalDate::compareTo)
                .orElse(LocalDate.MIN);
    }

    private static int getTypReihenfolge(LieferantDokumentTyp typ) {
        return switch (typ) {
            case ANGEBOT -> 0;
            case AUFTRAGSBESTAETIGUNG -> 1;
            case LIEFERSCHEIN -> 2;
            // Das Zeugnis gehört zur Lieferung und steht direkt dahinter.
            case WERKSTOFFZEUGNIS -> 3;
            case RECHNUNG -> 4;
            case GUTSCHRIFT -> 5;
            case SONSTIG -> 99;
            case BELEG -> 100; // gehört nicht zur Bestellkette, wird hier nicht erwartet
        };
    }

    /**
     * Ein Lieferanten-Dokument als Eintrag der Bestellübersicht, inklusive Link zur
     * Datei. {@code zugeordnet} und {@code positionenAnzahl} stehen nicht am Dokument und
     * bleiben hier leer.
     */
    public static DokumentRef toDokumentRef(LieferantDokument d) {
        DokumentRef ref = new DokumentRef();
        ref.id = d.getId();
        ref.typ = d.getTyp();
        ref.dateiname = d.getEffektiverDateiname();
        ref.eingangsDatum = d.getUploadDatum() != null ? d.getUploadDatum().toLocalDate() : null;
        ref.ausgeblendet = d.isAusgeblendet();

        if (d.getGeschaeftsdaten() != null) {
            var gd = d.getGeschaeftsdaten();
            ref.dokumentNummer = gd.getDokumentNummer();
            ref.dokumentDatum = gd.getDokumentDatum();
            ref.betragBrutto = gd.getBetragBrutto() != null ? gd.getBetragBrutto().doubleValue() : null;
            ref.betragNetto = gd.getBetragNetto() != null ? gd.getBetragNetto().doubleValue() : null;
            ref.liefertermin = gd.getLiefertermin();
            ref.lagerbestellung = Boolean.TRUE.equals(gd.getLagerbestellung());
            ref.bezahlt = Boolean.TRUE.equals(gd.getBezahlt());
        }

        // PDF-URL: Mehrere Quellen prüfen
        // 1. E-Mail Attachment
        if (d.getAttachment() != null && d.getAttachment().getEmail() != null) {
            var att = d.getAttachment();
            ref.pdfUrl = "/api/emails/" + att.getEmail().getId() +
                    "/attachments/" + att.getId();
        }
        // 2. Gespeicherte Datei über Lieferant
        else if (d.getLieferant() != null && d.getGespeicherterDateiname() != null) {
            ref.pdfUrl = "/api/lieferanten/" + d.getLieferant().getId() +
                    "/dokumente/" + d.getId() + "/download";
        }
        // 3. Fallback: Generischer Dokument-Endpoint
        else if (d.getId() != null) {
            ref.pdfUrl = "/api/lieferant-dokumente/" + d.getId() + "/download";
        }

        return ref;
    }
}
