package org.example.kalkulationsprogramm.domain;

/**
 * Ereignis: An einer Anfrage hat sich etwas getan, das sie beantworten könnte (ausgehende Mail, abgeschlossen,
 * Projekt). Ob sie wirklich beantwortet ist, entscheidet erst der Empfänger mit dem gemeinsamen Kriterium
 * {@code AnfrageRepository.UNBEANTWORTET}.
 */
public record AnfrageVielleichtBeantwortet(Long anfrageId) {
}
