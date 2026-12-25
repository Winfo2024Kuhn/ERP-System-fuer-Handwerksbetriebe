package org.example.kalkulationsprogramm.dto.Bestellung;

import java.util.List;

/** Kostenstellen-Zuordnung eines Belegs ohne Lieferanten-Dokument. */
public class BelegZuordnungRequest {
    public Long belegId;
    public List<ProjektAnteil> projektAnteile;
}
