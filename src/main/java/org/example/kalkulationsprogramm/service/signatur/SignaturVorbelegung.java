package org.example.kalkulationsprogramm.service.signatur;

import java.util.Optional;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import org.example.kalkulationsprogramm.domain.EmailSignature;
import org.example.kalkulationsprogramm.domain.Firmeninformation;
import org.example.kalkulationsprogramm.dto.signatur.SignaturDaten;
import org.example.kalkulationsprogramm.repository.EmailSignatureRepository;
import org.example.kalkulationsprogramm.repository.FirmeninformationRepository;
import org.springframework.stereotype.Component;

import lombok.RequiredArgsConstructor;

/**
 * Vorschlag für den ersten Firmenstandard: Gestaltung aus der zuletzt geänderten früheren Firmen-Vorlage, leere Felder
 * aus den Firmendaten. Persönliche Angaben dessen, der die Vorlage gebaut hat, bleiben draußen, ebenso Bilder,
 * die heute nicht mehr erlaubt sind (z. B. über http) – sonst ließe sich der Vorschlag nicht speichern.
 */
@Component
@RequiredArgsConstructor
class SignaturVorbelegung {

    private final EmailSignatureRepository signaturRepository;
    private final FirmeninformationRepository firmaRepository;

    SignaturDaten entwurf() {
        SignaturDaten vorlage = signaturRepository.findTop5ByFirmenVorlageTrueAndVorlageDatenIsNotNullOrderByUpdatedAtDescIdDesc()
                .stream().map(EmailSignature::getVorlageDaten).map(SignaturDatenJson::lese).flatMap(Optional::stream)
                .findFirst().orElseGet(SignaturDaten::leer);
        return mitFirmendaten(nurErlaubteBilder(ohnePerson(vorlage)).toBuilder().telefon("").email("").build(),
                firmaRepository.findFirmeninformation().orElseGet(Firmeninformation::new));
    }

    /** Leert Name, Position, Abteilung, Handy und Foto – die kommen immer vom einzelnen Benutzer. */
    static SignaturDaten ohnePerson(SignaturDaten d) {
        return d.toBuilder().name("").position("").abteilung("").mobil("").fotoUrl("").build();
    }

    /** Leert Bilder aus alten Signaturen, die das Speichern heute ablehnt (z. B. über http). */
    static SignaturDaten nurErlaubteBilder(SignaturDaten d) {
        return d.toBuilder().fotoUrl(SignaturSicherheit.bild(d.fotoUrl())).logoUrl(SignaturSicherheit.bild(d.logoUrl()))
                .bannerUrl(SignaturSicherheit.bild(d.bannerUrl())).build();
    }

    private static SignaturDaten mitFirmendaten(SignaturDaten d, Firmeninformation f) {
        String ort = verbunden(" ", f.getPlz(), f.getOrt());
        boolean eigeneFarbe = !d.akzentfarbe().equalsIgnoreCase(SignaturDaten.STANDARD_AKZENTFARBE);
        return d.toBuilder().firma(oder(d.firma(), f.getFirmenname())).telefon(oder(d.telefon(), f.getTelefon()))
                .fax(oder(d.fax(), f.getFax())).email(oder(d.email(), f.getEmail())).website(oder(d.website(), f.getWebsite()))
                .adresse(oder(d.adresse(), verbunden(", ", f.getStrasse(), ort)))
                .akzentfarbe(eigeneFarbe || !SignaturSicherheit.istFarbe(f.getFirmenfarbe()) ? d.akzentfarbe()
                        : SignaturSicherheit.farbe(f.getFirmenfarbe()))
                .build();
    }

    private static String verbunden(String trenner, String... teile) {
        return Stream.of(teile).filter(t -> t != null && !t.isBlank()).map(String::strip).collect(Collectors.joining(trenner));
    }

    private static String oder(String wert, String sonst) {
        return wert.isBlank() && sonst != null ? sonst.strip() : wert;
    }
}
