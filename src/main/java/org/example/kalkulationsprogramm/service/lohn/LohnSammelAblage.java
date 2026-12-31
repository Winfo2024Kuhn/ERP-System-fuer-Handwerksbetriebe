package org.example.kalkulationsprogramm.service.lohn;

import java.math.BigDecimal;
import java.time.Clock;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.example.kalkulationsprogramm.domain.Lohnabrechnung;
import org.example.kalkulationsprogramm.domain.Mitarbeiter;
import org.example.kalkulationsprogramm.dto.LohnabrechnungDto;
import org.example.kalkulationsprogramm.exception.UngueltigeEingabeException;
import org.example.kalkulationsprogramm.repository.LohnabrechnungRepository;
import org.example.kalkulationsprogramm.repository.MitarbeiterRepository;
import org.example.kalkulationsprogramm.service.lohn.LohnSammelZuordnungen.Eintrag;
import org.example.kalkulationsprogramm.service.lohn.LohnabrechnungEingaben.LohnPdf;
import org.example.kalkulationsprogramm.service.lohn.LohnabrechnungEingaben.OffenePdf;
import org.example.kalkulationsprogramm.service.pdf.PdfSeitenAuswahl;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;

import lombok.RequiredArgsConstructor;
import tools.jackson.databind.ObjectMapper;

/**
 * „Sammel-PDF zuordnen“ speichern: Aus einer Sammel-PDF bekommt jeder zugeordnete Mitarbeiter seine
 * eigene, zugeschnittene PDF und seinen Bruttolohn für den Monat – eingetragen wie beim Nachtragen
 * ({@link LohnabrechnungNachtrag#trageEin}: Status {@code VON_HAND}, Abrechnung ohne Bruttolohn wird
 * ergänzt, Vermerk „Kein Lohn“ entfällt).
 *
 * <p>Alles oder nichts, in einer Transaktion: Erst wird alles geprüft (Monat, Zuordnung, Mitarbeiter,
 * Seiten, Bruttolohn, PDF, Überschneidungen, schon vorhandene Abrechnungen), dann gespeichert. Scheitert
 * eine Zuordnung, wird nichts gespeichert und jede neu abgelegte Datei wieder gelöscht. Die PDF wird
 * einmal geöffnet und für alle Zuordnungen daraus geschnitten.</p>
 */
@Service
@RequiredArgsConstructor
public class LohnSammelAblage {

    private final MitarbeiterRepository mitarbeiterRepository;
    private final LohnabrechnungRepository lohnabrechnungRepository;
    private final LohnabrechnungNachtrag nachtrag;
    private final LohnabrechnungDateiablage dateiablage;
    private final LohnabrechnungAnzeige anzeige;
    private final ObjectMapper objectMapper;
    private final Clock clock;

    /** Eine geprüfte Zuordnung. */
    private record Geprueft(Mitarbeiter mitarbeiter, BigDecimal brutto, List<Integer> seiten) {
    }

    /**
     * @param zuordnungen JSON-Text {@code [{"mitarbeiterId", "seiten", "bruttolohn"}]}, 1–200 Einträge
     * @return die gespeicherten Abrechnungen in der Reihenfolge der Zuordnung
     */
    @Transactional
    public List<LohnabrechnungDto> ablegen(MultipartFile datei, Integer jahr, Integer monat, String zuordnungen) {
        LohnMonatEingabe.pruefeMonat(jahr, monat);
        if (datei == null || datei.isEmpty()) {
            throw new UngueltigeEingabeException(LohnabrechnungEingaben.KEINE_PDF);
        }
        LohnMonatEingabe.nichtInDerZukunft(jahr, monat, clock);
        List<Eintrag> eintraege = LohnSammelZuordnungen.lies(zuordnungen, objectMapper);
        Map<Long, Mitarbeiter> personen = personen(eintraege);
        List<BigDecimal> brutto = pruefeZeilen(eintraege, personen);

        try (OffenePdf pdf = LohnabrechnungEingaben.oeffne(datei)) {
            List<Geprueft> geprueft = pruefeSeiten(eintraege, personen, brutto, pdf.seitenGesamt());
            pruefeKeineVorhanden(geprueft, jahr, monat);
            return speichere(geprueft, pdf, jahr, monat);
        }
    }

    private Map<Long, Mitarbeiter> personen(List<Eintrag> eintraege) {
        Set<Long> ids = new HashSet<>();
        eintraege.forEach(e -> ids.add(e.mitarbeiterId()));
        Map<Long, Mitarbeiter> personen = new HashMap<>();
        mitarbeiterRepository.findAllById(ids).stream()
                .filter(LohnabrechnungNachtrag::kannLohnHaben)
                .forEach(m -> personen.put(m.getId(), m));
        if (!personen.keySet().containsAll(ids)) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, LohnabrechnungNachtrag.MITARBEITER_FEHLT);
        }
        return personen;
    }

    /** Doppelte Mitarbeiter, leere Seiten und Bruttolohn je Zeile; liefert die geprüften Beträge. */
    private static List<BigDecimal> pruefeZeilen(List<Eintrag> eintraege, Map<Long, Mitarbeiter> personen) {
        Set<Long> gesehen = new HashSet<>();
        List<BigDecimal> brutto = new ArrayList<>();
        for (Eintrag e : eintraege) {
            String name = LohnMonatEingabe.personName(personen.get(e.mitarbeiterId()));
            if (!gesehen.add(e.mitarbeiterId())) {
                throw new UngueltigeEingabeException(name + " ist zweimal in der Liste.");
            }
            if (e.seiten() == null || e.seiten().isBlank()) {
                throw new UngueltigeEingabeException("Bitte für " + name + " die Seiten angeben.");
            }
            brutto.add(LohnabrechnungEingaben.gueltigerBrutto(e.bruttolohn()));
        }
        return brutto;
    }

    /** Seitenangaben gegen die PDF; keine Seite darf zwei Mitarbeitern gehören. */
    private static List<Geprueft> pruefeSeiten(List<Eintrag> eintraege, Map<Long, Mitarbeiter> personen,
            List<BigDecimal> brutto, int seitenGesamt) {
        Set<Integer> vergeben = new HashSet<>();
        List<Geprueft> geprueft = new ArrayList<>();
        for (int i = 0; i < eintraege.size(); i++) {
            Eintrag e = eintraege.get(i);
            List<Integer> seiten = PdfSeitenAuswahl.lies(e.seiten(), seitenGesamt);
            for (int seite : seiten) {
                if (!vergeben.add(seite)) {
                    throw new UngueltigeEingabeException("Seite " + seite + " ist zwei Mitarbeitern zugeordnet.");
                }
            }
            geprueft.add(new Geprueft(personen.get(e.mitarbeiterId()), brutto.get(i), seiten));
        }
        return geprueft;
    }

    /** 409 mit allen Namen, die im Monat schon eine Abrechnung mit Bruttolohn haben. */
    private void pruefeKeineVorhanden(List<Geprueft> geprueft, int jahr, int monat) {
        List<Long> ids = geprueft.stream().map(g -> g.mitarbeiter().getId()).toList();
        Set<Long> vorhanden = new HashSet<>(lohnabrechnungRepository.mitarbeiterIdsMitBrutto(jahr, monat, ids));
        List<String> namen = geprueft.stream()
                .filter(g -> vorhanden.contains(g.mitarbeiter().getId()))
                .map(g -> LohnMonatEingabe.personName(g.mitarbeiter()))
                .toList();
        if (!namen.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Für " + aufzaehlung(namen) + " gibt es im "
                    + LohnMonatEingabe.monatJahr(jahr, monat) + " schon eine Lohnabrechnung.");
        }
    }

    private List<LohnabrechnungDto> speichere(List<Geprueft> geprueft, OffenePdf pdf, int jahr, int monat) {
        List<String> neueDateien = new ArrayList<>();
        List<Lohnabrechnung> gespeichert = new ArrayList<>();
        try {
            for (Geprueft g : geprueft) {
                LohnPdf teil = new LohnPdf(pdf.seiten(g.seiten()), pdf.anzeigeName(), pdf.seitenGesamt());
                LohnabrechnungNachtrag.Eingetragen eingetragen =
                        nachtrag.trageEin(g.mitarbeiter(), jahr, monat, g.brutto(), teil);
                if (eingetragen.neueDatei() != null) {
                    neueDateien.add(eingetragen.neueDatei());
                }
                gespeichert.add(eingetragen.abrechnung());
            }
        } catch (RuntimeException e) {
            neueDateien.forEach(dateiablage::loesche);
            throw e;
        }
        return anzeige.dtos(gespeichert);
    }

    /** „Max Mustermann“, „Max Mustermann und Erika Musterfrau“, „A, B und C“. */
    static String aufzaehlung(List<String> namen) {
        if (namen.size() == 1) {
            return namen.get(0);
        }
        return String.join(", ", namen.subList(0, namen.size() - 1)) + " und " + namen.get(namen.size() - 1);
    }
}
