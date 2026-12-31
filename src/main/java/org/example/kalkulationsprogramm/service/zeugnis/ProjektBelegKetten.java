package org.example.kalkulationsprogramm.service.zeugnis;

import java.util.List;
import java.util.Set;

import org.example.kalkulationsprogramm.domain.LieferantDokument;
import org.example.kalkulationsprogramm.domain.LieferantDokumentTyp;
import org.example.kalkulationsprogramm.dto.Bestellung.Verbindung;
import org.example.kalkulationsprogramm.dto.Projekt.ProjektEingangsrechnungDto.DokumentKetteRefDto;
import org.example.kalkulationsprogramm.service.LieferantDokumentKette;
import org.springframework.stereotype.Service;

import lombok.RequiredArgsConstructor;

/**
 * Die Belegketten der Eingangsrechnungen eines Projekts (Angebot, AB, Lieferscheine, Zeugnisse …), auch über
 * Umwege. Belege, deren Typ der Aufrufer nicht sehen darf, fehlen ganz, ebenso Werkstoffzeugnisse, von denen
 * kein Teil zum Projekt gehört.
 */
@Service
@RequiredArgsConstructor
public class ProjektBelegKetten {

    private final ProjektZeugnisOrdner zeugnisse;

    /** @param belege leer, wenn an der Rechnung nichts weiter hängt */
    public record Kette(List<DokumentKetteRefDto> belege, List<Verbindung> verbindungen) {
    }

    /**
     * Die Ketten einer Anfrage. Aufrufer brauchen einen offenen EntityManager. Welche Zeugnisse zum Projekt gehören,
     * wird höchstens einmal gerechnet, und nur, wenn in einer Kette eines vorkommt.
     */
    public final class Ketten {

        private final Long projektId;
        private final Set<LieferantDokumentTyp> sichtbar;
        private Set<Long> projektZeugnisse;

        private Ketten(Long projektId, Set<LieferantDokumentTyp> sichtbar) {
            this.projektId = projektId;
            this.sichtbar = sichtbar;
        }

        public Kette zu(LieferantDokument rechnung) {
            List<LieferantDokument> kette = LieferantDokumentKette.sichtbar(rechnung, sichtbar).stream()
                    .filter(this::gehoertDazu).toList();
            if (kette.size() < 2) {
                return new Kette(List.of(), List.of());
            }
            return new Kette(kette.stream().map(this::beleg).toList(), LieferantDokumentKette.verbindungen(kette));
        }

        private boolean gehoertDazu(LieferantDokument dokument) {
            if (dokument.getTyp() != LieferantDokumentTyp.WERKSTOFFZEUGNIS) {
                return true;
            }
            if (projektZeugnisse == null) {
                projektZeugnisse = zeugnisse.dokumentIds(projektId);
            }
            return projektZeugnisse.contains(dokument.getId());
        }

        private DokumentKetteRefDto beleg(LieferantDokument dokument) {
            DokumentKetteRefDto ref = new DokumentKetteRefDto();
            ref.id = dokument.getId();
            ref.typ = dokument.getTyp().name();
            ref.dateiname = dokument.getEffektiverDateiname();
            ref.eingangsDatum = dokument.getUploadDatum() != null ? dokument.getUploadDatum().toLocalDate() : null;
            ref.ausgeblendet = dokument.isAusgeblendet();
            if (dokument.getGeschaeftsdaten() != null) {
                ref.dokumentNummer = dokument.getGeschaeftsdaten().getDokumentNummer();
                ref.dokumentDatum = dokument.getGeschaeftsdaten().getDokumentDatum();
                ref.betragNetto = dokument.getGeschaeftsdaten().getBetragNetto();
                ref.betragBrutto = dokument.getGeschaeftsdaten().getBetragBrutto();
            }
            // Beim Zeugnis nur die Seiten, die zu diesem Projekt gehören
            ref.pdfUrl = dokument.getTyp() == LieferantDokumentTyp.WERKSTOFFZEUGNIS
                    ? "/api/werkstoffzeugnisse/" + dokument.getId() + "/pdf?projektId=" + projektId
                    : pdfUrl(dokument);
            return ref;
        }
    }

    public Ketten fuer(Long projektId, Set<LieferantDokumentTyp> sichtbar) {
        return new Ketten(projektId, sichtbar);
    }

    /** Die ganze Datei, bevorzugt über den Mail-Anhang. */
    public static String pdfUrl(LieferantDokument dokument) {
        var anhang = dokument.getAttachment();
        if (anhang != null && anhang.getEmail() != null && dokument.getLieferant() != null) {
            return "/api/lieferanten/" + dokument.getLieferant().getId() + "/emails/" + anhang.getEmail().getId()
                    + "/attachments/" + anhang.getId();
        }
        return "/api/lieferant-dokumente/" + dokument.getId() + "/download";
    }
}
