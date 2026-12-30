import type { LieferungsZeile, Nachweis, NachweisDokument, NachweisPosition, ZurueckgestelltGrund } from './wareneingangTypen';

/** Dummy-Daten für die Tests des Wareneingangs (DSGVO: nur Fantasienamen). */

export const zeile = (extra: Partial<LieferungsZeile> = {}): LieferungsZeile => ({
    id: 71, lieferantId: 3, lieferantName: 'Muster Stahlhandel GmbH', nummer: '4711', datum: '2026-12-01', eingegangenAm: '2026-12-01T07:30:00',
    stand: 'REKLAMATION_OFFEN', kontrolliertAm: '2026-12-01T10:15:00', kontrolliertVon: 'Max Mustermann',
    projekte: [{ id: 5, name: 'Handlauf Musterstraße' }], anzahlFotos: 1, ...extra,
});

export const position = (id: number, extra: Partial<NachweisPosition> = {}): NachweisPosition => ({
    id, bezeichnung: `Artikel ${id}`, artikelnummer: `ART-${id}`, werkstoff: 'S235JR', abmessung: null, charge: null,
    bestellt: 10, bestelltEinheit: 'Stk', schonGeliefert: null, lautLieferschein: 10, angekommen: 10, einheit: 'Stk', hinweis: null, mangel: null, mangelOffen: !!extra.mangel, bemerkung: null, ...extra,
});

export const ROHR = position(1, { bezeichnung: 'Rohr 60,3 x 2,9', charge: '812345', angekommen: 8, mangel: 'MENGE_FALSCH', bemerkung: 'Zwei fehlen im Bund' });

export const dokument = (id: number, typ: string, nummer: string, extra: Partial<NachweisDokument> = {}): NachweisDokument => ({
    id, typ, nummer, datum: '2026-12-01', pdfUrl: `/api/test-pdf/${id}`, zurueckgestellt: null, freiNachKlaerung: null, zurueckgestelltGrund: null, ...extra,
});

export const nachweis = (extra: Partial<Nachweis> = {}): Nachweis => ({
    lieferung: zeile(),
    bestellung: { nummer: 'AB-1201', datum: '2026-11-20' },
    kontrolle: { id: 9, version: 2, am: '2026-12-01T10:15:00', von: 'Max Mustermann', ergebnis: 'MANGEL', reklamation: { id: 4, status: 'OFFEN', beschreibung: null }, klaerung: null },
    positionen: [ROHR, ...Array.from({ length: 8 }, (_, i) => position(i + 2))],
    fotos: [{ id: 31, positionId: 1, url: '/api/test-foto/31', vorschauUrl: '/api/test-foto/31/klein' }],
    dokumente: [
        dokument(71, 'LIEFERSCHEIN', '4711'),
        dokument(70, 'AUFTRAGSBESTAETIGUNG', 'AB-1201', { datum: '2026-11-20' }),
        dokument(72, 'RECHNUNG', 'RE-4711', { datum: '2026-12-03', zurueckgestellt: true, freiNachKlaerung: true, zurueckgestelltGrund: { text: 'Reklamation offen: Rohr 60,3 x 2,9, Menge falsch (Lieferschein 4711).', lieferungId: 71, grund: 'REKLAMATION_OFFEN' } }),
    ],
    verlauf: [{ id: 1, am: '2026-12-01T10:15:00', von: 'Max Mustermann', art: 'KONTROLLIERT', text: 'Kontrolliert, 1 Mangel.' }],
    verlaufGesamt: 1, darfBearbeiten: true, nurTeil: false, ...extra,
});

/** Dieselbe Lieferung ohne Mangel. */
export const inOrdnung = (extra: Partial<Nachweis> = {}): Nachweis => nachweis({
    lieferung: zeile({ stand: 'IN_ORDNUNG' }),
    kontrolle: { ...nachweis().kontrolle!, ergebnis: 'PASST', reklamation: null },
    positionen: [position(1), position(2)], fotos: [],
    dokumente: [dokument(71, 'LIEFERSCHEIN', '4711'), dokument(72, 'RECHNUNG', 'RE-4711', { zurueckgestellt: false, freiNachKlaerung: false })],
    ...extra,
});

/** Ohne eigenen Mangel, aber die Rechnung wartet: auf Ware (`WARE_FEHLT`) oder auf eine Reklamation. */
export const wartend = (grund: Partial<ZurueckgestelltGrund> = {}, extra: Partial<Nachweis> = {}): Nachweis => inOrdnung({
    dokumente: [dokument(71, 'LIEFERSCHEIN', '4711'), dokument(72, 'RECHNUNG', 'RE-4711', {
        zurueckgestellt: true, freiNachKlaerung: false,
        zurueckgestelltGrund: { text: '2 Stk Rohr 60,3 x 2,9 fehlen (Lieferschein 4711).', lieferungId: 71, grund: 'WARE_FEHLT', ...grund },
    })],
    ...extra,
});

const GEKLAERTES_ROHR = { ...ROHR, mangelOffen: false };

/** Das Rohr ist geklärt, danach wurde das Flachstahl als beschädigt gemeldet. */
export const gemischt = (extra: Partial<Nachweis> = {}): Nachweis => nachweis({
    positionen: [GEKLAERTES_ROHR, position(2, { bezeichnung: 'Flachstahl 60 x 8', mangel: 'BESCHAEDIGT', bemerkung: 'Zwei Stäbe verbogen' }), position(3)], ...extra,
});

/** Nach dem Klären mit „Nachgeliefert“. */
export const geklaert = (extra: Partial<Nachweis> = {}): Nachweis => nachweis({
    lieferung: zeile({ stand: 'GEKLAERT' }),
    positionen: [GEKLAERTES_ROHR, ...nachweis().positionen.slice(1)],
    kontrolle: {
        ...nachweis().kontrolle!, version: 3, reklamation: { id: 4, status: 'ABGESCHLOSSEN', beschreibung: null },
        klaerung: { ergebnis: 'NACHGELIEFERT', am: '2026-12-05T08:00:00', von: 'Erika Musterfrau', bemerkung: 'Kam mit der Tour am Freitag' },
    },
    dokumente: [dokument(71, 'LIEFERSCHEIN', '4711'), dokument(72, 'RECHNUNG', 'RE-4711', { zurueckgestellt: false, freiNachKlaerung: false })],
    ...extra,
});
