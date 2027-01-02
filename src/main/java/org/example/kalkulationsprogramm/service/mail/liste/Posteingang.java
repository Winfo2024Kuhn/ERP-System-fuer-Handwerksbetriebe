package org.example.kalkulationsprogramm.service.mail.liste;

import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

import org.example.kalkulationsprogramm.domain.Email;

/**
 * Was im E-Mail-Center zum Posteingang zählt: Mails aus „Nicht zugeordnet“ stehen nur dort. Liste,
 * Zähler und „Alle als gelesen markieren“ fragen diese eine Stelle und meinen so dieselben Mails.
 */
public final class Posteingang {

    private Posteingang() {
    }

    /**
     * @param eingang         {@code EmailRepository.findInboxFiltered()}
     * @param nichtZugeordnet {@code EmailRepository.findUnassigned()}
     * @return der Eingang ohne die nicht zugeordneten Mails, Reihenfolge unverändert
     */
    public static List<Email> ohneNichtZugeordnete(List<Email> eingang, List<Email> nichtZugeordnet) {
        Set<Long> ausgenommen = nichtZugeordnet.stream().map(Email::getId).collect(Collectors.toSet());
        return eingang.stream().filter(e -> !ausgenommen.contains(e.getId())).toList();
    }
}
