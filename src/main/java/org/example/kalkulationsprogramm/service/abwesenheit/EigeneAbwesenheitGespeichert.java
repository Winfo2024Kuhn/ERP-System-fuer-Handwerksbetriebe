package org.example.kalkulationsprogramm.service.abwesenheit;

import java.time.LocalDate;

/** Ein Benutzer hat seine eigene Abwesenheit gespeichert (nicht ein Admin für ihn). */
public record EigeneAbwesenheitGespeichert(Long profilId, LocalDate von, LocalDate bis) {
}
