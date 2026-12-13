package org.example.kalkulationsprogramm.service.einordnung;

/**
 * Knöpfe im E-Mail-Center und was sie bewirken (Kategorie, Urteil in {@code spam_urteil}):
 * <ul>
 *   <li>{@link #SPAM}: Spam, Urteil SPAM (Hand).</li>
 *   <li>{@link #KEIN_SPAM}: Posteingang, Urteil KEIN_SPAM (Hand), Sperre des Absenders aufgehoben.</li>
 *   <li>{@link #NEWSLETTER}: Newsletter, kein Urteil (gewollte Werbung).</li>
 *   <li>{@link #KEIN_NEWSLETTER}: Posteingang, kein Urteil.</li>
 * </ul>
 */
public enum HandEntscheidung {
    SPAM,
    KEIN_SPAM,
    NEWSLETTER,
    KEIN_NEWSLETTER
}
