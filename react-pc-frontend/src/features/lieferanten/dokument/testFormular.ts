import type { LieferantGeschaeftsdaten } from '../../../types';
import { formularAusDokument, type DokumentFormular } from './dokumentFormular';

/** Formular einer Dummy-Rechnung für Komponententests (nur Dummy-Daten). */
export function testFormular(gd: LieferantGeschaeftsdaten = {}, overrides: Partial<DokumentFormular> = {}): DokumentFormular {
    return {
        ...formularAusDokument({
            id: 42, typ: 'RECHNUNG', originalDateiname: 'rechnung.pdf', uploadDatum: '2026-09-03T10:00:00',
            geschaeftsdaten: { dokumentDatum: '2026-09-02', ...gd }, projektAnteile: [], verknuepfteDokumente: [],
        }),
        ...overrides,
    };
}
