package org.example.kalkulationsprogramm.service.preisuebernahme;

import java.util.EnumSet;
import java.util.Set;

import org.example.kalkulationsprogramm.domain.LieferantDokumentTyp;
import org.example.kalkulationsprogramm.domain.PreisQuelle;

/**
 * Entscheidet, ob aus einem Dokumenttyp ueberhaupt ein Einkaufspreis werden darf, und haelt
 * dessen Herkunft im Verlauf fest. Eine Regel fuer alle Wege: Upload-Analyse
 * ({@link PreisUebernahmeAnmeldung}), Mail-Weg ({@link PreisUebernahmeNachBelegSpeichern}),
 * Nachlauf und Zuordnung neuer Artikelnummern ({@link BelegPreisUebernahme}). Rein, ohne Spring.
 *
 * <p>Nur Belege, die einen ausgehandelten Einkaufspreis nennen, kommen durch:
 * <ul>
 * <li><b>Rechnung</b> - der tatsaechlich berechnete Preis, die verlaesslichste Quelle.</li>
 * <li><b>Angebot, Auftragsbestaetigung</b> - zugesagte Preise; als Angebotsquelle
 *     gekennzeichnet, damit im Verlauf sichtbar bleibt, dass noch nichts geflossen ist.</li>
 * </ul>
 *
 * <p>Alles andere wird abgelehnt, und zwar mit Absicht: Ein <b>Lieferschein</b>
 * fuehrt Listen- statt Nettopreise. Eine <b>Gutschrift</b> nennt den erstatteten
 * Betrag, nicht den Einkaufspreis - eine Mengenrabatt-Gutschrift wuerde sonst
 * den Artikelpreis auf den Rabattbetrag setzen. Und <b>SONSTIG</b> bzw. ein
 * unerkannter Typ steht laut Analyse-Prompt fuer Kataloge, Preislisten und
 * Rechnungszusammenstellungen - dort stehen zwar Zahlen neben Artikelnummern,
 * aber keine, die in die Kalkulation gehoeren.
 */
public final class PreisQuellen {

    /** Die Dokumenttypen, aus denen ein Preis werden darf. */
    public static final Set<LieferantDokumentTyp> PREIS_TYPEN = Set.of(LieferantDokumentTyp.RECHNUNG,
            LieferantDokumentTyp.ANGEBOT, LieferantDokumentTyp.AUFTRAGSBESTAETIGUNG);

    private PreisQuellen() {
    }

    /**
     * Die Preis-Belegarten, die ein Aufrufer sehen darf (Schnittmenge seiner sichtbaren Typen aus
     * {@code LieferantDokumentZugriffService.sichtbareTypen} mit {@link #PREIS_TYPEN}).
     *
     * @return nie {@code null}; leer, wenn er keine Preis-Belegart sehen darf
     */
    public static Set<LieferantDokumentTyp> sichtbar(Set<LieferantDokumentTyp> sichtbareTypen) {
        EnumSet<LieferantDokumentTyp> ergebnis = EnumSet.noneOf(LieferantDokumentTyp.class);
        if (sichtbareTypen != null) {
            sichtbareTypen.stream().filter(PREIS_TYPEN::contains).forEach(ergebnis::add);
        }
        return ergebnis;
    }

    /** @return die Quelle, oder {@code null} wenn aus diesem Typ kein Preis werden darf */
    public static PreisQuelle fuer(LieferantDokumentTyp typ) {
        if (typ == null) {
            return null;
        }
        return switch (typ) {
            case RECHNUNG -> PreisQuelle.RECHNUNG;
            case ANGEBOT, AUFTRAGSBESTAETIGUNG -> PreisQuelle.ANGEBOT_EMAIL;
            default -> null;
        };
    }
}
