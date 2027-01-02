import { useCallback, useRef, useState } from 'react';
import type { FolderType } from './emailCenterModel';

/** Ungelesene je Ordner für die Seitenleiste (Entwürfe: Anzahl). */
export interface OrdnerZaehler {
    inbox: number; sent: number; drafts: number; trash: number; spam: number; newsletter: number;
    starred: number; projects: number; offers: number; suppliers: number; taxAdvisors: number; unassigned: number;
}

const LEER: OrdnerZaehler = {
    inbox: 0, sent: 0, drafts: 0, trash: 0, spam: 0, newsletter: 0,
    starred: 0, projects: 0, offers: 0, suppliers: 0, taxAdvisors: 0, unassigned: 0,
};

const schluessel = (ordner: FolderType) => ordner === 'tax-advisors' ? 'taxAdvisors' : ordner;

type Stats = Record<string, number | undefined>;

/**
 * Zähler des E-Mail-Centers aus `GET /api/emails/stats` und `/api/emails/drafts/count`. Spam, Newsletter und
 * Papierkorb zählen nur die letzten 30 Tage (wie ihre Listen). `gesamt` (je Ordner-ID) speist „X von Y“ in der Fußzeile.
 * `alsGelesen` senkt die Zahl sofort; die genauen Zahlen holt danach `laden`.
 */
export function useEmailOrdnerZaehler() {
    const [zaehler, setZaehler] = useState<OrdnerZaehler>(LEER);
    const [gesamt, setGesamt] = useState<Record<string, number>>({});

    // Nur Antworten auf Abrufe ab `gueltigAb` zählen: Ältere kennen das eben Gelesene noch nicht.
    const abruf = useRef({ gestartet: 0, gueltigAb: 1 });

    // Ergebnisse erst in den Promise-Callbacks übernehmen (auch beim Aufruf aus Effekten).
    const laden = useCallback(() => {
        const nr = ++abruf.current.gestartet;
        return Promise.all([fetch('/api/emails/stats'), fetch('/api/emails/drafts/count')])
            .then(async ([statsRes, entwurfRes]) => {
                const entwuerfe = entwurfRes.ok ? ((await entwurfRes.json()) as { count?: number }).count || 0 : 0;
                if (!statsRes.ok) return;
                const s = (await statsRes.json()) as Stats;
                if (nr < abruf.current.gueltigAb) return;
                abruf.current.gueltigAb = nr;
                setZaehler({
                    inbox: s.inboxCount || 0, sent: s.sentCount || 0, drafts: entwuerfe, trash: s.trashCount || 0,
                    spam: s.spamCount || 0, newsletter: s.newsletterCount || 0, starred: s.starredCount || 0,
                    unassigned: s.unassignedCount || 0, projects: s.projectCount || 0, offers: s.offerCount || 0,
                    suppliers: s.supplierCount || 0, taxAdvisors: s.taxAdvisorCount || 0,
                });
                setGesamt({
                    inbox: s.inboxTotal || 0, sent: s.sentTotal || 0, drafts: entwuerfe, trash: s.trashTotal || 0,
                    spam: s.spamTotal || 0, newsletter: s.newsletterTotal || 0, starred: s.starredTotal || 0,
                    unassigned: s.unassignedTotal || 0, projects: s.projectTotal || 0, offers: s.offerTotal || 0,
                    suppliers: s.supplierTotal || 0, 'tax-advisors': s.taxAdvisorTotal || 0,
                });
            })
            // Nur die Zahlen der Seitenleiste; der nächste Abruf (alle 30 s) holt sie nach.
            .catch((err: unknown) => { console.error('Ordnerzahlen konnten nicht geladen werden', err); });
    }, []);

    /** `anzahl` E-Mails des Ordners wurden gelesen; ohne Angabe alle. */
    const alsGelesen = useCallback((ordner: FolderType, anzahl = Infinity) => {
        abruf.current.gueltigAb = abruf.current.gestartet + 1;
        setZaehler(alt => ({ ...alt, [schluessel(ordner)]: Math.max(0, alt[schluessel(ordner)] - anzahl) }));
    }, []);

    /** Ungelesene im ganzen Ordner laut Server; `null`, solange er noch nicht geantwortet hat. */
    const ungelesenIm = (ordner: FolderType) => gesamt[ordner] === undefined ? null : zaehler[schluessel(ordner)];

    return { zaehler, gesamt, laden, alsGelesen, ungelesenIm };
}
