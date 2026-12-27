package org.example.kalkulationsprogramm.service.emailki.pseudonym;

import lombok.RequiredArgsConstructor;
import org.example.kalkulationsprogramm.domain.Anfrage;
import org.example.kalkulationsprogramm.domain.Anrede;
import org.example.kalkulationsprogramm.domain.Ansprechpartner;
import org.example.kalkulationsprogramm.domain.Kunde;
import org.example.kalkulationsprogramm.domain.Lieferanten;
import org.example.kalkulationsprogramm.domain.Projekt;
import org.example.kalkulationsprogramm.dto.Email.EmailKiBezug;
import org.example.kalkulationsprogramm.repository.AnfrageRepository;
import org.example.kalkulationsprogramm.repository.KundeAnsprechpartnerRepository;
import org.example.kalkulationsprogramm.repository.KundeRepository;
import org.example.kalkulationsprogramm.repository.LieferantAnsprechpartnerRepository;
import org.example.kalkulationsprogramm.repository.LieferantenRepository;
import org.example.kalkulationsprogramm.repository.MitarbeiterRepository;
import org.example.kalkulationsprogramm.repository.ProjektRepository;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Liest zum {@link EmailKiBezug} die bekannten Namen und Daten, die die KI nur als Beispielwerte sehen soll. Eigene kurze
 * Transaktion, die vor dem KI-Aufruf endet; heraus kommen nur einfache Werte, keine Entities. Unbekannte IDs zählen nicht.
 */
@Component
@RequiredArgsConstructor
public class BezugsdatenLader {

    private static final int MAX_ANSPRECHPARTNER = 200;
    /** Zu so vielen Empfängern werden Kunden und Lieferanten gesucht. */
    private static final int MAX_ADRESSEN_GESUCHT = 10;
    private static final int MAX_TREFFER = 20;

    private final ProjektRepository projekte;
    private final AnfrageRepository anfragen;
    private final KundeRepository kunden;
    private final KundeAnsprechpartnerRepository kundenAnsprechpartner;
    private final LieferantenRepository lieferanten;
    private final LieferantAnsprechpartnerRepository ansprechpartner;
    private final MitarbeiterRepository mitarbeiter;

    /** @param bezug bereits geprüft ({@link EmailKiBezug#geprueft}) */
    @Transactional(readOnly = true)
    public Angabensammler lade(EmailKiBezug bezug) {
        Angabensammler ziel = new Angabensammler();
        Set<Long> kundenIds = new LinkedHashSet<>();
        if (bezug.kundeId() != null) {
            kunden.findById(bezug.kundeId()).ifPresent(k -> kunde(k, ziel, kundenIds));
        }
        if (bezug.projektId() != null) {
            projekte.findById(bezug.projektId()).ifPresent(p -> projekt(p, ziel, kundenIds));
        }
        if (bezug.anfrageId() != null) {
            anfragen.findById(bezug.anfrageId()).ifPresent(a -> anfrage(a, ziel, kundenIds));
        }
        Angabensammler empfaenger = new Angabensammler();
        bezug.adressen().forEach(adresse -> Namenssuche.adressen(adresse, empfaenger));
        ziel.uebernimm(empfaenger, a -> true);
        List<String> adressen = empfaenger.angaben().stream().filter(a -> a.art() == Angabe.Art.MAIL).map(a -> a.echt().toLowerCase(Locale.ROOT))
                .distinct().limit(MAX_ADRESSEN_GESUCHT).toList();
        if (!adressen.isEmpty()) {
            kunden.findeZuAdressen(adressen).stream().limit(MAX_TREFFER).forEach(k -> kunde(k, ziel, kundenIds));
        }
        ansprechpartnerDerKunden(kundenIds, ziel);
        lieferanten(bezug.lieferantId(), adressen, ziel);
        for (Object[] name : mitarbeiter.findeNamen()) {
            ziel.person((String) name[0], (String) name[1]);
        }
        return ziel;
    }

    private static void kunde(Kunde k, Angabensammler ziel, Set<Long> kundenIds) {
        kundenIds.add(k.getId());
        if (k.getAnrede() == Anrede.FIRMA) {
            ziel.firma(k.getName());
        } else {
            ziel.stammname(k.getName(), k.getAnrede() == Anrede.HERR, k.getAnrede() == Anrede.FRAU);
        }
        ziel.strasse(k.getStrasse());
        ziel.ort(k.getPlz(), k.getOrt());
        ziel.telefon(k.getTelefon());
        ziel.telefon(k.getMobiltelefon());
        ziel.nummer(k.getKundennummer());
        ziel.nummer(k.getLeitwegId());
        ziel.ustId(k.getUstIdNr());
        k.getKundenEmails().forEach(ziel::mail);
    }

    /** Alle Ansprechpartner der gefundenen Kunden in einer Abfrage. */
    private void ansprechpartnerDerKunden(Set<Long> kundenIds, Angabensammler ziel) {
        if (kundenIds.isEmpty()) {
            return;
        }
        kundenAnsprechpartner.findeFuerKunden(kundenIds, Pageable.ofSize(MAX_ANSPRECHPARTNER)).forEach(person -> {
            if (person.getVorname() == null) {
                // Umgezogene Alteinträge haben den ganzen Namen im Nachnamen („Frau Erika Musterfrau“): zerlegen.
                ziel.stammname(person.getNachname(), person.getAnrede() == Anrede.HERR, person.getAnrede() == Anrede.FRAU);
                kontaktdaten(person, ziel);
            } else {
                person(person, ziel);
            }
        });
    }

    private static void projekt(Projekt p, Angabensammler ziel, Set<Long> kundenIds) {
        ziel.bauvorhaben(p.getBauvorhaben());
        ziel.nummer(p.getAuftragsnummer());
        ziel.strasse(p.getStrasse());
        ziel.ort(p.getPlz(), p.getOrt());
        p.getKundenEmails().forEach(ziel::mail);
        if (p.getKundenId() != null) {
            kunde(p.getKundenId(), ziel, kundenIds);
        }
    }

    private static void anfrage(Anfrage a, Angabensammler ziel, Set<Long> kundenIds) {
        ziel.bauvorhaben(a.getBauvorhaben());
        ziel.nummer(a.getAnfragenummer());
        ziel.strasse(a.getProjektStrasse());
        ziel.ort(a.getProjektPlz(), a.getProjektOrt());
        a.getKundenEmails().forEach(ziel::mail);
        if (a.getKunde() != null) {
            kunde(a.getKunde(), ziel, kundenIds);
        }
        if (a.getProjekt() != null) {
            projekt(a.getProjekt(), ziel, kundenIds);
        }
    }

    /** Der genannte Lieferant und die zu den Adressen; Mailadressen und Ansprechpartner kommen für alle in je einer Abfrage. */
    private void lieferanten(Long lieferantId, List<String> adressen, Angabensammler ziel) {
        Map<Long, Lieferanten> gefunden = new LinkedHashMap<>();
        if (lieferantId != null) {
            lieferanten.findById(lieferantId).ifPresent(l -> gefunden.put(l.getId(), l));
        }
        if (!adressen.isEmpty()) {
            lieferanten.findeZuAdressen(adressen).stream().limit(MAX_TREFFER).forEach(l -> gefunden.putIfAbsent(l.getId(), l));
        }
        if (gefunden.isEmpty()) {
            return;
        }
        List<Long> ids = List.copyOf(gefunden.keySet());
        gefunden.values().forEach(l -> lieferant(l, ziel));
        lieferanten.findeEmailsFuerLieferanten(ids).forEach(zeile -> ziel.mail((String) zeile[1]));
        ansprechpartner.findeFuerLieferanten(ids).stream().limit(MAX_ANSPRECHPARTNER).forEach(person -> person(person, ziel));
    }

    private static void lieferant(Lieferanten l, Angabensammler ziel) {
        ziel.firma(l.getLieferantenname());
        ziel.firma(l.getAliasName());
        ziel.strasse(l.getStrasse());
        ziel.ort(l.getPlz(), l.getOrt());
        ziel.telefon(l.getTelefon());
        ziel.telefon(l.getMobiltelefon());
        ziel.nummer(l.getEigeneKundennummer());
    }

    private static void person(Ansprechpartner person, Angabensammler ziel) {
        ziel.person(person.getVorname(), person.getNachname(), person.getAnrede() == Anrede.HERR, person.getAnrede() == Anrede.FRAU);
        kontaktdaten(person, ziel);
    }

    private static void kontaktdaten(Ansprechpartner person, Angabensammler ziel) {
        ziel.telefon(person.getTelefon());
        ziel.telefon(person.getMobiltelefon());
        ziel.mail(person.getEmail());
    }
}
