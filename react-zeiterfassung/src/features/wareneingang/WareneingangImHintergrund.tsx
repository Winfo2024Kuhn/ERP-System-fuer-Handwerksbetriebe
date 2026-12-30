import { useUebertragung } from '../../hooks/useUebertragung'
import { WARENEINGANG_UEBERTRAGUNG } from './kontrolleSenden'

/** Lädt Fotos vom Wareneingang hoch, solange jemand angemeldet ist, egal auf welcher Seite. Zeichnet nichts. */
export function WareneingangImHintergrund() {
    useUebertragung(WARENEINGANG_UEBERTRAGUNG)
    return null
}
