import { useCallback } from 'react';
import { useToast } from '../../components/ui/toast';
import { refreshEmails } from '../../lib/notificationRefresh';
import { RUECKGAENGIG_MS } from '../../lib/rueckgaengig';
import { wegklickTexte } from './eintragArten';
import { MAX_IDS_PRO_ANFRAGE, enthaeltEmailKategorie, gewaehlterMitarbeiter, ohneEintrag, ohneNeuigkeiten, type RecentItemDto } from './meldungen';
import type { Aendern, Anfrage } from './useBenachrichtigungen';
import { neuigkeitenText } from './zusammenfassen';

const ERLEDIGT = '/api/notifications/erledigt';

/** Was auf einmal als gelesen gilt: ganze Kategorien und dazu einzelne Meldungen ohne Kategorie. */
export interface Lesbares {
    kategorien: string[];
    ids: string[];
}

function inStuecken(url: string, ids: string[]): Anfrage[] {
    const anfragen: Anfrage[] = [];
    for (let i = 0; i < ids.length; i += MAX_IDS_PRO_ANFRAGE) anfragen.push({ url, body: { ids: ids.slice(i, i + MAX_IDS_PRO_ANFRAGE) } });
    return anfragen;
}

const istEmail = (id: string) => id.startsWith('EMAIL:');

/** Wegklicken, als gelesen markieren und beides wieder rückgängig machen, mit Meldung dazu. */
export function useErledigen(aendern: Aendern) {
    const toast = useToast();

    const nimmZurueck = useCallback(async (ids: string[]) => {
        const ergebnis = await aendern(inStuecken(`${ERLEDIGT}/zuruecknehmen`, ids));
        if (!ergebnis.ok) toast.error(ergebnis.grund ?? 'Das konnte nicht rückgängig gemacht werden.');
        // Auch nach einem Fehler: Bei vielen Meldungen kann ein Teil schon zurückgeholt sein.
        if (ids.some(istEmail)) refreshEmails();
    }, [aendern, toast]);

    const meldeMitRueckgaengig = useCallback((text: string, ids: string[]) => {
        toast.success(text, ids.length === 0 ? undefined : {
            dauerMs: RUECKGAENGIG_MS,
            aktion: { label: 'Rückgängig', onClick: () => { void nimmZurueck(ids); } },
        });
    }, [nimmZurueck, toast]);

    /** Eine Meldung wegklicken. `still`: beim Öffnen einer Neuigkeit, dann ohne Meldung. */
    const klickeWeg = useCallback(async (item: RecentItemDto, still = false) => {
        const ergebnis = await aendern([{ url: ERLEDIGT, body: { ids: [item.id] } }], stand => ohneEintrag(stand, item));
        if (!ergebnis.ok) {
            toast.error(ergebnis.grund ?? 'Die Meldung konnte nicht ausgeblendet werden.');
            return;
        }
        // Bei E-Mails setzt der Server die Mail dabei auf gelesen.
        if (istEmail(item.id)) refreshEmails();
        if (!still) meldeMitRueckgaengig(wegklickTexte(item).danach, [item.id]);
    }, [aendern, meldeMitRueckgaengig, toast]);

    const markiereGelesen = useCallback(async ({ kategorien, ids }: Lesbares) => {
        const anfragen = inStuecken(ERLEDIGT, ids);
        if (kategorien.length > 0) {
            const mitarbeiterId = gewaehlterMitarbeiter();
            anfragen.push({ url: `${ERLEDIGT}/kategorien`, body: mitarbeiterId === null ? { kategorien } : { kategorien, mitarbeiterId } });
        }
        const ergebnis = await aendern(anfragen, stand => ohneNeuigkeiten(stand, kategorien, ids));
        if (!ergebnis.ok) {
            toast.error(ergebnis.grund ?? 'Die Neuigkeiten konnten nicht als gelesen markiert werden.');
            return;
        }
        if (enthaeltEmailKategorie(kategorien) || ids.some(istEmail)) refreshEmails();
        const antwort = kategorien.length > 0 ? ergebnis.antworten.at(-1) as { erledigt?: number; ids?: string[] } | null : null;
        const gelesen = [...ids, ...(Array.isArray(antwort?.ids) ? antwort.ids : [])];
        const anzahl = ids.length + (antwort?.erledigt ?? gelesen.length - ids.length);
        if (anzahl === 0) {
            // Neu geladen ist die Liste da schon (`aendern`), z. B. weil ein anderer Tab schneller war.
            toast.info('Nichts als gelesen markiert. Steht unten noch etwas, versuch es noch einmal.');
            return;
        }
        meldeMitRueckgaengig(`${neuigkeitenText(anzahl)} als gelesen markiert.`, gelesen);
    }, [aendern, meldeMitRueckgaengig, toast]);

    return { klickeWeg, markiereGelesen };
}
