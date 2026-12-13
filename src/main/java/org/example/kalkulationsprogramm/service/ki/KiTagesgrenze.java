package org.example.kalkulationsprogramm.service.ki;

import java.time.Clock;
import java.time.LocalDate;
import java.util.EnumSet;
import java.util.Set;

import org.example.kalkulationsprogramm.dto.Ki.KiEinstellungenDto;
import org.example.kalkulationsprogramm.repository.KiTagesverbrauchRepository;
import org.example.kalkulationsprogramm.service.SystemSettingsService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import lombok.RequiredArgsConstructor;

/**
 * Tagesgrenze für KI-Funktionen, die ohne Zutun eines Menschen laufen (heute nur
 * {@link KiFunktion#SPAM_PRUEFUNG}). Die Grenze steht in {@code system_setting} unter
 * {@code ai.funktion.<funktion>.tageslimit} (Standard 200, erlaubt 0–5000; 0 = nie fragen). Gezählt
 * wird je deutschem Kalendertag in {@code ki_tagesverbrauch}; ist die Grenze erreicht, wird die KI
 * bis Mitternacht nicht mehr gefragt.
 */
@Service
@RequiredArgsConstructor
public class KiTagesgrenze {

    public static final int STANDARD = 200;
    public static final int HOECHSTENS = 5000;
    static final String FALSCHE_ZAHL = "Bitte eine ganze Zahl zwischen 0 und 5000 eingeben.";
    static final String KEINE_GRENZE = "Für diese Funktion gibt es keine Tagesgrenze.";

    private static final Set<KiFunktion> MIT_GRENZE = EnumSet.of(KiFunktion.SPAM_PRUEFUNG);

    private final SystemSettingsService settings;
    private final KiTagesverbrauchRepository verbrauch;
    private final Clock uhr;

    /** @return die Grenze oder {@code null}, wenn die Funktion keine hat */
    public Integer tageslimit(KiFunktion funktion) {
        if (!MIT_GRENZE.contains(funktion)) {
            return null;
        }
        String gespeichert = settings.get(KiEinstellungen.funktionEinstellung(funktion, "tageslimit"), null);
        if (gespeichert == null) {
            return STANDARD;
        }
        try {
            int wert = Integer.parseInt(gespeichert.strip());
            return gueltig(wert) ? wert : STANDARD;
        } catch (NumberFormatException e) {
            return STANDARD;
        }
    }

    /** @throws IllegalArgumentException mit dem Satz für die Oberfläche */
    @Transactional
    public void setzeTageslimit(KiFunktion funktion, Integer tageslimit) {
        if (!MIT_GRENZE.contains(funktion)) {
            throw new IllegalArgumentException(KEINE_GRENZE);
        }
        if (tageslimit == null || !gueltig(tageslimit)) {
            throw new IllegalArgumentException(FALSCHE_ZAHL);
        }
        settings.save(KiEinstellungen.funktionEinstellung(funktion, "tageslimit"), String.valueOf(tageslimit),
                "Höchstens so viele KI-Aufrufe am Tag für: " + funktion.bezeichnung());
    }

    /** @return Aufrufe heute oder {@code null}, wenn die Funktion keine Grenze hat */
    public Integer heuteVerbraucht(KiFunktion funktion) {
        if (!MIT_GRENZE.contains(funktion)) {
            return null;
        }
        return verbrauch.anzahlAm(funktion.name(), heute()).orElse(0);
    }

    /**
     * Zählt einen Aufruf, solange die Grenze nicht erreicht ist. Atomar, auch bei gleichzeitigen Aufrufen.
     *
     * @return {@code true}, wenn die KI gefragt werden darf
     */
    public boolean reserviere(KiFunktion funktion) {
        Integer grenze = tageslimit(funktion);
        if (grenze == null || grenze <= 0) {
            return false;
        }
        return verbrauch.reserviere(funktion.name(), heute(), grenze);
    }

    /** Summe der Aufrufe der letzten {@code tage} Tage, heute eingeschlossen. */
    public long verbrauchDerLetztenTage(KiFunktion funktion, int tage) {
        return verbrauch.summeAb(funktion.name(), heute().minusDays(tage - 1L));
    }

    /** Trägt Grenze und heutigen Verbrauch in den Einstellungs-Stand ein (nur bei Funktionen mit Grenze). */
    public KiEinstellungenDto ergaenze(KiEinstellungenDto stand) {
        return new KiEinstellungenDto(stand.anbieter(), stand.ersatzErlaubt(), stand.verschluesselungBereit(),
                stand.anbieterListe(), stand.funktionen().stream().map(this::ergaenze).toList());
    }

    private KiEinstellungenDto.Funktion ergaenze(KiEinstellungenDto.Funktion f) {
        KiFunktion funktion = MIT_GRENZE.stream()
                .filter(kandidat -> kandidat.name().equals(f.funktion()))
                .findFirst().orElse(null);
        if (funktion == null) {
            return f;
        }
        return new KiEinstellungenDto.Funktion(f.funktion(), f.name(), f.braucht(), f.status(), f.anbieter(),
                f.anbieterName(), f.modell(), f.hinweis(), f.eigeneWahl(), f.brauchtZustimmung(), f.zugestimmt(),
                tageslimit(funktion), heuteVerbraucht(funktion));
    }

    private LocalDate heute() {
        return LocalDate.now(uhr);
    }

    private static boolean gueltig(int wert) {
        return wert >= 0 && wert <= HOECHSTENS;
    }
}
