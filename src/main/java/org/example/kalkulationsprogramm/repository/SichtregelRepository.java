package org.example.kalkulationsprogramm.repository;

import org.example.kalkulationsprogramm.domain.SichtBereich;
import org.example.kalkulationsprogramm.domain.Sichtregel;
import org.springframework.data.jpa.repository.JpaRepository;

/** Sichtregeln je {@link SichtBereich} – höchstens eine Zeile je Enum-Wert. */
public interface SichtregelRepository extends JpaRepository<Sichtregel, SichtBereich> {
}
