package org.example.kalkulationsprogramm.service.benachrichtigung;

import java.time.LocalDate;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;

import org.example.kalkulationsprogramm.dto.Benachrichtigung.BenachrichtigungEintragDto;
import org.example.kalkulationsprogramm.dto.Benachrichtigung.Meldungsart;
import org.example.kalkulationsprogramm.dto.Benachrichtigung.Wegklicken;

/**
 * Die eine Stelle, die festlegt, ob ein Eintrag der Glocke eine Aufgabe oder eine Neuigkeit ist und was beim
 * Wegklicken passiert.
 *
 * <p>Neuer Eintragstyp: hier eintragen. {@link Wegklicken#SPAETER} nur, wenn der Eintrag von selbst verschwindet,
 * sobald die Sache getan ist (sonst käme Erledigtes jede Woche wieder), und seine Quelle ihn länger als
 * {@link BenachrichtigungErledigtService#ERINNERN_NACH_TAGEN} Tage zeigt (sonst käme die Erinnerung nie). Andere
 * Aufgaben gehören zu {@link Wegklicken#ERLEDIGT}. Was hier fehlt, gilt als Neuigkeit und zählt nicht in der roten Zahl.
 */
final class MeldungsEinordnung {

    private static final String EINGANG_FAELLIG = "EINGANG_FAELLIG";

    private static final Map<Wegklicken, Set<String>> TYPEN = Map.of(
            Wegklicken.SPAETER, Set.of(
                    "SICHERUNG", "UPDATE",
                    UrlaubsantraegeBenachrichtigungen.OFFEN, UrlaubsantraegeBenachrichtigungen.RUECKZUG,
                    LangeKrankheitBenachrichtigungen.VIER_WOCHEN, LangeKrankheitBenachrichtigungen.UMSTELLEN,
                    LangeKrankheitBenachrichtigungen.URLAUB, LangeKrankheitBenachrichtigungen.GESPRAECH,
                    EINGANG_FAELLIG, "AUSGANG_UEBERFAELLIG", "REKLAMATION", "MONATSABSCHLUSS",
                    "SPRACHNACHRICHT",
                    EhegattengehaltBenachrichtigungen.TYP, BankverbindungBenachrichtigungen.TYP,
                    ZeugnisBenachrichtigungen.EINTRAG, RechnungsAufteilungBenachrichtigungen.EINTRAG,
                    OrganigrammBenachrichtigungen.TYP),
            Wegklicken.ERLEDIGT, Set.of(
                    "ANFRAGE_WEBSEITE", "ZEIT_AUTO_BEENDET", "ZEIT_UEBERSCHNEIDUNG",
                    MeinUrlaubBenachrichtigungen.VORSCHLAG,
                    // Die Glocke zeigt verpasste Anrufe nur 7 Tage, eine Erinnerung danach käme nie.
                    "VERPASSTER_ANRUF"),
            Wegklicken.GELESEN, Set.of(
                    BenachrichtigungService.EMAIL_ART, MeinUrlaubBenachrichtigungen.ENTSCHEIDUNG,
                    LangeKrankheitBenachrichtigungen.LOHNFORTZAHLUNG_ENDET, "BAUTAGEBUCH", "RECHNUNG",
                    MeldungsReihenfolge.TERMIN, "LIEFERSCHEIN", "FREIGABE_ANGENOMMEN"));

    private static final Map<String, Wegklicken> JE_TYP = jeTyp();

    private static final Set<String> IMMER_DRINGEND = Set.of("SICHERUNG", "UPDATE", "AUSGANG_UEBERFAELLIG");

    private MeldungsEinordnung() {
    }

    private static Map<String, Wegklicken> jeTyp() {
        Map<String, Wegklicken> jeTyp = new HashMap<>();
        TYPEN.forEach((wegklicken, typen) -> typen.forEach(typ -> jeTyp.put(typ, wegklicken)));
        return jeTyp;
    }

    /** Ist der Typ ausdrücklich eingeordnet? */
    static boolean kennt(String typ) {
        return JE_TYP.containsKey(typ);
    }

    static boolean istAufgabe(String typ) {
        return wegklicken(typ) != Wegklicken.GELESEN;
    }

    static Wegklicken wegklicken(String typ) {
        return JE_TYP.getOrDefault(typ, Wegklicken.GELESEN);
    }

    /** Derselbe Eintrag, ergänzt um Art, Dringlichkeit und Wegklick-Verhalten. */
    static BenachrichtigungEintragDto einordnen(BenachrichtigungEintragDto e, LocalDate heute) {
        return new BenachrichtigungEintragDto(e.id(), e.type(), e.title(), e.subtitle(), e.timestamp(), e.link(),
                istAufgabe(e.type()) ? Meldungsart.ZU_TUN : Meldungsart.NEUIGKEIT, dringend(e, heute),
                wegklicken(e.type()));
    }

    private static boolean dringend(BenachrichtigungEintragDto e, LocalDate heute) {
        return EINGANG_FAELLIG.equals(e.type()) ? istHeuteOderFrueher(e.timestamp(), heute)
                : e.type() != null && IMMER_DRINGEND.contains(e.type());
    }

    /** Zeitpunkte sind ISO-Texte ({@code 2026-12-15} oder {@code 2026-12-15T08:00}), der Textvergleich genügt. */
    private static boolean istHeuteOderFrueher(String zeitpunkt, LocalDate heute) {
        String tag = heute.toString();
        return zeitpunkt != null && zeitpunkt.length() >= tag.length()
                && zeitpunkt.substring(0, tag.length()).compareTo(tag) <= 0;
    }
}
