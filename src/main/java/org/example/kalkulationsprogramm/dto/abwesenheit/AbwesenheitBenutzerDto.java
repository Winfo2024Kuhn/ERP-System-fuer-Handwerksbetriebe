package org.example.kalkulationsprogramm.dto.abwesenheit;

/** Zeile der Benutzerliste für Admins; {@code naechste} ist die laufende, sonst die nächste eingeschaltete. */
public record AbwesenheitBenutzerDto(Long profilId, String name, String emailAdresse, PostfachHinweis postfachHinweis,
        AbwesenheitZeitraumDto naechste) {
}
