package org.example.kalkulationsprogramm.service.wareneingang;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.function.Function;

/** Fragt viele IDs in Blöcken ab: PostgreSQL nimmt höchstens 65 535 Werte je Abfrage. */
public final class InBloecken {

    private static final int BLOCK = 10_000;

    private InBloecken() {
    }

    /** Ohne IDs keine Abfrage. */
    public static <T> List<T> lade(Collection<Long> ids, Function<Collection<Long>, List<T>> abfrage) {
        List<Long> alle = ids.stream().distinct().toList();
        List<T> ergebnis = new ArrayList<>();
        for (int i = 0; i < alle.size(); i += BLOCK) {
            ergebnis.addAll(abfrage.apply(alle.subList(i, Math.min(i + BLOCK, alle.size()))));
        }
        return ergebnis;
    }
}
