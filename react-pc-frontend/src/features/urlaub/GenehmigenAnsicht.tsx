import { useState, type ReactNode } from 'react';
import { useSearchParams } from 'react-router-dom';
import { Card } from '../../components/ui/card';
import { useConfirm } from '../../components/ui/confirm-dialog';
import { LadenOderFehler } from '../../components/ui/laden-oder-fehler';
import { MehrLadenLeiste } from '../../components/ui/mehr-laden-leiste';
import { Select } from '../../components/ui/select-custom';
import { useToast } from '../../components/ui/toast';
import { useNachladeListe } from '../../hooks/useNachladeListe';
import { resturlaubSchluessel, useResturlaubJeAntrag } from '../../hooks/useResturlaubJeAntrag';
import { stornoRueckfrage } from '../../lib/antragStorno';
import { cn } from '../../lib/utils';
import { AntragKarte } from './AntragKarte';
import { AttestDialog } from './AttestDialog';
import { ladeAntraege, ladeRueckzuege, type Rueckzugsanfrage, type Urlaubsantrag } from './genehmigenApi';
import type { AntragStatus } from './meinUrlaubApi';
import { RueckzugAbschnitt } from './RueckzugAbschnitt';
import { istAntragStatus } from './urlaubsTexte';
import { useAntragAusLink } from './useAntragAusLink';
import { useAntragEntscheidung } from './useAntragEntscheidung';
import { useKrankmeldungsHinweise } from './useKrankmeldungsHinweise';

const FILTER: { value: AntragStatus; label: string; leer: string }[] = [
    { value: 'OFFEN', label: 'Offene Anträge', leer: 'Keine offenen Anträge.' },
    { value: 'GENEHMIGT', label: 'Genehmigte Anträge', leer: 'Keine genehmigten Anträge.' },
    { value: 'ABGELEHNT', label: 'Abgelehnte Anträge', leer: 'Keine abgelehnten Anträge.' },
    { value: 'STORNIERT', label: 'Stornierte Anträge', leer: 'Keine stornierten Anträge.' },
];

/** Admin-Ansicht: Anträge aller Mitarbeiter genehmigen, ablehnen, stornieren und Rückzüge entscheiden. */
export function GenehmigenAnsicht({ umschalter }: { umschalter?: ReactNode }) {
    const confirm = useConfirm();
    const toast = useToast();
    const [params] = useSearchParams();
    const [filter, setFilter] = useState<AntragStatus>(() => {
        const status = params.get('status');
        return istAntragStatus(status) ? status : 'OFFEN';
    });
    const { eintraege: antraege, gesamt, laedt, laedtMehr, fehler, mehrLaden, neuLaden } = useNachladeListe<Urlaubsantrag>(filter, (seite, signal) => ladeAntraege(filter, seite, signal), toast.error);
    const rueckzuege = useNachladeListe<Rueckzugsanfrage>('rueckzuege', ladeRueckzuege, toast.error);
    const gewaehlt = FILTER.find((f) => f.value === filter)!;
    const resturlaub = useResturlaubJeAntrag(antraege);
    const hinweise = useKrankmeldungsHinweise(antraege);
    const entscheidung = useAntragEntscheidung(() => { neuLaden(); rueckzuege.neuLaden(); });
    const { laeuftId, entscheide } = entscheidung;
    useAntragAusLink([...rueckzuege.eintraege, ...antraege].map((a) => a.id), setFilter);

    const [attestFrage, setAttestFrage] = useState<Urlaubsantrag | null>(null);
    const genehmige = (id: number, urlaubZurueck?: boolean) =>
        entscheide(id, 'approve', 'Antrag genehmigt.', 'Der Antrag konnte nicht genehmigt werden.', urlaubZurueck);

    const genehmigen = async (antrag: Urlaubsantrag) => {
        if (antrag.typ === 'KRANKHEIT' && antrag.urlaubstageImZeitraum > 0) { setAttestFrage(antrag); return; }
        if (!await confirm({ title: 'Genehmigen', message: 'Urlaubsantrag genehmigen?', variant: 'info', confirmLabel: 'Genehmigen' })) return;
        await genehmige(antrag.id);
    };
    const ablehnen = async (id: number) => {
        if (!await confirm({ title: 'Ablehnen', message: 'Urlaubsantrag ablehnen?', variant: 'danger', confirmLabel: 'Ablehnen' })) return;
        await entscheide(id, 'reject', 'Antrag abgelehnt.', 'Der Antrag konnte nicht abgelehnt werden.');
    };
    const stornieren = async (antrag: Urlaubsantrag) => {
        if (!await confirm({ ...stornoRueckfrage(antrag.typ), variant: 'danger', confirmLabel: 'Stornieren' })) return;
        await entscheide(antrag.id, 'storno', 'Antrag storniert.', 'Der Antrag konnte nicht storniert werden.');
    };

    return (
        <div className="space-y-6">
            <div className="flex flex-wrap items-center justify-between gap-4">
                {umschalter}
                <div className="w-full md:w-64"><Select value={filter} onChange={(wert) => setFilter(wert as AntragStatus)} options={FILTER} /></div>
            </div>
            <RueckzugAbschnitt liste={rueckzuege} entscheidung={entscheidung} />
            {/* Sonst liefen Rückzüge und neue Anträge ineinander. */}
            {rueckzuege.eintraege.length > 0 && <h2 className="text-lg font-semibold text-slate-900">{gewaehlt.label}</h2>}
            {fehler || (laedt && antraege.length === 0) ? <LadenOderFehler text="Anträge werden geladen …" fehler={fehler} onErneut={neuLaden} />
                : antraege.length === 0 ? <Card className="px-6 py-12 text-center text-slate-700">{gewaehlt.leer}</Card> : (
                    <div className={cn('space-y-4 transition-opacity', laedt && 'opacity-60')}>
                        {antraege.map((antrag) => (
                            <AntragKarte key={antrag.id} antrag={antrag} resturlaub={antrag.typ === 'URLAUB' ? resturlaub[resturlaubSchluessel(antrag)] : undefined} hinweise={hinweise[antrag.id] ?? []}
                                laeuft={laeuftId === antrag.id} onGenehmigen={() => void genehmigen(antrag)} onAblehnen={() => void ablehnen(antrag.id)} onStornieren={() => void stornieren(antrag)} />
                        ))}
                        <MehrLadenLeiste angezeigt={antraege.length} gesamt={gesamt} laedtMehr={laedtMehr} onMehrLaden={mehrLaden} />
                    </div>
                )}
            {attestFrage && (
                <AttestDialog
                    antrag={attestFrage}
                    onAntwort={(urlaubZurueck) => { setAttestFrage(null); void genehmige(attestFrage.id, urlaubZurueck); }}
                    onAbbrechen={() => setAttestFrage(null)}
                />
            )}
        </div>
    );
}
