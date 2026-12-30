package org.example.kalkulationsprogramm.service.wareneingang;

import java.time.LocalDateTime;
import java.util.UUID;
import java.util.function.Function;
import lombok.RequiredArgsConstructor;
import org.example.kalkulationsprogramm.dto.Seite;
import org.example.kalkulationsprogramm.dto.WareneingangDto;
import org.example.kalkulationsprogramm.repository.LieferungRepository;
import org.example.kalkulationsprogramm.repository.WareneingangKontrolleRepository;
import org.example.kalkulationsprogramm.service.wareneingang.LieferungsPositionen.Vergleich;
import org.example.kalkulationsprogramm.util.LikeMuster;
import org.example.kalkulationsprogramm.util.SeitenAnfrage;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.server.ResponseStatusException;

/** „Ware angekommen“ am Handy: welche Lieferungen offen sind und was in einer stecken sollte. */
@Service
@RequiredArgsConstructor
public class LieferungAbfrage {

    static final int MAX_JE_SEITE = 50;
    /** Ältere Lieferscheine hat längst jemand ausgepackt; sie tauchen nur über die Suche auf. */
    static final int OFFEN_TAGE = 60;
    /** Länger ist keine Nummer und kein Lieferantenname. */
    private static final int MAX_SUCHE = 200;

    private final WareneingangZugriff zugriff;
    private final WareneingangEinstellung einstellung;
    private final LieferungRepository lieferungen;
    private final WareneingangKontrolleRepository kontrollen;
    private final LieferungsPositionen positionen;
    private final LaufendesNachlesen laufend;
    private final TransactionTemplate transaktion;

    /** Antwortet immer, damit die Startseite den Eintrag ausblenden kann. */
    @Transactional(readOnly = true)
    public WareneingangDto.Stand stand(Long mitarbeiterId) {
        boolean erweitert = einstellung.istErweitert();
        boolean darf = zugriff.darfKontrollieren(mitarbeiterId);
        return new WareneingangDto.Stand(erweitert, darf, erweitert && darf ? lieferungen.zaehleOffene(offenSeit()) : 0);
    }

    @Transactional(readOnly = true)
    public Seite<WareneingangDto.Lieferung> liste(Long mitarbeiterId, String suche, int seite, int groesse) {
        zugriff.pruefeRecht(mitarbeiterId);
        zugriff.pruefeEingeschaltet();
        boolean ohneSuche = suche == null || suche.isBlank();
        String muster = ohneSuche ? null : LikeMuster.enthaelt(gekuerzt(suche.strip()));
        return Seite.aus(lieferungen.findeOffene(ohneSuche ? offenSeit() : null, muster,
                SeitenAnfrage.von(seite, groesse, MAX_JE_SEITE, null)), Function.identity());
    }

    /** Übernimmt dabei fehlende Positionen aus der gespeicherten KI-Antwort. */
    public WareneingangDto.LieferungDetail detail(Long mitarbeiterId, Long id) {
        transaktion.executeWithoutResult(s -> pruefe(mitarbeiterId, id));
        // Vor den Positionen: Wird die KI dazwischen fertig, fragt das Handy einmal zu viel statt nie wieder.
        boolean wirdGelesen = laufend.laeuft(id);
        positionen.stelleBereit(id);
        return transaktion.execute(s -> {
            WareneingangDto.Lieferung lieferung = lieferung(id);
            Vergleich vergleich = positionen.vergleiche(id);
            return new WareneingangDto.LieferungDetail(lieferung, vergleich.bestellung(), vergleich.positionen(),
                    kontrollen.findeZuLieferschein(id).map(KontrolleAntwort::kontrolle).orElse(null),
                    PositionenStand.von(vergleich.positionen()), wirdGelesen);
        });
    }

    /**
     * Hat das Handy keine Antwort bekommen, fragt es hier nach. Auch bei ausgeschalteter Kontrolle.
     * Der Satz am 404 ist Pflicht: Nur damit weiß das Handy sicher, dass nichts gespeichert ist.
     *
     * @throws org.springframework.web.server.ResponseStatusException 404, wenn nichts oder von jemand anderem gespeichert
     */
    @Transactional(readOnly = true)
    public WareneingangDto.KontrolleErgebnis vorgang(Long mitarbeiterId, UUID vorgangId) {
        zugriff.pruefeRecht(mitarbeiterId);
        return kontrollen.findeVorgang(mitarbeiterId, vorgangId.toString()).map(KontrolleAntwort::ergebnis).orElseThrow(
                () -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Diese Kontrolle gibt es nicht."));
    }

    private void pruefe(Long mitarbeiterId, Long id) {
        zugriff.pruefeRecht(mitarbeiterId);
        zugriff.pruefeEingeschaltet();
        lieferung(id);
    }

    private WareneingangDto.Lieferung lieferung(Long id) {
        return lieferungen.findeLieferung(id).orElseThrow(WareneingangZugriff::nichtGefunden);
    }

    static LocalDateTime offenSeit() {
        return LocalDateTime.now().minusDays(OFFEN_TAGE);
    }

    private static String gekuerzt(String suche) {
        return suche.length() > MAX_SUCHE ? suche.substring(0, MAX_SUCHE) : suche;
    }
}
