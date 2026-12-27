package org.example.kalkulationsprogramm.mapper;

import org.example.kalkulationsprogramm.domain.Ansprechpartner;
import org.example.kalkulationsprogramm.domain.KundeAnsprechpartner;
import org.example.kalkulationsprogramm.dto.Kunde.KundeAnsprechpartnerDto;
import org.example.kalkulationsprogramm.dto.ansprechpartner.AnsprechpartnerFelderDto;
import org.example.kalkulationsprogramm.service.ansprechpartner.AnsprechpartnerEingabe;
import org.example.kalkulationsprogramm.util.PersonenName;

/** Wandelt Ansprechpartner von Kunden und Lieferanten zwischen Entity, Eingabe und DTO (rein, ohne Spring). */
public final class AnsprechpartnerMapper {

    private AnsprechpartnerMapper() {
    }

    public static KundeAnsprechpartnerDto toDto(KundeAnsprechpartner a) {
        KundeAnsprechpartnerDto dto = new KundeAnsprechpartnerDto();
        dto.setId(a.getId());
        dto.setHauptansprechpartner(a.isHauptansprechpartner());
        fuelle(a, dto);
        return dto;
    }

    /** Schreibt die gemeinsamen Felder in das DTO. */
    static void fuelle(Ansprechpartner a, AnsprechpartnerFelderDto dto) {
        dto.setAnrede(a.getAnrede() != null ? a.getAnrede().name() : null);
        dto.setVorname(a.getVorname());
        dto.setNachname(a.getNachname());
        dto.setAufgabe(a.getAufgabe());
        dto.setTelefon(a.getTelefon());
        dto.setMobiltelefon(a.getMobiltelefon());
        dto.setEmail(a.getEmail());
        dto.setNotiz(a.getNotiz());
        dto.setGeburtstag(a.getGeburtstag());
    }

    /** „Vorname Nachname“, ohne Vorname nur der Nachname. */
    public static String anzeigename(Ansprechpartner a) {
        return PersonenName.vollerName(a.getVorname(), a.getNachname());
    }

    /** Überschreibt alle Felder mit den geprüften Werten (leere Felder werden geleert). */
    public static void uebernehme(AnsprechpartnerEingabe.Werte w, Ansprechpartner a) {
        a.setAnrede(w.anrede());
        a.setVorname(w.vorname());
        a.setNachname(w.nachname());
        a.setAufgabe(w.aufgabe());
        a.setTelefon(w.telefon());
        a.setMobiltelefon(w.mobiltelefon());
        a.setEmail(w.email());
        a.setNotiz(w.notiz());
        a.setGeburtstag(w.geburtstag());
    }
}
