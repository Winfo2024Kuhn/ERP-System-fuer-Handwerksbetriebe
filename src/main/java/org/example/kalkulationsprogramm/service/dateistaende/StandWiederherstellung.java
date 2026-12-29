package org.example.kalkulationsprogramm.service.dateistaende;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.Optional;

import org.example.kalkulationsprogramm.domain.DateiStaende;
import org.example.kalkulationsprogramm.domain.DateiStand;
import org.example.kalkulationsprogramm.domain.DateiStandAnlass;
import org.example.kalkulationsprogramm.repository.DateiStandRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

import lombok.RequiredArgsConstructor;

/**
 * Holt einen früheren Stand in den Datei-Ordner zurück, in zwei Transaktionen: Erst wird der aktuelle Inhalt gesichert,
 * dann die Datei ersetzt. Es ist immer nur ein Platz frei, und die Datei eines verdrängten Standes darf erst nach dem
 * Commit überschrieben werden. Damit der gewünschte Stand dazwischen nicht verloren geht, ist er beim ersten Schritt
 * vor dem Verdrängen geschützt.
 */
@Service
@RequiredArgsConstructor
public class StandWiederherstellung {

    private final Planungsdokumente planungsdokumente;
    private final Planungsordner planungsordner;
    private final StaendeSperre sperre;
    private final StandSicherung sicherung;
    private final StaendeVerwaltung verwaltung;
    private final StaendeAblage ablage;
    private final PlattenPlatz plattenPlatz;
    private final DateiKopie dateiKopie;
    private final StandDatei standDatei;
    private final DateiStandRepository staende;
    private final TransactionTemplate transaktion;

    public void stelleWiederHer(String dateiname, Long standId) {
        String name = planungsdokumente.finde(dateiname).dateiname();
        // Der Fehler wird erst nach dem Commit gemeldet, sonst ginge der Vermerk am Kopfsatz verloren.
        transaktion.execute(status -> sichereAktuellenInhalt(name, standId)).sonstFehler();
        try {
            transaktion.executeWithoutResult(status -> ersetze(name, standId));
        } finally {
            verwaltung.raeumeAuf(name);
        }
    }

    private StandSicherung.Ergebnis sichereAktuellenInhalt(String name, Long standId) {
        DateiStaende kopf = sperreEingeschaltete(name);
        finde(name, standId);
        Path datei = planungsordner.datei(name);
        if (liesGeschlossene(datei).istGeprueft(kopf) && standDatei.istHeil(name, neuester(kopf))) {
            return StandSicherung.Ergebnis.UNVERAENDERT;
        }
        return sicherung.sichere(kopf, DateiStandAnlass.VOR_WIEDERHERSTELLEN, standId);
    }

    private void ersetze(String name, Long standId) {
        DateiStaende kopf = sperreEingeschaltete(name);
        DateiStand stand = finde(name, standId);
        Path datei = planungsordner.datei(name);
        Dateizustand vorher = liesGeschlossene(datei);
        if (!vorher.istGeprueft(kopf)) {
            throw StaendeFehler.geradeGeaendert();
        }
        if (neuester(kopf).getPruefsumme().equals(stand.getPruefsumme())) {
            return; // Die Datei hat schon genau diesen Inhalt
        }
        Path neu = Planungsordner.zwischendatei(datei);
        try {
            try {
                bereiteVor(kopf, stand, datei, neu);
                if (!vorher.equals(liesGeschlossene(datei))) {
                    throw StaendeFehler.geradeGeaendert();
                }
                Files.move(neu, datei, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
            } finally {
                Files.deleteIfExists(neu);
            }
        } catch (IOException e) {
            throw StaendeFehler.nichtErsetzbar();
        }
    }

    /** Legt den Inhalt neben die Datei und trägt ihn als neuesten Stand ein; die Datei selbst bleibt unberührt. */
    private void bereiteVor(DateiStaende kopf, DateiStand stand, Path datei, Path neu) throws IOException {
        String name = kopf.getDateiname();
        if (!plattenPlatz.reichtFuer(ablage.ordner(name), stand.getDateigroesse())
                || !plattenPlatz.reichtFuer(datei.getParent(), stand.getDateigroesse())) {
            throw StaendeFehler.keinPlatz();
        }
        try {
            if (!dateiKopie.kopiere(ablage.platz(name, stand.getPlatz()), neu).equals(stand.getPruefsumme())) {
                throw StaendeFehler.standBeschaedigt();
            }
        } catch (NoSuchFileException e) {
            throw StaendeFehler.standBeschaedigt();
        }
        Dateizustand zustand = Dateizustand.lies(neu).orElseThrow(StaendeFehler::nichtErsetzbar);
        Path fuerAblage = ablage.zwischendatei(name);
        try {
            String pruefsumme = dateiKopie.kopiere(neu, fuerAblage);
            sicherung.lege(kopf, fuerAblage, pruefsumme, zustand, DateiStandAnlass.WIEDERHERGESTELLT, null);
        } finally {
            Files.deleteIfExists(fuerAblage);
        }
    }

    private DateiStand neuester(DateiStaende kopf) {
        return staende.findByDateiStaendeIdOrderByIdDesc(kopf.getId()).getFirst();
    }

    private DateiStaende sperreEingeschaltete(String name) {
        return sperre.sperre(name).filter(DateiStaende::isAktiv).orElseThrow(StaendeFehler::standUnbekannt);
    }

    private DateiStand finde(String name, Long standId) {
        return staende.findStand(standId, name).orElseThrow(StaendeFehler::standUnbekannt);
    }

    private static Dateizustand liesGeschlossene(Path datei) {
        Planungsordner.geoeffnetIn(datei).ifPresent(programm -> {
            throw StaendeFehler.nochOffen(programm);
        });
        try {
            Optional<Dateizustand> zustand = Dateizustand.lies(datei);
            return zustand.orElseThrow(StaendeFehler::dateiFehlt);
        } catch (IOException e) {
            throw StaendeFehler.nichtLesbar();
        }
    }
}
