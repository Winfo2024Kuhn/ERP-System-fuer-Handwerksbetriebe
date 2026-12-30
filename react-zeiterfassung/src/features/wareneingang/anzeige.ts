import { datumText } from '../dokumente-scannen/anzeige'
import type { Lieferung } from './wareneingang'

export function lieferscheinText({ nummer, datum }: Pick<Lieferung, 'nummer' | 'datum'>): string {
    return `Lieferschein ${nummer ?? 'ohne Nummer'}${datum ? ` vom ${datumText(datum)}` : ''}`
}

/** `2026-12-30T08:12:00` (Zeit des Servers) wird zu „30.12.2026, 08:12 Uhr“. */
export const zeitpunktText = (zeit: string): string => `${datumText(zeit)}, ${zeit.slice(11, 16)} Uhr`
