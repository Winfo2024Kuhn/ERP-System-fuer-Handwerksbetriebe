package org.example.kalkulationsprogramm.service.dokumentbetrag;

import java.math.BigDecimal;
import java.util.EnumSet;
import java.util.LinkedHashSet;
import java.util.Set;

import org.example.kalkulationsprogramm.domain.AusgangsGeschaeftsDokument;
import org.example.kalkulationsprogramm.domain.AusgangsGeschaeftsDokumentTyp;
import org.example.kalkulationsprogramm.domain.ProjektGeschaeftsdokument;
import org.example.kalkulationsprogramm.repository.AusgangsGeschaeftsDokumentRepository;
import org.example.kalkulationsprogramm.repository.FrontendUserProfileRepository;
import org.example.kalkulationsprogramm.repository.ProjektDokumentRepository;
import org.example.kalkulationsprogramm.service.AusgangsGeschaeftsDokumentAuditService;
import org.example.kalkulationsprogramm.service.DokumentBetragsvorzeichen;
import org.example.kalkulationsprogramm.service.projektpreis.ProjektpreisService;
import org.example.kalkulationsprogramm.service.steuer.SteuerRechnung;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.json.JsonMapper;

/**
 * Einmaliger Korrekturlauf (Admin, {@code POST /api/admin/projekte/rabatt-betraege-korrigieren}):
 * rechnet bei Bestandsdokumenten mit Rabatt den gespeicherten Betrag aus den Positionen neu,
 * zieht den Offenen Posten nach, schreibt den GoBD-Verlauf und rechnet die Auftragspreise der
 * betroffenen Projekte neu ({@link ProjektpreisService}).
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class RabattKorrekturlauf {

    private static final ObjectMapper MAPPER = JsonMapper.builderWithJackson2Defaults().build();

    private final AusgangsGeschaeftsDokumentRepository dokumentRepository;
    private final ProjektDokumentRepository projektDokumentRepository;
    private final FrontendUserProfileRepository frontendUserProfileRepository;
    private final AusgangsGeschaeftsDokumentAuditService auditService;
    private final ProjektpreisService projektpreisService;

    /**
     * Dokumenttypen, deren {@code betragNetto} sich direkt aus den Positionen ergibt
     * und daher aus {@code positionenJson} nachgerechnet werden darf.
     *
     * <p>Bewusst NICHT enthalten:
     * {@code ABSCHLAGSRECHNUNG} (Betrag gibt der Benutzer frei vor),
     * {@code SCHLUSSRECHNUNG} (Betrag ist die Summe ihrer Positionen MINUS der
     * bereits gestellten Rechnungen) und {@code STORNO} (Betrag ist das negierte
     * Original). Wer einen dieser Typen ergaenzt, laesst den Korrekturlauf
     * festgeschriebene Belege umschreiben — bei der Schlussrechnung um die volle
     * Summe der Vorrechnungen zu hoch.</p>
     */
    private static final Set<AusgangsGeschaeftsDokumentTyp> POSITIONSABGELEITETE_TYPEN = EnumSet.of(
            AusgangsGeschaeftsDokumentTyp.ANGEBOT,
            AusgangsGeschaeftsDokumentTyp.NACHTRAGSANGEBOT,
            AusgangsGeschaeftsDokumentTyp.AUFTRAGSBESTAETIGUNG,
            AusgangsGeschaeftsDokumentTyp.RECHNUNG,
            AusgangsGeschaeftsDokumentTyp.TEILRECHNUNG,
            AusgangsGeschaeftsDokumentTyp.GUTSCHRIFT);

    /**
     * Rechnet bei Bestandsdokumenten mit Rabatt den {@code betragNetto} aus
     * {@code positionenJson} neu.
     *
     * <p>Hintergrund: Der Dokument-Pauschalrabatt ({@code globalRabatt}) lag nur als
     * Metadatum in {@code positionenJson} und floss nie in den gespeicherten
     * {@code betragNetto}. Editor-Footer und PDF rechneten ihn heraus, alles andere —
     * Projekt-Dokumentliste, Offene Posten, Projekt-Bruttopreis und die
     * Rechnungs-E-Mail — zeigte den unrabattierten Betrag. Dokumente, die seit dem Fix
     * gespeichert wurden, sind bereits korrekt; dieser Lauf holt den Altbestand nach.</p>
     *
     * <p><strong>GoBD:</strong> Der Lauf fasst bewusst auch gebuchte Dokumente an, weil
     * sonst genau die festgeschriebenen Rechnungen falsch blieben. Jede Korrektur wird
     * als {@code GEAENDERT} mit Begruendung in den Audit-Trail geschrieben, ist also
     * nachvollziehbar. Angefasst wird nur, was tatsaechlich einen Rabatt traegt und wo
     * der nachgerechnete Betrag vom gespeicherten abweicht — alles andere bleibt
     * unveraendert. Der Lauf ist idempotent: ein zweiter Durchlauf findet nichts mehr.</p>
     *
     * <p><strong>Betriebshinweis — der Lauf sperrt kurzzeitig das gesamte System:</strong>
     * Er laeuft in EINER Transaktion ueber den Gesamtbestand. Der erste korrigierte Beleg
     * nimmt ueber {@code AusgangsGeschaeftsDokumentAuditService} einen
     * {@code PESSIMISTIC_WRITE} auf die Singleton-Zeile {@code audit_chain_state} und
     * haelt ihn bis zum Commit. Solange blockiert <em>jede</em> Aktion, die einen
     * Audit-Eintrag schreibt:</p>
     * <ul>
     *   <li>Rechnung buchen, versenden oder stornieren</li>
     *   <li>digitale Annahme durch den Kunden ueber die Freigabe-Seite
     *       ({@code protokolliereDigitaleAnnahme}) — also auch von aussen</li>
     * </ul>
     * <p>Deshalb: <strong>einmalig, manuell durch einen Admin, ausserhalb der Arbeitszeit
     * und nicht, waehrend eine Freigabe beim Kunden offen ist.</strong> Fuer den Bestand
     * eines Handwerksbetriebs (Groessenordnung 10³–10⁴ Dokumente, davon ein Bruchteil mit
     * Rabatt) liegt die Laufzeit im Sekundenbereich. Ab etwa 50.000 Dokumenten oder
     * spuerbar mehr als einer Minute Laufzeit ist Chunking Pflicht — bewusst nicht
     * vorweggenommen, weil es eine zusaetzliche Bean mit
     * {@code @Transactional(REQUIRES_NEW)} pro Dokument braucht, die ohne laufende
     * Datenbank nicht verifizierbar war. Der Lauf ist idempotent, ein Abbruch
     * mittendrin ist also unkritisch.</p>
     *
     * <p>Nicht abgedeckt: Rechnungen ohne {@code positionenJson} (z.B. direkt aus einer
     * AB erzeugt, Betrag vom Vorgaenger uebernommen) — dort gibt es nichts nachzurechnen,
     * sie behalten ihren gespeicherten Betrag.</p>
     *
     * @param bearbeiterId ausloesender Benutzer fuer den Audit-Eintrag (darf null sein)
     * @param ipAdresse   IP fuer den Audit-Eintrag (darf null sein)
     * @return wie viele Dokumente mit Rabatt geprueft und wie viele korrigiert wurden
     */
    @Transactional
    public RabattKorrekturErgebnis korrigiereRabattBetraege(Long bearbeiterId, String ipAdresse) {
        int geprueft = 0;
        int korrigiert = 0;
        Set<Long> betroffeneProjekte = new LinkedHashSet<>();
        // GoBD: Bei einer Aenderung an festgeschriebenen Belegen ist das "wer" der
        // wichtigste Teil des Audit-Eintrags — sonst steht dort nur "system".
        var bearbeiter = bearbeiterId != null
                ? frontendUserProfileRepository.findById(bearbeiterId).orElse(null)
                : null;

        for (AusgangsGeschaeftsDokument dokument : dokumentRepository.findAll()) {
            String json = dokument.getPositionenJson();
            if (json == null || json.isBlank()) continue;
            if (dokument.isStorniert()) continue;
            // Digital angenommene Dokumente bleiben unangetastet: der Kunde hat genau
            // diesen Betrag bestaetigt. Bei einer AB mit mitbeauftragten Alternativen
            // setzt DokumentFreigabeService den betragNetto ausserdem explizit
            // (Basis rabattiert + Delta unrabattiert) — der waere aus den Positionen
            // gar nicht reproduzierbar und wuerde hier still nach unten korrigiert.
            if (dokument.isDigitalAngenommen()) continue;
            if (!POSITIONSABGELEITETE_TYPEN.contains(dokument.getTyp())) continue;
            if (!enthaeltRabatt(json)) continue;

            geprueft++;

            BigDecimal neuNetto = PositionenNetto.ausJson(json);
            if (neuNetto == null) continue;
            if (dokument.getTyp() == AusgangsGeschaeftsDokumentTyp.GUTSCHRIFT) {
                // Positionen sind positiv, die Gutschrift steht als Minderung.
                neuNetto = DokumentBetragsvorzeichen.alsMinderung(neuNetto);
            }

            // Cent-Toleranz statt exaktem Vergleich: ein echter Rabatt-Fehler ist immer
            // r% der Summe, also um Groessenordnungen groesser. Ein einzelner Cent kann
            // dagegen aus einer Rundungsdifferenz stammen — und dafuer eine
            // festgeschriebene Rechnung umzuschreiben waere unverhaeltnismaessig.
            BigDecimal altNetto = dokument.getBetragNetto();
            if (altNetto != null
                    && altNetto.subtract(neuNetto).abs().compareTo(new BigDecimal("0.01")) <= 0) {
                continue;
            }

            BigDecimal neuBrutto = SteuerRechnung.brutto(neuNetto, DokumentBetrag.mwstSatz(dokument));

            dokument.setBetragNetto(neuNetto);
            dokument.setBetragBrutto(neuBrutto);
            AusgangsGeschaeftsDokument gespeichert = dokumentRepository.save(dokument);

            auditService.protokolliereAenderung(gespeichert, bearbeiter,
                    "Automatische Rabatt-Korrektur: Nettobetrag " + altNetto + " -> " + neuNetto
                            + " (Rabatt war nicht im gespeicherten Betrag enthalten)",
                    ipAdresse);

            // Offenen Posten nachziehen — er traegt eine eigene Kopie des Bruttobetrags.
            if (gespeichert.getDokumentNummer() != null) {
                for (ProjektGeschaeftsdokument posten :
                        projektDokumentRepository.findGeschaeftsdokumenteByDokumentid(gespeichert.getDokumentNummer())) {
                    posten.setBruttoBetrag(neuBrutto);
                    projektDokumentRepository.save(posten);
                }
            }

            if (gespeichert.getProjekt() != null) {
                betroffeneProjekte.add(gespeichert.getProjekt().getId());
            }
            korrigiert++;
        }

        // Erst nach allen Dokumenten: der Projektpreis summiert ueber die Dokumente,
        // eine Neuberechnung pro Dokument waere teuer und teils auf halbem Stand.
        // Über den Proxy des ProjektpreisService: läuft in dieser Transaktion mit.
        for (Long projektId : betroffeneProjekte) {
            projektpreisService.aktualisiereProjektPreisAusDokumenten(projektId);
        }

        log.info("Rabatt-Korrektur abgeschlossen: {} von {} Dokumenten mit Rabatt korrigiert, {} Projektpreise neu berechnet.",
                korrigiert, geprueft, betroffeneProjekte.size());
        return new RabattKorrekturErgebnis(geprueft, korrigiert, betroffeneProjekte.size());
    }

    /**
     * Traegt das positionenJson einen Rabatt — entweder den Dokument-Pauschalrabatt
     * oder einen Rabatt auf einer einzelnen Position?
     *
     * <p>Grenzt den Korrekturlauf bewusst eng ein: ohne Rabatt gibt es den Bug nicht,
     * und ein abweichender Betrag haette dann eine andere, hier nicht zu behandelnde
     * Ursache (z.B. ein von Hand gesetzter Betrag).</p>
     */
    boolean enthaeltRabatt(String positionenJson) {
        try {
            JsonNode root = MAPPER.readTree(positionenJson);

            if (root.path("globalRabatt").asDouble(0) > 0) return true;

            JsonNode blocks;
            if (root.isArray()) {
                blocks = root;
            } else if (root.has("blocks") && root.get("blocks").isArray()) {
                blocks = root.get("blocks");
            } else {
                return false;
            }
            for (JsonNode block : blocks) {
                if (blockHatRabatt(block)) return true;
            }
            return false;
        } catch (Exception e) {
            log.warn("Rabatt-Pruefung auf positionenJson fehlgeschlagen: {}", e.getMessage());
            return false;
        }
    }

    private boolean blockHatRabatt(JsonNode block) {
        if (block.path("discount").asDouble(0) > 0) return true;
        if (block.has("children") && block.get("children").isArray()) {
            for (JsonNode child : block.get("children")) {
                if (blockHatRabatt(child)) return true;
            }
        }
        return false;
    }

    /**
     * Ergebnis von {@link #korrigiereRabattBetraege(Long, String)}.
     *
     * @param geprueft         Dokumente mit Rabatt, die durchgerechnet wurden
     * @param korrigiert       Dokumente, deren Betrag abwich und angepasst wurde
     * @param projektePreisNeu Projekte, deren Auftragspreis daraufhin neu berechnet wurde
     */
    public record RabattKorrekturErgebnis(int geprueft, int korrigiert, int projektePreisNeu) {
    }
}
