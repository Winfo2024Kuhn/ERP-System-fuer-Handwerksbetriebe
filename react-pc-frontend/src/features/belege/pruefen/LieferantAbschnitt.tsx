import { Plus, Search } from 'lucide-react';
import { LieferantSearchModal, type LieferantSuchErgebnis } from '../../../components/LieferantSearchModal';
import { Button } from '../../../components/ui/button';
import { useToast } from '../../../components/ui/toast';
import { fehlerText } from '../../../lib/apiFehler';
import type { Beleg, Lieferant } from '../../../types';
import { LieferantModal } from '../../lieferanten/LieferantModal';
import { alsJson, kasseJson } from '../../kasse/anfrage';
import { PruefAbschnitt } from './PruefAbschnitt';
import { mitLieferant, type PruefFormular } from './pruefFormular';
import { useAehnlicherLieferant } from './useAehnlicherLieferant';

export type LieferantFenster = 'SUCHE' | 'NEU' | null;

interface Props {
    beleg: Beleg;
    f: PruefFormular;
    setze: (teil: Partial<PruefFormular>) => void;
    /** Rechnungen gehen nur mit Lieferant; bei Kassenbons ist er freiwillig. */
    pflicht: boolean;
    fenster: LieferantFenster;
    onFenster: (fenster: LieferantFenster) => void;
}

/** Von wem der Beleg ist. Fehlt der Lieferant, steht der ähnlichste schon als Vorschlag da. */
export function LieferantAbschnitt({ beleg, f, setze, pflicht, onFenster }: Props) {
    const gelesen = beleg.kiVorgeschlagenerLieferant?.trim() || null;
    const fehlt = !f.lieferantId;
    const aehnlich = useAehnlicherLieferant(fehlt && pflicht ? gelesen : null);
    const toast = useToast();
    const nimm = (lieferant: LieferantSuchErgebnis) => {
        setze(mitLieferant(beleg, f, lieferant));
        toast.success(`Lieferant ${lieferant.lieferantenname} zugeordnet.`);
    };
    const titel = pflicht ? 'Von wem ist die Rechnung?' : 'Von wem?';

    if (!fehlt || !pflicht) {
        return (
            <PruefAbschnitt titel={titel}>
                <div className="flex min-h-11 flex-wrap items-center gap-1 rounded-lg border border-slate-200 bg-slate-50 py-1.5 pl-3 pr-1.5">
                    <span className="min-w-0 flex-1 text-sm font-medium text-slate-900">
                        {f.lieferantName || <span className="font-normal text-slate-600">{gelesen ? `${gelesen}, kein Lieferant bei dir` : 'Kein Lieferant, muss auch nicht'}</span>}
                    </span>
                    {!fehlt && !pflicht && <Button type="button" variant="ghost" size="sm" className="max-lg:min-h-11" aria-label="Lieferant entfernen" onClick={() => setze({ lieferantId: 0, lieferantName: '' })}>Entfernen</Button>}
                    <Button type="button" variant="ghost" size="sm" className="max-lg:min-h-11" aria-label={fehlt ? 'Lieferant wählen' : 'Lieferant wechseln'} onClick={() => onFenster('SUCHE')}>{fehlt ? 'Wählen' : 'Wechseln'}</Button>
                </div>
            </PruefAbschnitt>
        );
    }
    return (
        <PruefAbschnitt titel={titel}>
            <div className="space-y-3 rounded-lg border border-amber-200 bg-amber-50 p-3 text-sm text-amber-950">
                <p>
                    {!gelesen ? 'Der Name war nicht zu lesen. Such den Lieferanten oder leg ihn neu an.'
                        : aehnlich ? <>Auf der Rechnung steht <strong>{gelesen}</strong>. So heißt bei dir noch kein Lieferant, aber dieser ist ähnlich:</>
                        : <>Auf der Rechnung steht <strong>{gelesen}</strong>. So heißt bei dir noch kein Lieferant.</>}
                </p>
                {aehnlich && (
                    <div className="flex items-center justify-between gap-3 rounded-lg border border-amber-200 bg-white py-1.5 pl-3 pr-1.5">
                        <span className="min-w-0"><span className="block font-medium text-slate-900">{aehnlich.lieferantenname}</span>{aehnlich.ort && <span className="text-slate-600">{aehnlich.ort}</span>}</span>
                        <Button type="button" variant="outline" size="sm" className="max-lg:min-h-11" onClick={() => nimm(aehnlich)}>Zuordnen</Button>
                    </div>
                )}
                <div className="flex flex-wrap gap-2">
                    <Button type="button" variant="outline" size="sm" className="max-lg:min-h-11" onClick={() => onFenster('NEU')}><Plus className="h-4 w-4" aria-hidden="true" />Neuer Lieferant</Button>
                    <Button type="button" variant="outline" size="sm" className="max-lg:min-h-11" onClick={() => onFenster('SUCHE')}><Search className="h-4 w-4" aria-hidden="true" />Anderen suchen</Button>
                </div>
            </div>
        </PruefAbschnitt>
    );
}

/** Suche und Neuanlage liegen über dem Prüffenster und außerhalb seiner Eingaben (Enter speichert sonst mit). */
export function LieferantFensterEbene({ beleg, f, setze, fenster, onFenster }: Omit<Props, 'pflicht'>) {
    const toast = useToast();
    const gelesen = beleg.kiVorgeschlagenerLieferant?.trim() ?? '';
    if (fenster === 'SUCHE') {
        return <LieferantSearchModal isOpen currentLieferantId={f.lieferantId || undefined} onClose={() => onFenster(null)}
            onSelect={(l) => { setze(mitLieferant(beleg, f, l)); toast.success(`Lieferant ${l.lieferantenname} zugeordnet.`); }} />;
    }
    if (fenster !== 'NEU') return null;
    const speichere = async (daten: Lieferant) => {
        try {
            const neu = await kasseJson<Lieferant>('/api/lieferanten', alsJson('POST', daten), 'Der Lieferant konnte nicht gespeichert werden.');
            setze(mitLieferant(beleg, f, { id: Number(neu.id), lieferantenname: neu.lieferantenname ?? daten.lieferantenname ?? '', vorauskasse: neu.vorauskasse ?? daten.vorauskasse }));
            toast.success(`Lieferant ${neu.lieferantenname ?? ''} gespeichert und zugeordnet.`);
            onFenster(null);
        } catch (err) {
            toast.error(fehlerText(err, 'Der Lieferant konnte nicht gespeichert werden.'));
        }
    };
    return <LieferantModal lieferant={{ id: '', lieferantenTyp: '', lieferantenname: gelesen, aliasName: '', eigeneKundennummer: '', kundenEmails: [] }} onClose={() => onFenster(null)} onSave={(l) => void speichere(l)} />;
}
