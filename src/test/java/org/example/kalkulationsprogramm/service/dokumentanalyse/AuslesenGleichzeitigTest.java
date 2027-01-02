package org.example.kalkulationsprogramm.service.dokumentanalyse;

import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.context.annotation.Import;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/** Läuft immer mit, auf H2. Gegen echtes PostgreSQL: {@code DatenbankKompatibilitaetAuslesenTest}. */
@DataJpaTest
@Transactional(propagation = Propagation.NOT_SUPPORTED)
@Import(AuslesenGleichzeitigBasis.Bausteine.class)
class AuslesenGleichzeitigTest extends AuslesenGleichzeitigBasis {
}
