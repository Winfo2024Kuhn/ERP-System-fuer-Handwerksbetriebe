import { useCallback, useEffect, useRef, useState } from 'react';
import { FileText } from 'lucide-react';
import { Button } from '../../../components/ui/button';
import { useToast } from '../../../components/ui/toast';
import { ZuordnungModal } from '../../../components/ZuordnungModal';
import { fehlerText } from '../../../lib/apiFehler';
import { useFinanzenSichtbarkeit } from '../../finanzen/useFinanzenSichtbarkeit';
import { BelegkostenDialog, type BelegkostenDialogGriff } from './BelegkostenDialog';
import { ladeOffeneBelegeAnzahl, type OffenerBeleg } from './belegkostenApi';
import { BelegPruefenFenster } from './BelegPruefenFenster';

interface Props {
    /** Zählt hoch, wenn die Seite neu lädt; dann holt der Knopf auch seine Zahl frisch. */
    stand: number;
    /** Ein Beleg wurde zugeordnet oder geändert: Die Bestellungen neu laden. */
    onGeaendert: () => void;
}

/** Knopf „Belegkosten zuordnen (n)“ auf der Seite Bestellungen samt Liste, Zuordnung und Prüf-Fenster. */
export function BelegkostenKnopf({ stand, onGeaendert }: Props) {
    const toast = useToast();
    const darfPruefen = useFinanzenSichtbarkeit() === true;
    /** `undefined` = noch nicht geladen, `null` = kein Recht auf Belege. */
    const [anzahl, setAnzahl] = useState<number | null | undefined>(undefined);
    const [version, setVersion] = useState(0);
    const [listeOffen, setListeOffen] = useState(false);
    const [zuordnen, setZuordnen] = useState<OffenerBeleg | null>(null);
    const [pruefenId, setPruefenId] = useState<number | null>(null);
    const liste = useRef<BelegkostenDialogGriff>(null);

    useEffect(() => {
        const abbruch = new AbortController();
        ladeOffeneBelegeAnzahl(abbruch.signal)
            .then(neu => { if (!abbruch.signal.aborted) setAnzahl(neu); })
            .catch((err: unknown) => {
                if (!abbruch.signal.aborted) toast.error(fehlerText(err, 'Die Belege konnten nicht geladen werden.'));
            });
        return () => abbruch.abort();
    }, [stand, version, toast]);

    const geaendert = useCallback(() => {
        setVersion(v => v + 1);
        liste.current?.neuLaden();
        onGeaendert();
    }, [onGeaendert]);

    if (anzahl === null) return null;
    return (
        <>
            <Button variant="outline" size="sm" onClick={() => setListeOffen(true)}
                className="text-slate-700 border-slate-300 hover:bg-rose-50 hover:text-rose-700 hover:border-rose-300">
                <FileText className="w-4 h-4" aria-hidden="true" />
                Belegkosten zuordnen{anzahl === undefined ? '' : ` (${anzahl})`}
            </Button>
            {listeOffen && (
                <BelegkostenDialog
                    ref={liste}
                    onClose={() => setListeOffen(false)}
                    onZuordnen={beleg => { setListeOffen(false); setZuordnen(beleg); }}
                    onPruefen={darfPruefen ? beleg => setPruefenId(beleg.id) : undefined}
                >
                    {pruefenId !== null && (
                        <BelegPruefenFenster belegId={pruefenId} onClose={() => setPruefenId(null)}
                            onGeaendert={() => { setPruefenId(null); geaendert(); }} />
                    )}
                </BelegkostenDialog>
            )}
            {zuordnen && (
                <ZuordnungModal
                    belegId={zuordnen.id}
                    dokumentNummer={zuordnen.belegNummer || zuordnen.originalDateiname}
                    lieferantName={zuordnen.lieferantName}
                    pdfUrl={zuordnen.pdfUrl}
                    previewMimeType={zuordnen.mimeType}
                    onClose={() => setZuordnen(null)}
                    onSuccess={() => { toast.success('Beleg zugeordnet.'); geaendert(); }}
                />
            )}
        </>
    );
}
