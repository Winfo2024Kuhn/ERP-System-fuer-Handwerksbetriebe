import { useState } from 'react';
import type { LieferantDokument } from '../../../types';
import { useToast } from '../../../components/ui/toast';
import { useConfirm } from '../../../components/ui/confirm-dialog';
import { useKonfliktMeldung } from '../../../components/lock/useKonfliktMeldung';
import type { DokumentFormular, FormularFeld, FormularSicht } from './dokumentFormular';
import { pruefeUndBaue } from './dokumentPayload';
import type { DokumentZuordnung } from './useDokumentZuordnung';

export interface GespeichertInfo {
    /** Die Zuordnung wurde mitgeschickt – der Aufrufer lädt seine Liste neu. */
    zuordnungGeaendert: boolean;
}

interface Optionen {
    dokument: LieferantDokument | null;
    formular: DokumentFormular;
    sicht: FormularSicht;
    /** `null`, wenn der Dialog keinen Abschnitt „Zuordnung“ zeigt. */
    zuordnung: DokumentZuordnung | null;
    setFehler: (fehler: Partial<Record<FormularFeld, string>>) => void;
    onGespeichert?: (dokument: LieferantDokument, info: GespeichertInfo) => void;
    schliessen: () => void;
}

const SPEICHERN_FEHLER = 'Das Dokument konnte nicht gespeichert werden.';

/** Bei 400 und 403 (z. B. Rechnung schon freigegeben) sagt der Server in Klartext, was nicht passt; sonst der allgemeine Text. */
async function serverMeldung(res: Response): Promise<string> {
    if (res.status !== 400 && res.status !== 403) return SPEICHERN_FEHLER;
    const body = await res.json().catch(() => null);
    return body && typeof body.message === 'string' && body.message.trim() ? body.message : SPEICHERN_FEHLER;
}

/**
 * Ein Klick auf „Speichern“: erst alle Eingaben prüfen, dann die Angaben (PUT) und,
 * nur wenn geändert, die Zuordnung senden. Jeder Fehler kommt als Toast und im Dialog.
 */
export function useDokumentSpeichern({ dokument, formular, sicht, zuordnung, setFehler, onGespeichert, schliessen }: Optionen) {
    const toast = useToast();
    const bestaetigen = useConfirm();
    const { pruefeAntwort } = useKonfliktMeldung('Dokument');
    const [laeuft, setLaeuft] = useState(false);
    const [fehlerText, setFehlerText] = useState<string | null>(null);

    const melde = (meldung: string) => {
        setFehlerText(meldung);
        toast.error(meldung);
    };

    const speichern = async () => {
        if (!dokument) return;
        setFehlerText(null);
        const pruefung = pruefeUndBaue(formular, sicht);
        if (!pruefung.ok) {
            setFehler({ [pruefung.feld]: pruefung.meldung });
            melde(pruefung.meldung);
            return;
        }
        setFehler({});
        const zuordnungFehler = zuordnung?.pruefe() ?? null;
        if (zuordnungFehler) {
            melde(zuordnungFehler);
            return;
        }
        if (zuordnung?.wirdEntfernt) {
            const ziele = zuordnung.gespeicherteZiele.map(z => `„${z}“`).join(', ');
            const ok = await bestaetigen({
                title: 'Zuordnung entfernen?',
                message: zuordnung.gutschrift
                    ? `Die Gutschrift ist dann ${ziele} nicht mehr zugeordnet und senkt dort keine Kosten mehr.`
                    : `Die Rechnung ist dann ${ziele} nicht mehr zugeordnet, die Kosten erscheinen dort nicht mehr.`,
                confirmLabel: 'Zuordnung entfernen',
                variant: 'danger',
            });
            if (!ok) return;
        }

        setLaeuft(true);
        try {
            const res = await fetch(`/api/lieferant-dokumente/${dokument.id}`, {
                method: 'PUT',
                headers: { 'Content-Type': 'application/json' },
                body: JSON.stringify(pruefung.payload),
            });
            // 409: die Neu-laden-Meldung übernimmt. Der Server nennt den Grund, z. B. einen schon kontrollierten Lieferschein.
            if (await pruefeAntwort(res, { serverMeldung: true })) return;
            if (!res.ok) throw new Error(await serverMeldung(res));
            const gespeichert: LieferantDokument = await res.json();

            let zuordnungGeaendert = false;
            try {
                zuordnungGeaendert = (await zuordnung?.speichern()) ?? false;
            } catch (err) {
                const grund = err instanceof Error && err.message !== 'Failed to fetch' ? err.message : 'Verbindung prüfen und erneut speichern.';
                onGespeichert?.(gespeichert, { zuordnungGeaendert: false });
                melde(`Angaben gespeichert, Zuordnung nicht: ${grund}`);
                return;
            }
            onGespeichert?.(gespeichert, { zuordnungGeaendert });
            toast.success(zuordnungGeaendert ? 'Dokument und Zuordnung gespeichert.' : 'Dokument gespeichert.');
            schliessen();
        } catch (err) {
            melde(err instanceof Error && err.message !== 'Failed to fetch' ? err.message : `${SPEICHERN_FEHLER} Bitte die Verbindung prüfen.`);
        } finally {
            setLaeuft(false);
        }
    };

    return { speichern, laeuft, fehlerText };
}
