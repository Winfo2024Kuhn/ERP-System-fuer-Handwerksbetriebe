import { formatDecimalInput, validateDecimalInput } from '../../lib/numberInput';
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

/**
 * Baut den Request zum Speichern. Wirft mit verständlicher Meldung, wenn ein Feld
 * nicht passt. Lohnfelder nur mit Lohn-Recht: ohne Recht sieht man sie nicht und schickt
 * sie nicht mit. Bestehende Mitarbeiter ändern „Arbeitszeit erfassen“ nie über den
 * Stamm-Endpoint, das läuft nur über den Zeitkonto-Wechsel.
 */
/** Was an den Server geht. `mitLohnfeldern` sagt ihm, dass die Lohnfelder dabei sind; fehlt es, lässt er sie unverändert. */
export type MitarbeiterPayload = Partial<Mitarbeiter> & { mitLohnfeldern?: true };

export function mitarbeiterPayload(formular: MitarbeiterEntwurf, darfLohnSehen: boolean): MitarbeiterPayload {
    const { jahresUrlaub, ...rest } = ohneLohnFelder(formular);
    const lohn = darfLohnSehen ? lohnWerteFuerSpeichern(formular) : null;
    if (lohn && !lohn.ok) throw new Error(lohn.meldung);
    const urlaub = validateDecimalInput(jahresUrlaub ?? '', { label: 'Jahresurlaub', required: true, integer: true, min: 0 });
    if (!urlaub.valid) throw new Error(urlaub.message);
    const payload: MitarbeiterPayload = { ...rest, ...(lohn?.werte ?? {}), jahresUrlaub: urlaub.value };
    if (lohn) payload.mitLohnfeldern = true;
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
