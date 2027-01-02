package org.example.kalkulationsprogramm.service.bestelluebersicht;

import java.util.NoSuchElementException;

import org.example.kalkulationsprogramm.domain.FrontendUserProfile;
import org.example.kalkulationsprogramm.domain.LieferantDokument;
import org.example.kalkulationsprogramm.domain.LieferantDokumentTyp;
import org.example.kalkulationsprogramm.domain.LieferantGeschaeftsdokument;
import org.example.kalkulationsprogramm.domain.Lieferanten;
import org.example.kalkulationsprogramm.domain.Mitarbeiter;
import org.example.kalkulationsprogramm.dto.Bestellung.DokumentRef;
import org.example.kalkulationsprogramm.dto.Bestellung.RechnungVorgabeDto;
import org.example.kalkulationsprogramm.dto.LieferantDokumentDto.ImportRequest;
import org.example.kalkulationsprogramm.exception.UngueltigeEingabeException;
import org.example.kalkulationsprogramm.repository.FrontendUserProfileRepository;
import org.example.kalkulationsprogramm.repository.LieferantDokumentRepository;
import org.example.kalkulationsprogramm.service.BelegZuordnungService;
import org.example.kalkulationsprogramm.service.DokumentDateiPruefung;
import org.example.kalkulationsprogramm.service.ImportAngabenPruefung;
import org.example.kalkulationsprogramm.service.LieferantDokumentImportService;
import org.example.kalkulationsprogramm.service.RechnungsVorschlagService;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;

import lombok.RequiredArgsConstructor;

/**
 * „Rechnung hochladen“ an einer Bestellung: speichert die Rechnung mit den Angaben, die der Nutzer im Fenster
 * geprüft hat, beim Lieferanten der Bestellung und hängt sie an. Gespeichert wird über denselben Weg wie beim
 * Hochladen am Lieferanten ({@link LieferantDokumentImportService}).
 *
 * <p>Danach liest der Hintergrund die neue Rechnung aus. Weil sie als von Hand geprüft gilt, ergänzt er nur:
 * Positionen, Artikelpreise und weitere passende Lieferscheine. Angaben und Art bleiben, auch ohne KI oder bei einem
 * Fehler.
 */
@Service
@RequiredArgsConstructor
public class BestellRechnungUpload {

    private final LieferantDokumentRepository dokumentRepository;
    private final FrontendUserProfileRepository benutzerRepository;
    private final LieferantDokumentImportService importService;
    private final RechnungsVorschlagService rechnungsVorschlagService;
    private final BelegZuordnungService belegZuordnungService;

    /**
     * @throws NoSuchElementException     wenn es das Bestelldokument nicht gibt
     * @throws UngueltigeEingabeException bei anderer Dokumentart oder ohne Lieferant
     */
    @Transactional(readOnly = true)
    public RechnungVorgabeDto vorgabe(Long bestellDokumentId) {
        LieferantDokument bestellung = ladeBestellung(bestellDokumentId);
        LieferantGeschaeftsdokument daten = bestellung.getGeschaeftsdaten();
        return new RechnungVorgabeDto(bestellung.getLieferant().getId(), bestellung.getLieferant().getLieferantenname(),
                daten == null ? null : daten.getDokumentNummer(), bestellung.getTyp(),
                daten == null ? null : daten.getBestellnummer());
    }

    /**
     * Gespeichert wird immer eine Rechnung, egal welche Art in den Angaben steht. Gibt es die Nummer beim
     * Lieferanten schon und gehört die Datei dazu (PDF und XML derselben Rechnung), wird der vorhandene Beleg
     * ergänzt und angehängt; seine Angaben bleiben dabei stehen, und er wird nicht neu ausgelesen (ungeprüfte
     * Angaben könnten sich sonst ändern).
     *
     * @param benutzerId wer hochlädt, darf fehlen
     * @throws NoSuchElementException     wenn es das Bestelldokument nicht gibt
     * @throws UngueltigeEingabeException bei falscher Datei oder falschen Angaben
     * @throws ResponseStatusException    409, wenn es die Rechnung beim Lieferanten schon gibt
     */
    @Transactional
    public DokumentRef speichere(Long bestellDokumentId, MultipartFile datei, ImportRequest angaben, Long benutzerId) {
        Lieferanten lieferant = ladeBestellung(bestellDokumentId).getLieferant();
        DokumentDateiPruefung.pruefeBis25Mb(datei);
        ImportAngabenPruefung.pruefe(angaben);
        if (angaben.getDokumentNummer() == null) {
            throw new UngueltigeEingabeException("Die Rechnungsnummer fehlt.");
        }
        boolean vorhanden = importService.nummerVergeben(lieferant.getId(), LieferantDokumentTyp.RECHNUNG, angaben);
        LieferantDokument rechnung = vorhanden
                ? ergaenzeVorhandene(lieferant, datei, angaben.getDokumentNummer())
                : importService.importiere(lieferant, LieferantDokumentTyp.RECHNUNG, datei, angaben,
                        mitarbeiter(benutzerId));
        rechnungsVorschlagService.verknuepfe(bestellDokumentId, rechnung.getId(), benutzerId);
        if (!vorhanden) {
            belegZuordnungService.analysiereUndOrdneEinNachCommit(rechnung.getId());
        }
        return KettenBau.toDokumentRef(rechnung);
    }

    private LieferantDokument ergaenzeVorhandene(Lieferanten lieferant, MultipartFile datei, String nummer) {
        return importService.ergaenzeVorhandenenBeleg(lieferant.getId(), nummer, LieferantDokumentTyp.RECHNUNG, datei)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.CONFLICT, "Die Rechnung " + nummer
                        + " gibt es bei diesem Lieferanten schon. Über „Rechnung suchen“ kannst du sie der Bestellung"
                        + " zuordnen."));
    }

    private LieferantDokument ladeBestellung(Long bestellDokumentId) {
        LieferantDokument bestellung = dokumentRepository.findById(bestellDokumentId).orElseThrow();
        if (!RechnungsVorschlagService.istBestellDokument(bestellung)) {
            throw new UngueltigeEingabeException(
                    "Eine Rechnung lässt sich nur an eine Auftragsbestätigung oder einen Lieferschein hängen.");
        }
        if (bestellung.getLieferant() == null) {
            throw new UngueltigeEingabeException(
                    "Die Bestellung hat noch keinen Lieferanten. Trage ihn zuerst am Dokument ein.");
        }
        return bestellung;
    }

    private Mitarbeiter mitarbeiter(Long benutzerId) {
        return benutzerId == null ? null
                : benutzerRepository.findById(benutzerId).map(FrontendUserProfile::getMitarbeiter).orElse(null);
    }
}
