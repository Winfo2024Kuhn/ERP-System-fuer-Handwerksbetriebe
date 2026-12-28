package org.example.kalkulationsprogramm.service.anfragezugang;

import java.util.Locale;

import org.example.kalkulationsprogramm.domain.Anfrage;
import org.example.kalkulationsprogramm.util.DruckTextBegrenzung;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import jakarta.annotation.PostConstruct;
import lombok.extern.slf4j.Slf4j;

/**
 * Einstellungen für den Freigabe-Dienst ({@code anfrage.zugang.*}). Fehlt Adresse, Schlüssel oder Stichwort,
 * ist die Funktion aus und in der Oberfläche nicht zu sehen.
 */
@Slf4j
@Component
class AnfrageZugangEinstellungen {

    private static final String VORGABE_BEZEICHNUNG = "Zugang";
    private static final int MAX_BEZEICHNUNG = 40;

    private final String adresse;
    private final String schluessel;
    private final String stichwort;
    private final String bezeichnung;

    AnfrageZugangEinstellungen(@Value("${anfrage.zugang.base-url:}") String adresse,
            @Value("${anfrage.zugang.api-key:}") String schluessel,
            @Value("${anfrage.zugang.stichwort:}") String stichwort,
            @Value("${anfrage.zugang.bezeichnung:}") String bezeichnung) {
        this.adresse = adresse.strip();
        this.schluessel = schluessel.strip();
        this.stichwort = stichwort.strip().toLowerCase(Locale.ROOT);
        String wort = DruckTextBegrenzung.begrenze(bezeichnung, MAX_BEZEICHNUNG);
        this.bezeichnung = wort == null ? VORGABE_BEZEICHNUNG : wort;
    }

    @PostConstruct
    void warneBeiHalberEinrichtung() {
        boolean etwasDa = !adresse.isEmpty() || !schluessel.isEmpty() || !stichwort.isEmpty();
        if (etwasDa && !eingerichtet()) {
            log.warn("Freigabe-Dienst ist aus: anfrage.zugang.base-url, api-key und stichwort müssen alle gesetzt sein.");
        }
    }

    /** Eingerichtet und das Stichwort steht im Titel der Anfrage (Groß-/Kleinschreibung egal). */
    boolean giltFuer(Anfrage anfrage) {
        String titel = anfrage.getBauvorhaben();
        return eingerichtet() && titel != null && titel.toLowerCase(Locale.ROOT).contains(stichwort);
    }

    private boolean eingerichtet() {
        return !adresse.isEmpty() && !schluessel.isEmpty() && !stichwort.isEmpty();
    }

    String adresse() {
        return adresse;
    }

    String schluessel() {
        return schluessel;
    }

    /** Wort für Knopf und Notiz, z. B. „Demo“. */
    String bezeichnung() {
        return bezeichnung;
    }
}
