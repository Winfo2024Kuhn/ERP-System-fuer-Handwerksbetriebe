package org.example.kalkulationsprogramm.dto.abwesenheit;

import java.time.LocalDate;

/** Was eine Abwesenheit an einem Tag bedeutet. Den Tag (Europe/Berlin) gibt immer der Server vor. */
public enum AbwesenheitStatus {
    AUS, GEPLANT, AKTIV, ABGELAUFEN;

    /** Vorbei geht vor ausgeschaltet; der letzte Tag zählt ganz mit. */
    public static AbwesenheitStatus von(boolean aktiv, LocalDate von, LocalDate bis, LocalDate heute) {
        if (bis.isBefore(heute)) {
            return ABGELAUFEN;
        }
        if (!aktiv) {
            return AUS;
        }
        return von.isAfter(heute) ? GEPLANT : AKTIV;
    }
}
