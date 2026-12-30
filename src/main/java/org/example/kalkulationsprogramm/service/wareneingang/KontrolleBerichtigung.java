package org.example.kalkulationsprogramm.service.wareneingang;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.example.kalkulationsprogramm.domain.Mitarbeiter;
import org.example.kalkulationsprogramm.domain.ReklamationStatus;
import org.example.kalkulationsprogramm.domain.WareneingangErgebnis;
import org.example.kalkulationsprogramm.domain.WareneingangKontrolle;
import org.example.kalkulationsprogramm.domain.WareneingangMangel;
import org.example.kalkulationsprogramm.domain.WareneingangPosition;
import org.example.kalkulationsprogramm.domain.WareneingangVerlaufArt;
import org.example.kalkulationsprogramm.dto.WareneingangBueroDto.BerichtigungEingabe;
import org.example.kalkulationsprogramm.dto.WareneingangBueroDto.PositionBerichtigung;
import org.example.kalkulationsprogramm.repository.MitarbeiterRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

/**
 * Das Büro berichtigt, was am Handy falsch eingegeben wurde. Jeder alte Wert steht danach mit dem Grund im Verlauf, und
 * die Reklamation passt wieder zu den Mängeln.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class KontrolleBerichtigung {

    private final KontrolleSperre sperre;
    private final MitarbeiterRepository mitarbeiter;
    private final MangelReklamation reklamation;
    private final WareneingangVerlaufBuch verlauf;

    /** Eine geprüfte Eingabe zu ihrer Position. */
    private record Aenderung(WareneingangPosition position, BigDecimal angekommen, WareneingangMangel mangel,
                             String bemerkung) {

        /** „angekommen 8 → 10 Stk“ je geändertem Feld; leer, wenn alles gleich ist. */
        List<String> unterschiede() {
            List<String> texte = new ArrayList<>();
            if (andereMenge()) {
                texte.add("angekommen " + menge(position.getAngekommen(), angekommen == null) + " → "
                        + menge(angekommen, true));
            }
            if (position.getMangel() != mangel) {
                texte.add("Mangel " + text(position.getMangel()) + " → " + text(mangel));
            }
            if (!Objects.equals(position.getBemerkung(), bemerkung)) {
                texte.add("Bemerkung " + zitat(position.getBemerkung()) + " → " + zitat(bemerkung));
            }
            return texte;
        }

        private String menge(BigDecimal menge, boolean mitEinheit) {
            return menge == null ? "nicht angegeben"
                    : MengenText.menge(menge, mitEinheit ? position.getEinheit() : null);
        }

        private static boolean gleich(BigDecimal a, BigDecimal b) {
            return a == null || b == null ? a == b : a.compareTo(b) == 0;
        }

        private static String text(WareneingangMangel mangel) {
            return mangel == null ? "keiner" : mangel.text();
        }

        private static String zitat(String bemerkung) {
            return bemerkung == null ? "keine" : "„" + MengenText.einzeilig(bemerkung) + "“";
        }

        /** Ein neuer Mangel, oder ein bekannter ist doch anders. Eine Bemerkung allein ändert nichts an der Sache. */
        boolean meldetMangel() {
            return mangel != null
                    && (position.getMangel() != mangel || andereMenge());
        }

        boolean andereMenge() {
            return !gleich(position.getAngekommen(), angekommen);
        }

        void uebernimm() {
            position.setAngekommen(angekommen);
            position.setMangel(mangel);
            position.setBemerkung(bemerkung);
            if (mangel == null) {
                position.setReklamation(null);
            }
        }
    }

    /** @param mitarbeiterId steht im Verlauf; der Aufrufer hat das Recht geprüft */
    @Transactional
    public void berichtige(Long lieferungId, Long mitarbeiterId, BerichtigungEingabe eingabe) {
        pruefe(eingabe);
        WareneingangKontrolle kontrolle = sperre.hole(lieferungId, eingabe.version())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND,
                        "Diese Lieferung ist noch nicht kontrolliert."));
        List<Aenderung> aenderungen = aenderungen(kontrolle, eingabe.positionen());
        if (aenderungen.isEmpty()) {
            throw WareneingangZugriff.ungueltig("Du hast nichts geändert.");
        }
        Mitarbeiter von = mitarbeiter.findById(mitarbeiterId).orElseThrow(WareneingangZugriff::nichtGefunden);
        List<WareneingangPosition> gemeldet = aenderungen.stream().filter(Aenderung::meldetMangel)
                .map(Aenderung::position).toList();
        List<WareneingangPosition> neueMengen = aenderungen.stream().filter(Aenderung::andereMenge)
                .map(Aenderung::position).toList();
        boolean hatteOffeneMaengel = !kontrolle.offeneMaengel().isEmpty();
        String grund = MengenText.einzeilig(eingabe.grund());
        for (Aenderung a : aenderungen) {
            verlauf.schreibe(kontrolle, von, WareneingangVerlaufArt.BERICHTIGT,
                    MengenText.gekuerzt(a.position().getBezeichnung()) + ": " + String.join(", ", a.unterschiede())
                            + ". Grund: " + grund);
            a.uebernimm();
        }
        HinweisNachBerichtigung.rechneNeu(kontrolle, neueMengen);
        passeReklamationAn(kontrolle, von, gemeldet, hatteOffeneMaengel);
        log.info("Lieferung {}: Kontrolle {} berichtigt, {} Positionen", lieferungId, kontrolle.getId(),
                aenderungen.size());
    }

    private static void pruefe(BerichtigungEingabe eingabe) {
        if (eingabe == null || eingabe.version() == null) {
            throw WareneingangZugriff.ungueltig("Die Angaben sind unvollständig. Bitte öffne die Lieferung neu.");
        }
        if (KontrollPositionen.leer(eingabe.grund())) {
            throw WareneingangZugriff.ungueltig("Bitte gib den Grund für die Berichtigung an.");
        }
        KontrollPositionen.pruefeLaenge(eingabe.grund(), KontrollPositionen.MAX_TEXT, "Der Grund");
        if (eingabe.positionen() == null || eingabe.positionen().isEmpty()
                || eingabe.positionen().stream().anyMatch(Objects::isNull)) {
            throw WareneingangZugriff.ungueltig("Bitte ändere mindestens eine Position.");
        }
    }

    private static List<Aenderung> aenderungen(WareneingangKontrolle kontrolle, List<PositionBerichtigung> eingaben) {
        Map<Long, WareneingangPosition> nachId = kontrolle.getPositionen().stream()
                .collect(Collectors.toMap(WareneingangPosition::getId, Function.identity()));
        Set<Long> gesehen = new HashSet<>();
        List<Aenderung> ergebnis = new ArrayList<>();
        for (PositionBerichtigung e : eingaben) {
            WareneingangPosition position = nachId.get(e.id());
            if (position == null) {
                throw WareneingangZugriff.ungueltig("Eine Position gehört nicht zu dieser Lieferung.");
            }
            if (!gesehen.add(e.id())) {
                throw WareneingangZugriff.ungueltig("Eine Position kommt doppelt vor. Bitte öffne die Lieferung neu.");
            }
            WareneingangMangel mangel = mangel(e.mangel());
            KontrollPositionen.pruefeMenge(e.angekommen());
            KontrollPositionen.pruefeMangel(mangel, e.angekommen());
            KontrollPositionen.pruefeLaenge(e.bemerkung(), KontrollPositionen.MAX_TEXT, "Die Bemerkung");
            Aenderung aenderung = new Aenderung(position, KontrollPositionen.gerundet(e.angekommen()), mangel,
                    KontrollPositionen.leer(e.bemerkung()) ? null : e.bemerkung().strip());
            if (!aenderung.unterschiede().isEmpty()) {
                ergebnis.add(aenderung);
            }
        }
        return ergebnis;
    }

    private static WareneingangMangel mangel(String name) {
        return name == null ? null : Arrays.stream(WareneingangMangel.values()).filter(m -> m.name().equals(name))
                .findFirst().orElseThrow(() -> WareneingangZugriff.ungueltig("Diesen Mangel gibt es nicht."));
    }

    /**
     * Eine geschlossene Reklamation bleibt, wie sie ist. Kommt danach ein Mangel dazu oder ist ein geklärter doch
     * anders, braucht er eine eigene, sonst erfährt ihn niemand. Eine offene ohne Mangel hat jemand auf der
     * Lieferantenseite geöffnet; die schließt nur, wer sie geöffnet hat.
     */
    private void passeReklamationAn(WareneingangKontrolle kontrolle, Mitarbeiter von,
                                    List<WareneingangPosition> gemeldet, boolean hatteOffeneMaengel) {
        kontrolle.setErgebnis(kontrolle.getPositionen().stream().anyMatch(p -> p.getMangel() != null)
                ? WareneingangErgebnis.MANGEL : WareneingangErgebnis.PASST);
        if (!kontrolle.hatOffeneReklamation()) {
            if (!gemeldet.isEmpty()) {
                reklamation.legeAn(kontrolle, gemeldet, von);
                kontrolle.vergissKlaerung();
                schreibe(kontrolle, von, "angelegt.");
            }
            return;
        }
        kontrolle.ordneZu(gemeldet);
        if (!kontrolle.offeneMaengel().isEmpty()) {
            reklamation.schreibeNeu(kontrolle);
        } else if (hatteOffeneMaengel) {
            kontrolle.getReklamation().setStatus(ReklamationStatus.STORNIERT);
            schreibe(kontrolle, von, "storniert, es ist kein offener Mangel mehr übrig.");
        }
    }

    private void schreibe(WareneingangKontrolle kontrolle, Mitarbeiter von, String was) {
        verlauf.schreibe(kontrolle, von, WareneingangVerlaufArt.REKLAMATION,
                WareneingangVerlaufBuch.reklamation(kontrolle.getReklamation()) + " " + was);
    }
}
