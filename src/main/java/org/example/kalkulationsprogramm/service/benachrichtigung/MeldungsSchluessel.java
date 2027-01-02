package org.example.kalkulationsprogramm.service.benachrichtigung;

import java.util.Collection;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;

/** Schlüssel der Glocken-Einträge: {@code TYP:Kennung}, die Kennung darf weitere Doppelpunkte enthalten. */
final class MeldungsSchluessel {

    /** Mails merkt sich das E-Mail-Center selbst, alles andere {@link BenachrichtigungErledigtService}. */
    record Geteilt(Set<Long> mailIds, List<String> uebrige) {
    }

    private MeldungsSchluessel() {
    }

    /** Eintragstyp vor dem ersten Doppelpunkt; leer, wenn es keinen gibt. */
    static String typ(String schluessel) {
        int trenner = schluessel == null ? -1 : schluessel.indexOf(':');
        return trenner > 0 ? schluessel.substring(0, trenner) : "";
    }

    static String mail(Long emailId) {
        return BenachrichtigungService.EMAIL_ART + ":" + emailId;
    }

    /** Trennt Mails vom Rest, ohne Doppelte. Mail-Schlüssel ohne gültige Nummer fallen weg. */
    static Geteilt teile(Collection<String> schluessel) {
        Set<Long> mailIds = new HashSet<>();
        Set<String> uebrige = new LinkedHashSet<>();
        for (String s : schluessel) {
            if (BenachrichtigungService.EMAIL_ART.equals(typ(s))) {
                mailId(s).ifPresent(mailIds::add);
            } else {
                uebrige.add(s);
            }
        }
        return new Geteilt(mailIds, List.copyOf(uebrige));
    }

    private static Optional<Long> mailId(String schluessel) {
        try {
            return Optional.of(Long.parseLong(schluessel.substring(schluessel.indexOf(':') + 1))).filter(id -> id > 0);
        } catch (NumberFormatException e) {
            return Optional.empty();
        }
    }
}
