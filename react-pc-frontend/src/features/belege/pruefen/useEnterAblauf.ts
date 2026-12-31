import { useState, type KeyboardEvent } from 'react';

const NUR_ZUSATZ = ['Shift', 'Control', 'Alt', 'AltGraph', 'Meta', 'CapsLock', 'Escape'];

/** Enter speichert, außer dort, wo Enter schon etwas anderes tut (Knöpfe, Auswahllisten, mehrzeiliger Text). */
function enterGehoertDemFeld(ziel: HTMLElement): boolean {
    return ziel.closest('textarea, a, button:not([role="radio"]), [role="combobox"], [aria-haspopup]') !== null;
}

/**
 * Prüfen nur mit der Tastatur, ohne dass ein zweiter schneller Druck den nächsten Beleg ungesehen mitspeichert:
 * Der Beleg muss zu sehen sein. Hat der Nutzer an ihm noch nichts getan, führt Enter erst zum Knopf und
 * speichert beim nächsten Mal. Gilt je Beleg, der Aufrufer hängt den `key` an die Beleg-ID.
 */
export function useEnterAblauf({ gesperrt, onZumKnopf, onSpeichern }: { gesperrt: boolean; onZumKnopf: () => void; onSpeichern: () => void }) {
    const [zuSehen, setZuSehen] = useState(false);
    const [angesehen, setAngesehen] = useState(false);

    const beiTaste = (e: KeyboardEvent<HTMLElement>) => {
        const ziel = e.target as HTMLElement;
        // Fenster darüber (Lieferantensuche, große Ansicht) gehören nicht dazu.
        if (e.defaultPrevented || !e.currentTarget.contains(ziel) || NUR_ZUSATZ.includes(e.key)) return;
        if (e.key !== 'Enter') { setAngesehen(true); return; }
        // Eine gedrückt gehaltene Taste zählt nur einmal, auch auf dem Knopf.
        if (e.repeat && !ziel.closest('textarea')) { e.preventDefault(); return; }
        if (enterGehoertDemFeld(ziel)) { setAngesehen(true); return; }
        e.preventDefault();
        if (!zuSehen || gesperrt) return;
        if (angesehen) { onSpeichern(); return; }
        setAngesehen(true);
        onZumKnopf();
    };

    return {
        beiTaste,
        beiKlick: () => setAngesehen(true),
        meldeZuSehen: () => setZuSehen(true),
        /** Was Enter gerade tut; ist der Knopf gesperrt, steht der Grund schon darüber. */
        hinweis: gesperrt ? null : !zuSehen ? 'Der Beleg lädt noch. Danach geht es mit Enter weiter.'
            : angesehen ? 'Enter speichert.' : 'Beleg angesehen? Enter führt zum Knopf, noch einmal Enter speichert.',
    };
}
