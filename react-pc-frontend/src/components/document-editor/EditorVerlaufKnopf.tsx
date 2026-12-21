import { useState } from 'react';
import { History, Loader2 } from 'lucide-react';
import { Button } from '../ui/button';
import { useToast } from '../ui/toast';
import { DokumentVerlaufDrawer } from '../dokument/DokumentVerlaufDrawer';
import type { AusgangsGeschaeftsDokument } from './types';

interface Props {
    dokument: AusgangsGeschaeftsDokument;
    /**
     * Speichert offene Änderungen, bevor der Verlauf aufgeht. Sonst stimmt
     * „Seit dem letzten Export geändert“ nicht mit dem überein, was man sieht.
     */
    vorOeffnen: () => Promise<void>;
}

/** Knopf „Verlauf“ in der Kopfzeile des Dokumenteditors: Stände und Protokoll des Dokuments. */
export function EditorVerlaufKnopf({ dokument, vorOeffnen }: Props) {
    const [offen, setOffen] = useState(false);
    const [speichert, setSpeichert] = useState(false);
    const toast = useToast();

    const oeffnen = async () => {
        setSpeichert(true);
        try {
            await vorOeffnen();
        } catch {
            // Der Verlauf geht trotzdem auf; er zeigt dann den zuletzt gespeicherten Inhalt.
            toast.error('Deine letzten Änderungen konnten nicht gespeichert werden. Der Verlauf zeigt den zuletzt gespeicherten Inhalt.');
        } finally {
            setSpeichert(false);
        }
        setOffen(true);
    };

    return (
        <>
            <Button
                variant="ghost"
                size="sm"
                onClick={() => void oeffnen()}
                disabled={speichert}
                aria-label="Verlauf und Stände"
                title="Verlauf und Stände: ein Stand bei jedem Export, dazu das Protokoll"
                className="h-7 w-7 p-0 rounded-md text-slate-500 hover:text-slate-900"
            >
                {speichert
                    ? <Loader2 className="w-3.5 h-3.5 motion-safe:animate-spin" aria-hidden="true" />
                    : <History className="w-3.5 h-3.5" aria-hidden="true" />}
            </Button>
            <DokumentVerlaufDrawer
                open={offen}
                onOpenChange={setOffen}
                dokumentId={dokument.id}
                dokumentNummer={dokument.dokumentNummer}
                dokument={dokument}
                imEditor
            />
        </>
    );
}
