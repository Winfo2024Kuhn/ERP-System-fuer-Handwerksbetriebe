package org.example.kalkulationsprogramm.service.kundenzahlung;

import java.math.BigDecimal;
import java.time.LocalDate;

import org.example.kalkulationsprogramm.domain.Beleg;
import org.example.kalkulationsprogramm.domain.KundenabzugArt;
import org.example.kalkulationsprogramm.domain.Mitarbeiter;
import org.example.kalkulationsprogramm.domain.ProjektDokument;
import org.example.kalkulationsprogramm.domain.ProjektGeschaeftsdokument;
import org.example.kalkulationsprogramm.dto.Projekt.KundenzahlungRequest;
import org.example.kalkulationsprogramm.dto.Projekt.ProjektDokumentResponseDto;
import org.example.kalkulationsprogramm.mapper.ProjektDokumentMapper;
import org.example.kalkulationsprogramm.repository.FrontendUserProfileRepository;
import org.example.kalkulationsprogramm.repository.ProjektDokumentRepository;
import org.example.kalkulationsprogramm.service.kundenzahlung.Zahlungsprotokoll.Zahlung;
import org.example.kalkulationsprogramm.util.Geldtext;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import lombok.RequiredArgsConstructor;

/**
 * Zahlung auf eine Kundenrechnung: erfassen, ändern, zurücknehmen, aus dem Büro und aus der Kasse (Issue #472). Der
 * einzige Weg, der {@code bezahltAm}, {@code gezahltBrutto}, {@code kassenbelegId} und den Abzug schreibt; nur
 * Gutschriften rechnen den Abzug danach neu ({@link Gutschriftverrechnung}). Die Rechnung selbst bleibt unverändert.
 */
@Service
@RequiredArgsConstructor
public class KundenzahlungService {

    static final String GIBT_ES_NICHT = "Diese Rechnung gibt es nicht mehr. Vielleicht wurde sie inzwischen gelöscht.";
    static final String KEINE_RECHNUNG =
            "Dieses Dokument ist keine Rechnung und kann nicht als bezahlt markiert werden.";
    static final String MAHNUNG =
            "Eine Mahnung lässt sich nicht als bezahlt markieren. Markier die Rechnung als bezahlt.";
    static final String STORNIERT = "Diese Rechnung wurde storniert und bleibt deshalb erledigt.";
    static final String GUTGESCHRIEBEN =
            "Diese Rechnung ist ganz gutgeschrieben und bleibt deshalb erledigt.";
    static final String DATUM_FEHLT = "Bitte eintragen, wann das Geld gekommen ist.";
    static final String DATUM_ZUKUNFT = "Das Zahldatum darf nicht in der Zukunft liegen.";
    static final String DATUM_ZU_FRUEH = "Das Zahldatum liegt vor dem Rechnungsdatum.";
    static final String BETRAG_UNGUELTIG =
            "Bitte den gezahlten Betrag eintragen: über 0 €, mit höchstens zwei Nachkommastellen.";

    /** Passt in {@code NUMERIC(15,2)}. */
    private static final BigDecimal HOECHSTBETRAG = new BigDecimal("9999999999999.99");

    private final ProjektDokumentRepository posten;
    private final FrontendUserProfileRepository profile;
    private final Postenstatus status;
    private final Nettoanteile nettoanteile;
    private final Zahlungsprotokoll protokoll;
    private final ProjektDokumentMapper mapper;

    /**
     * Zahlung aus den offenen Posten. Auf einer schon bezahlten Rechnung ändert der Aufruf die Zahlung.
     *
     * @throws ResponseStatusException 404 ohne Rechnung; 400 bei Mahnung, ungültigen Angaben, stornierter Rechnung oder
     *                                 wenn ein Rest bleibt, den weder Skonto deckt noch {@code restErlassen} erlässt
     */
    @Transactional
    public ProjektDokumentResponseDto setze(Long id, KundenzahlungRequest anfrage, Long profilId, String ipAdresse) {
        ProjektGeschaeftsdokument rechnung = ladeGesperrt(id);
        if (istMahnung(rechnung)) {
            throw ungueltig(MAHNUNG);
        }
        if (posten.istStorniert(rechnung.getDokumentid())) {
            throw ungueltig(STORNIERT);
        }
        var wer = new Zahlungsbearbeiter(profilId == null ? null : profile.findById(profilId).orElse(null), ipAdresse);
        if (anfrage.bezahlt()) {
            pruefe(anfrage, rechnung);
            // Ein anderer Betrag ist nicht mehr das Geld aus der Kasse, ein anderes Datum schon
            if (rechnung.hatZahlung() && rechnung.getGezahltBrutto().compareTo(anfrage.gezahltBrutto()) != 0) {
                rechnung.setKassenbelegId(null);
            }
            buche(rechnung, anfrage.bezahltAm(), anfrage.gezahltBrutto(), anfrage.restErlassen(), wer, "Zahlung");
        } else {
            nimmZurueck(rechnung, wer);
        }
        return mapper.toDto(rechnung);
    }

    /**
     * Barzahlung aus der Kasse mit denselben Regeln. Der Betrag liegt schon in der Kasse, deshalb gilt ein Rest ohne
     * Rückfrage als erlassen. Die Zahlung merkt sich ihren Beleg.
     *
     * @param rechnung vom Aufrufer mit Schreibsperre geladen
     * @param beleg    schon gespeichert
     */
    @Transactional
    public void bucheBar(ProjektGeschaeftsdokument rechnung, Beleg beleg, Mitarbeiter bearbeiter) {
        bucheBar(rechnung, beleg, beleg.getBelegDatum(), bearbeiter);
    }

    /**
     * Zieht die Zahlung nach, wenn ihr noch offener Kassenbeleg korrigiert wurde, samt Abzug und Protokoll. Steht an
     * der Rechnung eine andere Zahlung, bleibt sie, wie sie ist.
     *
     * @param neuesDatum {@code false} = nur der Betrag ist neu, ein im Büro geändertes Zahldatum bleibt
     * @return {@code true}, wenn die Zahlung angepasst wurde
     */
    @Transactional
    public boolean zieheBarzahlungNach(Beleg beleg, boolean neuesDatum, Mitarbeiter bearbeiter) {
        ProjektGeschaeftsdokument rechnung = rechnungZu(beleg);
        if (rechnung == null || !stammtAus(rechnung, beleg)) {
            return false;
        }
        bucheBar(rechnung, beleg, neuesDatum ? beleg.getBelegDatum() : rechnung.getBezahltAm(), bearbeiter);
        return true;
    }

    /**
     * Ein verworfener Beleg gilt wieder: Die Rechnung ist damit wieder bezahlt, außer sie wurde es inzwischen anders.
     *
     * @return {@code true}, wenn die Zahlung eingetragen wurde
     */
    @Transactional
    public boolean bucheBarErneut(Beleg beleg, Mitarbeiter bearbeiter) {
        ProjektGeschaeftsdokument rechnung = rechnungZu(beleg);
        if (rechnung == null || rechnung.isBezahlt()) {
            return false;
        }
        bucheBar(rechnung, beleg, beleg.getBelegDatum(), bearbeiter);
        return true;
    }

    /**
     * Nimmt die Barzahlung zurück, wenn ihr Beleg storniert oder verworfen wurde. Eine stornierte oder ganz
     * gutgeschriebene Rechnung bleibt erledigt, sonst würde sie wieder angemahnt. Steht inzwischen eine andere Zahlung
     * an der Rechnung, bleibt sie stehen. Barzahlungen von vor V495 kennen weder Betrag noch Beleg und gehen zurück.
     */
    @Transactional
    public Barstorno nimmBarzahlungZurueck(Beleg beleg, Mitarbeiter bearbeiter, String ipAdresse) {
        ProjektGeschaeftsdokument rechnung = rechnungZu(beleg);
        if (rechnung == null) {
            return new Barstorno(Barstorno.Art.UNVERAENDERT, beleg.getAusgangsrechnungId(), null);
        }
        if (!rechnung.isBezahlt()) {
            return Barstorno.von(Barstorno.Art.UNVERAENDERT, rechnung);
        }
        if (rechnung.hatZahlung() && !stammtAus(rechnung, beleg)) {
            return Barstorno.von(Barstorno.Art.ANDERE_ZAHLUNG, rechnung);
        }
        boolean bleibtErledigt = rechnung.istDurchGutschriftErledigt() || posten.istStorniert(rechnung.getDokumentid());
        leere(rechnung, bleibtErledigt, aus(bearbeiter, ipAdresse), "Barzahlung storniert");
        return Barstorno.von(bleibtErledigt ? Barstorno.Art.UNVERAENDERT : Barstorno.Art.WIEDER_OFFEN, rechnung);
    }

    private void bucheBar(ProjektGeschaeftsdokument rechnung, Beleg beleg, LocalDate am, Mitarbeiter bearbeiter) {
        BigDecimal betrag = beleg.getBetragBrutto();
        if (am == null) {
            throw ungueltig(DATUM_FEHLT);
        }
        if (betrag == null || betrag.signum() <= 0) {
            throw ungueltig(BETRAG_UNGUELTIG);
        }
        buche(rechnung, am, betrag, true, aus(bearbeiter, null), "Barzahlung über die Kasse");
        rechnung.setKassenbelegId(beleg.getId());
    }

    private ProjektGeschaeftsdokument rechnungZu(Beleg beleg) {
        return posten.findGeschaeftsdokumentByIdForUpdate(beleg.getAusgangsrechnungId()).orElse(null);
    }

    private static boolean stammtAus(ProjektGeschaeftsdokument rechnung, Beleg beleg) {
        return rechnung.hatZahlung() && rechnung.getKassenbelegId() != null
                && rechnung.getKassenbelegId().equals(beleg.getId());
    }

    private static boolean istMahnung(ProjektGeschaeftsdokument posten) {
        return posten.getMahnstufe() != null || "mahnung".equalsIgnoreCase(posten.getGeschaeftsdokumentart());
    }

    private void buche(ProjektGeschaeftsdokument rechnung, LocalDate am, BigDecimal gezahlt, boolean restErlassen,
            Zahlungsbearbeiter wer, String anlass) {
        Zahlungsabzug abzug = Zahlungsabzug.berechne(rechnung, am, gezahlt, nettoanteile.fuer(rechnung));
        if (abzug.art() == KundenabzugArt.NACHLASS && !restErlassen) {
            throw ungueltig("Es fehlen noch " + Geldtext.euro(abzug.brutto())
                    + ". Lass die Rechnung offen oder bestätige, dass du den Rest nicht mehr verlangst.");
        }
        Zahlung vorher = rechnung.hatZahlung() ? Zahlung.von(rechnung) : null;
        rechnung.setBezahltAm(am);
        rechnung.setGezahltBrutto(gezahlt);
        abzug.setzeAn(rechnung);
        status.setzeBezahlt(rechnung, true);
        if (vorher == null) {
            protokoll.erfasst(rechnung, wer, anlass);
        } else if (!vorher.text().equals(Zahlung.von(rechnung).text())) {
            protokoll.geaendert(rechnung, vorher, wer, anlass + " geändert");
        }
    }

    private void nimmZurueck(ProjektGeschaeftsdokument rechnung, Zahlungsbearbeiter wer) {
        boolean gutgeschrieben = rechnung.istDurchGutschriftErledigt();
        if (gutgeschrieben && !rechnung.hatZahlung()) {
            throw ungueltig(GUTGESCHRIEBEN);
        }
        if (rechnung.isBezahlt()) {
            leere(rechnung, gutgeschrieben, wer, "Zahlung zurückgenommen");
        }
    }

    private void leere(ProjektGeschaeftsdokument rechnung, boolean bleibtErledigt, Zahlungsbearbeiter wer,
            String anlass) {
        Zahlung vorher = Zahlung.von(rechnung);
        rechnung.setBezahltAm(null);
        rechnung.setGezahltBrutto(null);
        rechnung.setKassenbelegId(null);
        Zahlungsabzug.KEINER.setzeAn(rechnung);
        status.setzeBezahlt(rechnung, bleibtErledigt);
        protokoll.zurueckgenommen(rechnung, vorher, wer, anlass);
    }

    private ProjektGeschaeftsdokument ladeGesperrt(Long id) {
        return posten.findGeschaeftsdokumentByIdForUpdate(id).orElseThrow(() -> {
            ProjektDokument anderes = posten.findById(id).orElse(null);
            return anderes == null ? new ResponseStatusException(HttpStatus.NOT_FOUND, GIBT_ES_NICHT)
                    : ungueltig(KEINE_RECHNUNG);
        });
    }

    private static void pruefe(KundenzahlungRequest anfrage, ProjektGeschaeftsdokument rechnung) {
        LocalDate am = anfrage.bezahltAm();
        if (am == null) {
            throw ungueltig(DATUM_FEHLT);
        }
        if (am.isAfter(LocalDate.now())) {
            throw ungueltig(DATUM_ZUKUNFT);
        }
        if (rechnung.getRechnungsdatum() != null && am.isBefore(rechnung.getRechnungsdatum())) {
            throw ungueltig(DATUM_ZU_FRUEH);
        }
        BigDecimal gezahlt = anfrage.gezahltBrutto();
        if (gezahlt == null || gezahlt.signum() <= 0 || gezahlt.compareTo(HOECHSTBETRAG) > 0
                || gezahlt.stripTrailingZeros().scale() > 2) {
            throw ungueltig(BETRAG_UNGUELTIG);
        }
    }

    private Zahlungsbearbeiter aus(Mitarbeiter mitarbeiter, String ipAdresse) {
        return new Zahlungsbearbeiter(mitarbeiter == null || mitarbeiter.getId() == null ? null
                : profile.findByMitarbeiterIdAndActiveTrue(mitarbeiter.getId()).orElse(null), ipAdresse);
    }

    private static ResponseStatusException ungueltig(String meldung) {
        return new ResponseStatusException(HttpStatus.BAD_REQUEST, meldung);
    }
}
