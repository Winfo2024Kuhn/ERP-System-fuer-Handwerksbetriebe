package org.example.kalkulationsprogramm.service.emailki.pseudonym;

import java.util.List;

/** Stelle in einem Text, die durch {@code neu} ersetzt wird. */
record Fund(int start, int ende, String neu) {

    /** @param funde aufsteigend und ohne Überschneidung */
    static String ersetze(String text, List<Fund> funde) {
        StringBuilder ergebnis = new StringBuilder();
        int position = 0;
        for (Fund fund : funde) {
            ergebnis.append(text, position, fund.start()).append(fund.neu());
            position = fund.ende();
        }
        return ergebnis.append(text, position, text.length()).toString();
    }
}
