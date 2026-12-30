package org.example.kalkulationsprogramm.dto.Bestellung;

import java.util.List;

/** Warum eine Kette unter „Vergangene“ steht. BEZAHLT und ZUGEORDNET können zusammen gelten. */
public enum KettenAbschluss {
    /** Mindestens eine Rechnung, und alle Rechnungen der Kette sind als bezahlt markiert. */
    BEZAHLT,
    /** Mindestens eine Rechnung oder Gutschrift, und jede davon ist einem Projekt oder einer Kostenstelle zugeordnet oder fürs Lager. */
    ZUGEORDNET,
    /** Weder noch: von Hand abgelegt, ohne dass die Kette fertig ist. */
    ABGELEGT;

    /** Alle zutreffenden Gründe, nie leer. */
    public static List<KettenAbschluss> fuer(boolean bezahlt, boolean zugeordnet) {
        if (bezahlt) {
            return zugeordnet ? List.of(BEZAHLT, ZUGEORDNET) : List.of(BEZAHLT);
        }
        return List.of(zugeordnet ? ZUGEORDNET : ABGELEGT);
    }
}
