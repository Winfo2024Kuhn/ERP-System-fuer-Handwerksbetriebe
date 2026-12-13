package org.example.kalkulationsprogramm.service.einordnung;

import java.util.Locale;
import java.util.function.UnaryOperator;

/**
 * Liest die Spam-Kennzeichnung des Mail-Anbieters aus den Kopfzeilen einer Nachricht. Rein, ohne
 * Spring. Gezählt werden nur eindeutige, gängige Werte:
 * <ul>
 *   <li>{@code X-Spam-Flag: YES} (SpamAssassin, viele Hoster)</li>
 *   <li>{@code X-Spam-Status: Yes, score=…} (SpamAssassin)</li>
 *   <li>{@code X-Spam: yes} (rspamd, u. a. Strato, Mailbox.org)</li>
 *   <li>{@code X-MS-Exchange-Organization-SCL} ab 5 (Microsoft 365/Exchange, Spam-Vertrauensstufe 5–9)</li>
 *   <li>{@code X-Forefront-Antispam-Report} mit dem Feld {@code SCL:5} bis {@code SCL:9} (Microsoft 365)</li>
 * </ul>
 * Kopfzeilen sind fremde Eingaben: Gelesen wird höchstens {@value #MAX_LAENGE} Zeichen je Zeile, ohne
 * reguläre Ausdrücke (kein ReDoS). Fehlt eine Zeile oder ist ihr Wert unklar, zählt sie nicht.
 */
public final class AnbieterSpamKopfzeilen {

    /** So viele Zeichen einer Kopfzeile werden höchstens ausgewertet. */
    static final int MAX_LAENGE = 2000;

    /** Ab dieser Spam-Vertrauensstufe (SCL) stuft Microsoft eine Mail als Spam ein. */
    private static final int SCL_SPAM_AB = 5;

    private AnbieterSpamKopfzeilen() {
    }

    /**
     * @param kopfzeile liefert zum Namen den (ersten) Wert der Kopfzeile oder {@code null}
     * @return {@code true}, wenn der Anbieter die Mail eindeutig als Spam gekennzeichnet hat
     */
    public static boolean meldetSpam(UnaryOperator<String> kopfzeile) {
        if (kopfzeile == null) {
            return false;
        }
        return "yes".equals(wert(kopfzeile, "X-Spam-Flag"))
                || beginntMitJa(wert(kopfzeile, "X-Spam-Status"))
                || "yes".equals(wert(kopfzeile, "X-Spam"))
                || sclIstSpam(wert(kopfzeile, "X-MS-Exchange-Organization-SCL"))
                || forefrontIstSpam(wert(kopfzeile, "X-Forefront-Antispam-Report"));
    }

    /** Wert klein geschrieben, ohne Leerraum am Rand, auf {@link #MAX_LAENGE} gekürzt; sonst {@code null}. */
    private static String wert(UnaryOperator<String> kopfzeile, String name) {
        String roh = kopfzeile.apply(name);
        if (roh == null) {
            return null;
        }
        String gekuerzt = roh.length() > MAX_LAENGE ? roh.substring(0, MAX_LAENGE) : roh;
        return gekuerzt.strip().toLowerCase(Locale.ROOT);
    }

    /** „Yes“ als erstes Wort (gefolgt von Komma, Leerraum oder Ende) – nicht „Yesterday“. */
    private static boolean beginntMitJa(String status) {
        if (status == null || !status.startsWith("yes")) {
            return false;
        }
        if (status.length() == 3) {
            return true;
        }
        char danach = status.charAt(3);
        return danach == ',' || danach == ';' || Character.isWhitespace(danach);
    }

    private static boolean sclIstSpam(String scl) {
        if (scl == null || scl.isEmpty() || scl.length() > 3) {
            return false;
        }
        try {
            return Integer.parseInt(scl) >= SCL_SPAM_AB;
        } catch (NumberFormatException e) {
            return false;
        }
    }

    /** Felder getrennt durch {@code ;}, gesucht ist genau das Feld {@code SCL:n}. */
    private static boolean forefrontIstSpam(String bericht) {
        if (bericht == null) {
            return false;
        }
        for (String feld : bericht.split(";", -1)) {
            String f = feld.strip();
            if (f.startsWith("scl:")) {
                return sclIstSpam(f.substring(4).strip());
            }
        }
        return false;
    }
}
