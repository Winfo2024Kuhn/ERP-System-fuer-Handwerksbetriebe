import { heuteIso } from '../../lib/datum';
import { formatDecimalInput, validateDecimalInput } from '../../lib/numberInput';
import { austrittHinweis, pruefeAustritt } from './austritt';
import { lohnWerteFuerSpeichern, ohneLohnFelder } from './lohnSpeichern';
import type { Mitarbeiter } from './mitarbeiterTypen';

/** Zahlenfelder stehen im Formular als Text mit Dezimalkomma. */
type ZahlenFeld = 'jahresUrlaub' | 'stundenlohn' | 'kalkulatorischerLohnMonat' | 'geldwertVorteilMonat' | 'festerMonatslohn' | 'produktiveStundenProWoche';
export type MitarbeiterEntwurf = Partial<Omit<Mitarbeiter, ZahlenFeld> & Record<ZahlenFeld, string>>;

const alsText = (wert: number | null | undefined) => wert == null ? '' : formatDecimalInput(wert);

export const mitarbeiterEntwurf = (m: Partial<Mitarbeiter>): MitarbeiterEntwurf => ({ ...m,
    jahresUrlaub: alsText(m.jahresUrlaub),
    stundenlohn: alsText(m.stundenlohn),
    kalkulatorischerLohnMonat: alsText(m.kalkulatorischerLohnMonat),
    geldwertVorteilMonat: alsText(m.geldwertVorteilMonat),
    festerMonatslohn: alsText(m.festerMonatslohn),
    produktiveStundenProWoche: alsText(m.produktiveStundenProWoche),
});

/** Was an den Server geht. `mitLohnfeldern` sagt ihm, dass die Lohnfelder dabei sind; fehlt es, lässt er sie unverändert. */
export type MitarbeiterPayload = Partial<Mitarbeiter> & { mitLohnfeldern: true };

/**
 * Baut den Request zum Speichern. Wirft mit verständlicher Meldung, wenn ein Feld
 * nicht passt. Mitarbeiter speichern nur Admins, deshalb gehen die Lohnfelder immer
 * geprüft mit. Bestehende Mitarbeiter ändern „Arbeitszeit erfassen“ nie über den
 * Stamm-Endpoint, das läuft nur über den Zeitkonto-Wechsel.
 */
export function mitarbeiterPayload(formular: MitarbeiterEntwurf): MitarbeiterPayload {
    const { jahresUrlaub, ...rest } = ohneLohnFelder(formular);
    const lohn = lohnWerteFuerSpeichern(formular);
    if (!lohn.ok) throw new Error(lohn.meldung);
    const urlaub = validateDecimalInput(jahresUrlaub ?? '', { label: 'Jahresurlaub', required: true, integer: true, min: 0 });
    if (!urlaub.valid) throw new Error(urlaub.message);
    const austrittFehler = pruefeAustritt(formular.eintrittsdatum, formular.austrittsdatum);
    if (austrittFehler) throw new Error(austrittFehler);
    const payload: MitarbeiterPayload = {
        ...rest, ...lohn.werte, jahresUrlaub: urlaub.value, mitLohnfeldern: true,
        // Fehlt eins der Felder, lässt der Server es unverändert; ausdrücklich null nimmt es weg.
        positionId: formular.positionId ?? null, austrittsdatum: formular.austrittsdatum || null,
    };
    if (austrittHinweis(formular, heuteIso())) payload.aktiv = false;
    if (formular.id) delete payload.fuehrtZeitkonto;
    return payload;
}

/** Meldung des Servers (`message` oder `error`), sonst der Rückfalltext. */
export const antwortFehler = async (res: Response, fallback: string) => {
    try {
        const body = await res.json();
        return body.message || body.error || fallback;
    } catch {
        return fallback;
    }
};
