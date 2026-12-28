package org.example.kalkulationsprogramm.service.anfragezugang;

import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;
import java.util.function.Supplier;

import lombok.RequiredArgsConstructor;

/**
 * Je Schlüssel läuft immer nur ein Vorgang. Doppelklick oder zwei Mitarbeiter gleichzeitig mit derselben Art: Der
 * zweite Aufruf wartet und bekommt dasselbe Ergebnis (oder denselben Fehler), statt alles doppelt auszulösen. Eine
 * andere Art zum selben Schlüssel wird mit dem Konfliktfehler abgewiesen.
 */
@RequiredArgsConstructor
class LaufendeVorgaenge<T> {

    /** Eigene Art, auf die nie jemand wartet: Ein Klick währenddessen ist ein Konflikt. */
    private static final String HINTERGRUND = "hintergrund";

    private record Lauf<T>(String art, CompletableFuture<T> ergebnis) {
    }

    private final ConcurrentMap<String, Lauf<T>> laufend = new ConcurrentHashMap<>();
    private final Supplier<? extends RuntimeException> konflikt;

    T einmal(String schluessel, String art, Supplier<T> vorgang) {
        Lauf<T> eigener = new Lauf<>(art, new CompletableFuture<>());
        Lauf<T> fremder = laufend.putIfAbsent(schluessel, eigener);
        if (fremder != null) {
            if (!fremder.art().equals(art)) {
                throw konflikt.get();
            }
            return ergebnis(fremder.ergebnis());
        }
        try {
            eigener.ergebnis().complete(vorgang.get());
        } catch (Throwable fehler) {
            eigener.ergebnis().completeExceptionally(fehler);
        } finally {
            laufend.remove(schluessel, eigener);
        }
        return ergebnis(eigener.ergebnis());
    }

    /** Für Hintergrundarbeit: Läuft zu diesem Schlüssel schon etwas, passiert nichts. */
    boolean wennFrei(String schluessel, Runnable vorgang) {
        Lauf<T> eigener = new Lauf<>(HINTERGRUND, new CompletableFuture<>());
        if (laufend.putIfAbsent(schluessel, eigener) != null) {
            return false;
        }
        try {
            vorgang.run();
        } finally {
            laufend.remove(schluessel, eigener);
        }
        return true;
    }

    private static <T> T ergebnis(CompletableFuture<T> vorgang) {
        try {
            return vorgang.join();
        } catch (CompletionException e) {
            if (e.getCause() instanceof RuntimeException fehler) {
                throw fehler;
            }
            if (e.getCause() instanceof Error fehler) {
                throw fehler;
            }
            throw e;
        }
    }
}
