package org.example.kalkulationsprogramm.dto.meinurlaub;

import org.example.kalkulationsprogramm.domain.Urlaubsantrag;

/** Was beim Zurückziehen eines eigenen Antrags passiert – die eine Regel für PC, Handy-App und Speichern. */
public enum Rueckzug {
    /** Noch nicht genehmigt oder Geschäftsführer: gleich storniert. */
    SOFORT,
    /** Genehmigt: Der Mitarbeiter fragt an, ein Admin entscheidet. */
    MIT_GENEHMIGUNG,
    /** Die Anfrage läuft schon. */
    BEANTRAGT;

    /** @return {@code null}, wenn der Antrag abgelehnt oder storniert ist */
    public static Rueckzug fuer(Urlaubsantrag a) {
        return switch (a.getStatus()) {
            case OFFEN -> SOFORT;
            case GENEHMIGT -> a.getRueckzugBeantragtAm() != null ? BEANTRAGT
                    : Boolean.TRUE.equals(a.getMitarbeiter().getIstGeschaeftsfuehrer()) ? SOFORT : MIT_GENEHMIGUNG;
            case ABGELEHNT, STORNIERT -> null;
        };
    }
}
