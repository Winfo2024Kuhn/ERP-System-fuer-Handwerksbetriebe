package org.example.kalkulationsprogramm.service.einordnung;

/**
 * „Vielleicht Spam“ bei einer Mail im Posteingang. Leer = kein Verdacht. Gesetzt wird er nur von der
 * Automatik ({@link SpamEntscheidung}: gefälschter Absendername oder unklare Regeln, danach evtl. die
 * KI-Prüfung), nie an geschützten Mails. Jede neue Einordnung – vor allem eine Entscheidung von Hand –
 * ersetzt ihn. Warum, steht in den Belegen ({@link SpamVerdachtGrund}).
 */
public enum EinordnungVerdacht {
    SPAM
}
