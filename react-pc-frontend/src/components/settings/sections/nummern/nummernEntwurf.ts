import type { NummernRegel } from './nummernTypen';

/** Was gerade im Formular steht, neben der zuletzt gespeicherten Regel. */
export interface NummernEntwurf {
    gespeichert: NummernRegel;
    regel: NummernRegel;
    /** Eingetippte nächste Nummer. null: nicht angefasst, die Zahl vom Server gilt. */
    naechste: string | null;
    /** „Eigenes Muster“ gewählt, auch wenn das Muster noch einem fertigen Format gleicht. */
    eigenesMuster: boolean;
    /** Schalter „Folgedokumente übernehmen die Nummer“ selbst umgestellt: Ein Formatwechsel lässt ihn dann stehen. */
    folgeSelbstGewaehlt: boolean;
}

export const entwurfAus = (regel: NummernRegel): NummernEntwurf =>
    ({ gespeichert: regel, regel, naechste: null, eigenesMuster: false, folgeSelbstGewaehlt: false });

/** Nur bei einer gemeinsamen Zählung für den Betrieb gibt es genau eine nächste Nummer. */
export const hatNaechsteNummer = (regel: NummernRegel): boolean =>
    regel.format === 'MUSTER' && regel.zaehltJe === 'BETRIEB';

export function regelFuerServer({ regel, naechste }: NummernEntwurf): NummernRegel {
    const eingetippt = hatNaechsteNummer(regel) && naechste !== null && naechste !== '';
    return { ...regel, naechsteNummer: eingetippt ? Number(naechste) : null };
}

const ohneNaechste = (regel: NummernRegel) => JSON.stringify({ ...regel, naechsteNummer: null });

export function istGeaendert(entwurf: NummernEntwurf): boolean {
    const naechste = regelFuerServer(entwurf).naechsteNummer;
    return ohneNaechste(entwurf.regel) !== ohneNaechste(entwurf.gespeichert)
        || (naechste !== null && naechste !== entwurf.gespeichert.naechsteNummer);
}
