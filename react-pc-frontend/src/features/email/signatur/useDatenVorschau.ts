import { ladeVorschau } from './signaturApi';
import { nutztEigenesHtml, type SignaturDaten } from './signaturDaten';
import { istUngueltigesBild } from './signaturSicherheit';
import { useSignaturVorschau } from './useSignaturVorschau';

const BILDER = [['fotoUrl', 'Foto'], ['logoUrl', 'Logo'], ['bannerUrl', 'Banner']] as const;

/** Satz zum ersten Bild, dessen Link nicht passt; `null`, wenn alle passen. */
export function falscherBildLink(werte: Partial<Record<typeof BILDER[number][0], string | null>>): string | null {
    const bild = BILDER.find(([feld]) => istUngueltigesBild(werte[feld] ?? ''));
    return bild ? `Der Link zum ${bild[1]} stimmt noch nicht.` : null;
}

const ohneHtml = (daten: SignaturDaten) => nutztEigenesHtml(daten) && !daten.eigenesHtml.trim();

/** Vorschau zu vollständigen Signaturdaten. Leeres eigenes HTML und halb getippte Bild-Links gehen nicht an den Server und sperren das Speichern. */
export function useDatenVorschau(daten: SignaturDaten) {
    const bildFehler = falscherBildLink(daten);
    const { html, laedt, fehler, erneut } = useSignaturVorschau(bildFehler ? null : daten, (d, signal) => (ohneHtml(d) ? Promise.resolve('') : ladeVorschau(d, signal)));
    const leer = ohneHtml(daten);
    return {
        html, laedt, fehler, onErneut: erneut,
        leerText: bildFehler ?? 'Noch kein HTML. Lade eine Datei hoch oder fang mit einem fertigen Aufbau an.',
        gesperrt: leer ? 'Es fehlt noch das HTML für „Eigenes HTML“.' : bildFehler,
    };
}
