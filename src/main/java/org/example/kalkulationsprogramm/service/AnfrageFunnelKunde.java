package org.example.kalkulationsprogramm.service;

import java.util.ArrayList;
import java.util.List;

import org.example.kalkulationsprogramm.domain.Kunde;
import org.example.kalkulationsprogramm.domain.KundenArt;
import org.example.kalkulationsprogramm.dto.Anfrage.AnfrageFunnelRequestDto;
import org.example.kalkulationsprogramm.repository.KundeRepository;
import org.example.kalkulationsprogramm.util.Telefonnummer;
import org.springframework.stereotype.Component;

import lombok.RequiredArgsConstructor;

/**
 * Kunde zu einer Website-Anfrage ({@link AnfrageFunnelService}): Bestandskunde über die E-Mail-Adresse,
 * sonst ein neuer Kunde. Läuft in der Transaktion des Aufrufers.
 *
 * <ul>
 * <li><b>Neuer Kunde</b>: Kundenart aus dem Formular (fehlt oder unbekannt → Privatkunde). Firma und
 * öffentlicher Auftraggeber heißen wie die Firma, Vor- und Nachname werden Ansprechpartner; Privatkunden
 * heißen wie die Person. Keine USt-IdNr. aus der Website – die trägt das Büro im ERP nach.</li>
 * <li><b>Bestandskunde</b>: Name und Kundenart bleiben; nur eine fehlende Telefonnummer wird ergänzt.</li>
 * </ul>
 *
 * <p>Bewusst ohne {@code EmailAddressChangedEvent}: Das öffentliche Formular darf keine Absender aus dem
 * Spam holen (siehe {@code KontaktSchutz}).</p>
 */
@Component
@RequiredArgsConstructor
class AnfrageFunnelKunde {

    private final KundeRepository kundeRepository;
    private final KundennummerService kundennummerService;

    Kunde findeOderErstelle(AnfrageFunnelRequestDto dto, String email) {
        String telefon = Telefonnummer.ohneReineVorwahl(dto.getTelefon());
        List<Kunde> bestand = kundeRepository.findByKundenEmailIgnoreCase(email);
        if (!bestand.isEmpty()) {
            Kunde existing = bestand.get(0);
            // Eine reine Vorwahl im Bestand zählt als leer und darf überschrieben werden.
            if (Telefonnummer.ohneReineVorwahl(existing.getTelefon()) == null && telefon != null) {
                existing.setTelefon(telefon);
            }
            return kundeRepository.save(existing);
        }

        String person = (dto.getVorname().trim() + " " + dto.getNachname().trim()).trim();
        KundenArt art = dto.gewaehlteKundenart();
        Kunde neu = new Kunde();
        neu.setKundennummer(kundennummerService.reserviereNaechsteKundennummer());
        neu.setKundenart(art);
        neu.setName(art.istGeschaeftskunde() ? dto.getFirmenname().trim() : person);
        neu.setAnsprechspartner(person);
        neu.setTelefon(telefon);
        AnfrageFunnelAdresse rechnungsadresse = AnfrageFunnelAdresse.parse(rechnungsAnschriftRoh(dto));
        neu.setStrasse(rechnungsadresse.strasse());
        neu.setPlz(rechnungsadresse.plz());
        neu.setOrt(rechnungsadresse.ort());

        List<String> emails = new ArrayList<>();
        emails.add(email);
        neu.setKundenEmails(emails);

        return kundeRepository.save(neu);
    }

    /**
     * Rechnungs-/Hauptadresse des Kunden – die angegebene Rechnungsadresse oder die Projekt-Anschrift,
     * wenn im Formular „Rechnungsadresse = Projektadresse" angekreuzt ist.
     */
    private static String rechnungsAnschriftRoh(AnfrageFunnelRequestDto dto) {
        return dto.isRechnungsAnschriftGleichProjekt() ? dto.getProjektAnschrift() : dto.getRechnungsAnschrift();
    }
}
