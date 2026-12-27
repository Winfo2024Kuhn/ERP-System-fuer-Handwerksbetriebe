package org.example.kalkulationsprogramm.service.ansprechpartner;

import java.util.List;

import lombok.RequiredArgsConstructor;
import org.example.kalkulationsprogramm.domain.Kunde;
import org.example.kalkulationsprogramm.domain.KundeAnsprechpartner;
import org.example.kalkulationsprogramm.dto.Kunde.KundeAnsprechpartnerDto;
import org.example.kalkulationsprogramm.dto.ansprechpartner.AnsprechpartnerFelderDto;
import org.example.kalkulationsprogramm.event.EmailAddressChangedEvent;
import org.example.kalkulationsprogramm.mapper.AnsprechpartnerMapper;
import org.example.kalkulationsprogramm.repository.KundeAnsprechpartnerRepository;
import org.example.kalkulationsprogramm.repository.KundeRepository;
import org.example.kalkulationsprogramm.service.KundeDatenschutzService;
import org.example.kalkulationsprogramm.service.telefon.RufnummernZuordnungService;
import org.example.kalkulationsprogramm.util.NachCommit;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

/**
 * Pflege der Ansprechpartner eines Kunden (Reiter „Ansprechpartner“ der Kundenakte).
 *
 * <p><b>Hauptansprechpartner:</b> Höchstens einer je Kunde. Der erste angelegte wird es von selbst, danach nur
 * auf Knopfdruck ({@link #macheZumHaupt}); wird er gelöscht, rückt niemand nach. Name und Anrede stehen
 * zusätzlich am {@link Kunde} ({@link Kunde#uebernimmHauptansprechpartner}) – diese Klasse ist die einzige, die
 * sie dort schreibt.</p>
 *
 * <p><b>Gleichzeitige Klicks:</b> Jede Änderung sperrt zuerst die Zeile des Kunden
 * ({@link KundeRepository#findeZumAendern}); zwei Nutzer kommen also nacheinander dran. Ändert sich Name oder
 * Anrede am Kunden, steigt dessen {@code @Version}: Ein gleichzeitig gespeichertes Kundenformular kann den neuen Wert nicht
 * mit einem alten Stand überschreiben.</p>
 *
 * <p>Neue E-Mail-Adressen werden als Adresse des Kunden gemeldet ({@link EmailAddressChangedEvent}): Automatischer
 * Spam von dort kommt zurück in den Posteingang. Die Anruferkennung liest nach dem Commit neu; das
 * FRITZ!Box-Telefonbuch stößt der {@code TelefonbuchAenderungsBeobachter} von selbst an.</p>
 */
@Service
@RequiredArgsConstructor
public class KundeAnsprechpartnerService {

    /** Obergrenze je Kunde – für Liste und Anlegen. */
    public static final int MAX_JE_KUNDE = 200;

    private final KundeAnsprechpartnerRepository repository;
    private final KundeRepository kundeRepository;
    private final RufnummernZuordnungService rufnummernZuordnung;
    private final ApplicationEventPublisher ereignisse;

    @Transactional(readOnly = true)
    public List<KundeAnsprechpartnerDto> liste(Long kundeId) {
        if (!kundeRepository.existsById(kundeId)) {
            throw kundeFehlt();
        }
        return alle(kundeId);
    }

    @Transactional
    public KundeAnsprechpartnerDto anlegen(Long kundeId, AnsprechpartnerFelderDto eingabe) {
        AnsprechpartnerEingabe.Werte werte = AnsprechpartnerEingabe.pruefe(eingabe);
        Kunde kunde = ladeZumAendern(kundeId);
        long vorhandene = repository.countByKundeId(kundeId);
        if (vorhandene >= MAX_JE_KUNDE) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Höchstens " + MAX_JE_KUNDE + " Ansprechpartner je Kunde.");
        }
        KundeAnsprechpartner neu = new KundeAnsprechpartner();
        AnsprechpartnerMapper.uebernehme(werte, neu);
        KundeAnsprechpartner gespeichert = speichereNeu(kunde, neu, vorhandene == 0);
        meldeNeueAdresse(gespeichert, null);
        return AnsprechpartnerMapper.toDto(gespeichert);
    }

    /**
     * Person einer Website-Anfrage als Hauptansprechpartner eines gerade angelegten Kunden. Bewusst ohne
     * {@link EmailAddressChangedEvent}: Das öffentliche Formular darf keine Absender aus dem Spam holen.
     */
    @Transactional
    public void legeErstenAn(Kunde neuerKunde, String vorname, String nachname) {
        KundeAnsprechpartner person = new KundeAnsprechpartner();
        person.setVorname(vorname);
        person.setNachname(nachname);
        speichereNeu(neuerKunde, person, true);
    }

    @Transactional
    public KundeAnsprechpartnerDto aendern(Long kundeId, Long ansprechpartnerId, AnsprechpartnerFelderDto eingabe) {
        AnsprechpartnerEingabe.Werte werte = AnsprechpartnerEingabe.pruefe(eingabe);
        Kunde kunde = ladeZumAendern(kundeId);
        KundeAnsprechpartner vorhanden = lade(kundeId, ansprechpartnerId);
        String alteEmail = vorhanden.getEmail();
        AnsprechpartnerMapper.uebernehme(werte, vorhanden);
        if (vorhanden.isHauptansprechpartner()) {
            uebertrageAufKunde(kunde, vorhanden);
        }
        verwerfeRufnummern();
        meldeNeueAdresse(vorhanden, alteEmail);
        return AnsprechpartnerMapper.toDto(vorhanden);
    }

    /** Macht die Person zum Hauptansprechpartner und liefert die ganze Liste in neuer Reihenfolge. */
    @Transactional
    public List<KundeAnsprechpartnerDto> macheZumHaupt(Long kundeId, Long ansprechpartnerId) {
        Kunde kunde = ladeZumAendern(kundeId);
        KundeAnsprechpartner neu = lade(kundeId, ansprechpartnerId);
        if (!neu.isHauptansprechpartner()) {
            repository.findByKundeIdAndHauptansprechpartnerTrue(kundeId).forEach(a -> a.setHauptansprechpartner(false));
            // Erst die alte Markierung in die Datenbank: Der Teilindex erlaubt nie zwei auf einmal.
            repository.flush();
            neu.setHauptansprechpartner(true);
            uebertrageAufKunde(kunde, neu);
        }
        return alle(kundeId);
    }

    @Transactional
    public void loeschen(Long kundeId, Long ansprechpartnerId) {
        Kunde kunde = ladeZumAendern(kundeId);
        KundeAnsprechpartner person = lade(kundeId, ansprechpartnerId);
        repository.delete(person);
        if (person.isHauptansprechpartner()) {
            kunde.uebernimmHauptansprechpartner(null, null);
        }
        verwerfeRufnummern();
    }

    /** Datenschutz (Löschen, Sperren, Anonymisieren): alle Personen weg, auch eine gerade erst angelegte. */
    @Transactional
    public void entferneAlle(Kunde kunde) {
        kundeRepository.findeZumAendern(kunde.getId());
        repository.loescheAlleVonKunde(kunde.getId());
        kunde.uebernimmHauptansprechpartner(null, null);
        verwerfeRufnummern();
    }

    private KundeAnsprechpartner speichereNeu(Kunde kunde, KundeAnsprechpartner neu, boolean haupt) {
        neu.setKunde(kunde);
        neu.setHauptansprechpartner(haupt);
        KundeAnsprechpartner gespeichert = repository.save(neu);
        if (haupt) {
            uebertrageAufKunde(kunde, gespeichert);
        }
        verwerfeRufnummern();
        return gespeichert;
    }

    private static void uebertrageAufKunde(Kunde kunde, KundeAnsprechpartner haupt) {
        kunde.uebernimmHauptansprechpartner(AnsprechpartnerMapper.anzeigename(haupt), haupt.getAnrede());
    }

    private List<KundeAnsprechpartnerDto> alle(Long kundeId) {
        return repository.findeFuerKunde(kundeId, PageRequest.of(0, MAX_JE_KUNDE)).stream()
                .map(AnsprechpartnerMapper::toDto)
                .toList();
    }

    /** Sperrt die Zeile des Kunden bis zum Ende der Transaktion; gesperrte Kunden (Datenschutz) → 409. */
    private Kunde ladeZumAendern(Long kundeId) {
        Kunde kunde = kundeRepository.findeZumAendern(kundeId).orElseThrow(this::kundeFehlt);
        KundeDatenschutzService.pruefeNichtGesperrt(kunde);
        return kunde;
    }

    private KundeAnsprechpartner lade(Long kundeId, Long ansprechpartnerId) {
        return repository.findByIdAndKundeId(ansprechpartnerId, kundeId).orElseThrow(() ->
                new ResponseStatusException(HttpStatus.NOT_FOUND, "Ansprechpartner nicht gefunden."));
    }

    private void meldeNeueAdresse(KundeAnsprechpartner person, String alteEmail) {
        EmailAddressChangedEvent.fuerAnsprechpartner(EmailAddressChangedEvent.EntityType.KUNDE,
                person.getKunde().getId(), alteEmail, person.getEmail()).ifPresent(ereignisse::publishEvent);
    }

    private void verwerfeRufnummern() {
        NachCommit.ausfuehren(rufnummernZuordnung::verwerfeCache);
    }

    private ResponseStatusException kundeFehlt() {
        return new ResponseStatusException(HttpStatus.NOT_FOUND, "Kunde nicht gefunden.");
    }
}
