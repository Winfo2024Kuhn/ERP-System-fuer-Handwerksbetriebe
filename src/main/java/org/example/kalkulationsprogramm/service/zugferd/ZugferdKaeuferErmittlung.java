package org.example.kalkulationsprogramm.service.zugferd;

import org.example.kalkulationsprogramm.domain.AusgangsGeschaeftsDokument;
import org.example.kalkulationsprogramm.domain.Kunde;
import org.example.kalkulationsprogramm.repository.AusgangsGeschaeftsDokumentRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import lombok.RequiredArgsConstructor;

/**
 * Findet den Kunden zur Rechnungsnummer einer ausgehenden E-Rechnung und liefert seine
 * Steuerangaben ({@link ZugferdKaeufer}).
 *
 * <p>Die Dokumentnummer ist eindeutig ({@code ausgangs_geschaeftsdokument.dokument_nummer}); maßgeblich
 * ist der Kunde des Dokuments (Rechnungsadresse), ohne ihn der Kunde des Projekts, sonst der der
 * Anfrage. Name und Anschrift in der E-Rechnung kommen weiter aus dem Dokument-Editor, damit sie zum
 * PDF passen; nur USt-IdNr. und Leitweg-ID kommen von hier – so kann der Browser sie nicht unterschieben.
 * Kein Dokument oder kein Kunde: keine Angaben, die E-Rechnung entsteht trotzdem.</p>
 *
 * <p>Die Dokumentnummer kommt aus dem Client (Rechnungsnummer im Export-Request). Eine eigene
 * Sichtbarkeitsprüfung je Dokument gibt es bewusst nicht: geliefert werden nur Stammdaten des Kunden
 * (USt-IdNr., Leitweg-ID) mit geringem Schutzbedarf, die jeder angemeldete Nutzer ohnehin in der
 * Kundenansicht sieht, und sie landen nur in der E-Rechnung, die er gerade selbst erzeugt.</p>
 */
@Service
@RequiredArgsConstructor
public class ZugferdKaeuferErmittlung {

    private final AusgangsGeschaeftsDokumentRepository dokumente;

    @Transactional(readOnly = true)
    public ZugferdKaeufer fuerDokumentnummer(String dokumentnummer) {
        if (dokumentnummer == null || dokumentnummer.isBlank()) {
            return ZugferdKaeufer.KEINE;
        }
        return dokumente.findByDokumentNummer(dokumentnummer.trim())
                .map(ZugferdKaeuferErmittlung::kundeVon)
                .map(ZugferdKaeufer::aus)
                .orElse(ZugferdKaeufer.KEINE);
    }

    private static Kunde kundeVon(AusgangsGeschaeftsDokument dokument) {
        if (dokument.getKunde() != null) {
            return dokument.getKunde();
        }
        if (dokument.getProjekt() != null && dokument.getProjekt().getKundenId() != null) {
            return dokument.getProjekt().getKundenId();
        }
        return dokument.getAnfrage() != null ? dokument.getAnfrage().getKunde() : null;
    }
}
