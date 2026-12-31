package org.example.kalkulationsprogramm.service.kasse;

import lombok.RequiredArgsConstructor;
import org.example.kalkulationsprogramm.domain.EhegattengehaltZahlweg;
import org.example.kalkulationsprogramm.domain.KasseEinstellung;
import org.example.kalkulationsprogramm.domain.Mitarbeiter;
import org.example.kalkulationsprogramm.domain.MitarbeiterArt;
import org.example.kalkulationsprogramm.repository.MitarbeiterRepository;
import org.example.kalkulationsprogramm.repository.SachkontoRepository;
import org.example.kalkulationsprogramm.service.lohn.MitarbeiterMonatslohn;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.time.YearMonth;
import java.util.Optional;

/**
 * Ehegattengehalt in den Kassen-Einstellungen: Person wählen, Einstellung prüfen und anzeigen,
 * und für einen Monat sagen, ob (und mit welchem Betrag) sich das Gehalt auszahlen lässt.
 *
 * <p>Der Betrag kommt immer vom Mitarbeiter ({@link MitarbeiterMonatslohn}), nie aus der
 * Kassen-Einstellung. Die Person wird für jede Prüfung frisch per ID geladen: Die Einstellung
 * kommt ohne offene Sitzung aus dem Repository, ihre Verknüpfung ist dann nur ein Platzhalter.</p>
 */
@Component
@RequiredArgsConstructor
public class EhegattengehaltKonfiguration {

    /** Standard-Lohn-Sachkonto aus V307 (SKR Handwerker). */
    public static final String LOHN_SACHKONTO_NUMMER = "4120";

    private static final String NICHT_AKTIV = "Ehegattengehalt: Diese Person ist nicht (mehr) aktiv.";

    private final MitarbeiterRepository mitarbeiterRepository;
    private final MitarbeiterMonatslohn mitarbeiterMonatslohn;
    private final SachkontoRepository sachkontoRepository;

    /** Warum sich das Gehalt eines Monats nicht buchen lässt. */
    public enum Hindernis {
        KEINE_PERSON,
        PERSON_INAKTIV,
        KEIN_MONATSLOHN,
        LOHNKONTO_FEHLT
    }

    /** Ergebnis für einen Monat: entweder ein Hindernis oder Person und Betrag. */
    public record Pruefung(Hindernis hindernis, Mitarbeiter person, BigDecimal betrag) {
        public boolean kannBuchen() {
            return hindernis == null;
        }
    }

    /** Für die Antwort der Kassen-Einstellung; alles leer ohne Person. */
    public record Ansicht(Long mitarbeiterId, String name, BigDecimal betrag) {
    }

    /**
     * Übernimmt die gewählte Person. Gibt es sie nicht (oder ist es ein Systemeintrag), ist das bei
     * eingeschaltetem Ehegattengehalt ein Fehler, sonst bleibt die Person leer.
     */
    public void waehlePerson(KasseEinstellung einstellung, Long mitarbeiterId) {
        if (mitarbeiterId == null) {
            einstellung.setEhegattengehaltMitarbeiter(null);
            return;
        }
        Optional<Mitarbeiter> person = mitarbeiterId > 0 ? ladeMensch(mitarbeiterId) : Optional.empty();
        if (person.isEmpty() && einstellung.isEhegattengehaltAktiv()) {
            throw new IllegalArgumentException(NICHT_AKTIV);
        }
        einstellung.setEhegattengehaltMitarbeiter(person.orElse(null));
    }

    /**
     * Schaltet die Erinnerung ein oder aus. Beim Einschalten beginnt sie mit dem laufenden Monat: Nach älteren fragt
     * das Programm nicht.
     */
    public void schalte(KasseEinstellung einstellung, boolean aktiv) {
        if (aktiv && (!einstellung.isEhegattengehaltAktiv() || einstellung.getEhegattengehaltErinnerungAb() == null)) {
            einstellung.setEhegattengehaltErinnerungAb(mitarbeiterMonatslohn.laufenderMonat().toString());
        }
        einstellung.setEhegattengehaltAktiv(aktiv);
    }

    /** {@code null} lässt den Zahlweg, wie er ist. */
    public void waehleZahlweg(KasseEinstellung einstellung, String zahlweg) {
        if (zahlweg == null) {
            return;
        }
        try {
            einstellung.setEhegattengehaltZahlweg(EhegattengehaltZahlweg.valueOf(zahlweg));
        } catch (IllegalArgumentException e) {
            throw new IllegalArgumentException("Ehegattengehalt: Wähl aus, ob du bar zahlst oder überweist.");
        }
    }

    /** Prüfung beim Speichern; wirft {@link IllegalArgumentException} mit Text für den Nutzer. */
    public void pruefeBeimSpeichern(KasseEinstellung einstellung) {
        if (!einstellung.isEhegattengehaltAktiv()) {
            return;
        }
        Integer tag = einstellung.getEhegattengehaltTag();
        if (tag == null || tag < 1 || tag > 28) {
            throw new IllegalArgumentException("Ehegattengehalt: Tag muss zwischen 1 und 28 liegen");
        }
        Pruefung pruefung = pruefe(einstellung, mitarbeiterMonatslohn.laufenderMonat());
        if (!pruefung.kannBuchen()) {
            throw new IllegalArgumentException(text(pruefung));
        }
    }

    /** Lässt sich das Gehalt dieses Monats buchen, und mit welchem Betrag? */
    public Pruefung pruefe(KasseEinstellung einstellung, YearMonth monat) {
        if (einstellung.getEhegattengehaltMitarbeiter() == null) {
            return new Pruefung(Hindernis.KEINE_PERSON, null, null);
        }
        Optional<Mitarbeiter> person = person(einstellung);
        if (person.isEmpty() || !Boolean.TRUE.equals(person.get().getAktiv())) {
            return new Pruefung(Hindernis.PERSON_INAKTIV, person.orElse(null), null);
        }
        Optional<BigDecimal> betrag = mitarbeiterMonatslohn.fuer(person.get(), monat);
        if (betrag.isEmpty()) {
            return new Pruefung(Hindernis.KEIN_MONATSLOHN, person.get(), null);
        }
        if (sachkontoRepository.findByNummer(LOHN_SACHKONTO_NUMMER).isEmpty()) {
            return new Pruefung(Hindernis.LOHNKONTO_FEHLT, person.get(), betrag.get());
        }
        return new Pruefung(null, person.get(), betrag.get());
    }

    /** Text zum Hindernis, so wie ihn Kassen-Einstellung und Glocke zeigen. */
    public static String text(Pruefung pruefung) {
        if (pruefung.hindernis() == null) {
            return "";
        }
        return switch (pruefung.hindernis()) {
            case KEINE_PERSON -> "Ehegattengehalt: Bitte die Person wählen, die das Gehalt bekommt.";
            case PERSON_INAKTIV -> NICHT_AKTIV;
            case KEIN_MONATSLOHN -> "Ehegattengehalt: Bei " + name(pruefung.person())
                    + " ist kein fester Monatslohn hinterlegt. Bitte unter Mitarbeiter → Lohn eintragen.";
            case LOHNKONTO_FEHLT -> "Ehegattengehalt: Sachkonto " + LOHN_SACHKONTO_NUMMER
                    + " (Löhne & Gehälter) fehlt in den Sachkonten";
        };
    }

    /** Die gewählte Person, frisch geladen (nur Menschen); leer, wenn keine gewählt oder gelöscht. */
    public Optional<Mitarbeiter> person(KasseEinstellung einstellung) {
        Mitarbeiter verknuepft = einstellung.getEhegattengehaltMitarbeiter();
        if (verknuepft == null || verknuepft.getId() == null) {
            return Optional.empty();
        }
        return ladeMensch(verknuepft.getId());
    }

    public Ansicht ansicht(KasseEinstellung einstellung) {
        return person(einstellung)
                .map(p -> new Ansicht(p.getId(), name(p), mitarbeiterMonatslohn.aktuell(p).orElse(null)))
                .orElseGet(() -> new Ansicht(null, null, null));
    }

    public static String name(Mitarbeiter person) {
        if (person == null) {
            return "";
        }
        return ((person.getVorname() == null ? "" : person.getVorname()) + " "
                + (person.getNachname() == null ? "" : person.getNachname())).trim();
    }

    private Optional<Mitarbeiter> ladeMensch(Long id) {
        return mitarbeiterRepository.findById(id).filter(m -> m.getArt() == MitarbeiterArt.MENSCH);
    }
}
