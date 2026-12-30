import type { Kontrolle, Lieferung, LieferungDetail, Position } from './wareneingang'

/** Dummy-Daten für die Tests rund um den Wareneingang (DSGVO: nur Mustermann und Musterfirmen). */
export function lieferung(teil: Partial<Lieferung> = {}): Lieferung {
    return { id: 55, lieferantName: 'Stahlhandel Muster', nummer: 'LS-4711', datum: '2026-12-29', eingegangenAm: '2026-12-30T07:40:00', ausEmail: false, ...teil }
}

export function position(teil: Partial<Position> = {}): Position {
    return {
        schluessel: 'L1', bezeichnung: 'Rundrohr 42,4 x 2,6', artikelnummer: '100200', werkstoff: 'S235', abmessung: '42,4 x 2,6 x 6000', charge: null,
        einheit: 'Stk', bestellt: 4, bestelltEinheit: 'Stk', lautLieferschein: 4, schonGeliefert: null, hinweis: null, ...teil,
    }
}

export function kontrolle(teil: Partial<Kontrolle> = {}): Kontrolle {
    return { id: 9, am: '2026-12-30T08:12:00', von: 'Max Mustermann', ergebnis: 'PASST', reklamationId: null, ...teil }
}

export function detail(teil: Partial<LieferungDetail> = {}): LieferungDetail {
    return {
        lieferung: lieferung(), bestellung: { nummer: 'AB-900', datum: '2026-12-10' },
        positionen: [position(), position({ schluessel: 'L2', bezeichnung: 'Flachstahl 40 x 5', bestellt: 10, lautLieferschein: 10 })],
        stand: 'S1', positionenWerdenGelesen: false, kontrolle: null, ...teil,
    }
}
