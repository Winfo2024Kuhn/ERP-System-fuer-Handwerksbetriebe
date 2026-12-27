import { useEffect, useMemo, useState } from 'react';
import type { ProjektDetail } from '../../../types';
import type { EmailZuordnung } from '../../../components/EmailZuordnungSearchModal';
import type { EmailComposeFormProps } from './emailComposeTypen';

type VorgangProps = Pick<EmailComposeFormProps, 'projektId' | 'projekt' | 'anfrageId' | 'anfrage' | 'kundeId'>;

/** Nachgeladener Vorgang; gilt nur für die Zuordnung `fuer`, nach einem Wechsel nicht mehr. */
interface GeladenerVorgang {
    fuer: EmailZuordnung;
    fehler: boolean;
    emails: string[];
    projekt?: ProjektDetail;
    name?: string;
    kundeId?: number;
    kundenName?: string;
}

/** Kennung des verknüpften Vorgangs, z. B. `PROJEKT-42`; leer ohne Verknüpfung. */
export function vorgangSchluessel(zuordnung: EmailZuordnung | null): string {
    return zuordnung ? `${zuordnung.typ}-${zuordnung.id}` : '';
}

const KEINE_ADRESSEN: string[] = [];

function fuegeHinzu(ziel: string[], quelle: (string | null | undefined)[] | null | undefined) {
    quelle?.forEach(adresse => { if (adresse && !ziel.includes(adresse)) ziel.push(adresse); });
}

async function ladeVorgang(fuer: EmailZuordnung): Promise<GeladenerVorgang> {
    const emails: string[] = [];
    try {
        const res = await fetch(fuer.typ === 'PROJEKT' ? `/api/projekte/${fuer.id}` : `/api/anfragen/${fuer.id}`);
        if (!res.ok) return { fuer, fehler: true, emails };
        const data = await res.json();
        fuegeHinzu(emails, data.kundenEmails);
        fuegeHinzu(emails, data.kundeDto?.kundenEmails);
        const projekt = fuer.typ === 'PROJEKT' ? data as ProjektDetail : undefined;
        return {
            fuer, fehler: false, emails, projekt, name: data.bauvorhaben,
            kundeId: data.kundenId ?? undefined, kundenName: projekt ? data.kunde : data.kundenName,
        };
    } catch {
        return { fuer, fehler: true, emails };
    }
}

/**
 * Daten des verknüpften Vorgangs (Projekt oder Anfrage): Name für Titel und KI,
 * Kunden-Adressen als Empfänger-Vorschläge. Lädt beim Öffnen und nach jedem
 * Wechsel der Zuordnung vom Backend nach; Props gelten nur, solange die
 * ursprüngliche Zuordnung steht. Bis zur Antwort (`laedt`) und nach einem Fehler
 * (`fehlgeschlagen`) gibt es keine Daten des vorigen Vorgangs.
 */
export function useVorgangDaten(zuordnung: EmailZuordnung | null, { projektId, projekt, anfrageId, anfrage, kundeId: kundeIdVomAufrufer }: VorgangProps) {
    const isAnfrageContext = zuordnung?.typ === 'ANFRAGE';
    const entityId = zuordnung?.id;
    const [zuletztGeladen, setZuletztGeladen] = useState<GeladenerVorgang | null>(null);
    const geladen = zuletztGeladen && zuletztGeladen.fuer === zuordnung ? zuletztGeladen : null;

    const propProjekt = zuordnung?.typ === 'PROJEKT' && zuordnung.id === projektId ? projekt : undefined;
    const propAnfrage = zuordnung?.typ === 'ANFRAGE' && zuordnung.id === anfrageId ? anfrage : undefined;
    const effectiveProjekt = propProjekt || geladen?.projekt;
    const entityName = effectiveProjekt?.bauvorhaben || propAnfrage?.bauvorhaben
        || zuordnung?.titel || geladen?.name || '';

    useEffect(() => {
        if (!zuordnung) return;
        let abgebrochen = false;
        void ladeVorgang(zuordnung).then(vorgang => { if (!abgebrochen) setZuletztGeladen(vorgang); });
        return () => { abgebrochen = true; };
    }, [zuordnung]);

    // Merge: Props + Backend (dedupliziert)
    const projektKundenEmails = effectiveProjekt?.kundenEmails;
    const kundeDtoKundenEmails = effectiveProjekt?.kundeDto?.kundenEmails;
    const anfrageKundenEmails = propAnfrage?.kundenEmails;
    const fetchedEmails = geladen?.emails ?? KEINE_ADRESSEN;
    const kundenEmails = useMemo(() => {
        const emails: string[] = [];
        fuegeHinzu(emails, projektKundenEmails);
        fuegeHinzu(emails, kundeDtoKundenEmails);
        fuegeHinzu(emails, anfrageKundenEmails);
        fuegeHinzu(emails, fetchedEmails);
        return emails;
    }, [projektKundenEmails, kundeDtoKundenEmails, anfrageKundenEmails, fetchedEmails]);

    // Vorschläge ohne Doppelte in anderer Schreibweise.
    const availableEmails = useMemo(() => {
        const emails: string[] = [];
        kundenEmails.forEach(e => {
            if (e && !emails.some(existing => existing.toLowerCase() === e.toLowerCase())) emails.push(e);
        });
        return emails;
    }, [kundenEmails]);

    // Der Kunde vom Aufrufer gilt nur, solange die Mail zu dessen Vorgang gehört.
    const vomAufrufer = !zuordnung || zuordnung.id === (isAnfrageContext ? anfrageId : projektId);
    const kundeId = (vomAufrufer ? kundeIdVomAufrufer : undefined) ?? propProjekt?.kundenId ?? geladen?.kundeId;
    const kundenName = propProjekt?.kunde ?? propAnfrage?.kundenName ?? geladen?.kundenName;

    return {
        isAnfrageContext, entityId, entityName, kundenEmails, availableEmails, kundeId, kundenName,
        schluessel: vorgangSchluessel(zuordnung),
        laedt: !!zuordnung && !geladen,
        fehlgeschlagen: !!geladen?.fehler && !propProjekt && !propAnfrage,
    };
}
