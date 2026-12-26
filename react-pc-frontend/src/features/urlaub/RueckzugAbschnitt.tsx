import { AlertTriangle, Calendar, Check, Loader2, Undo2, X } from 'lucide-react';
import { Button } from '../../components/ui/button';
import { Card } from '../../components/ui/card';
import { useConfirm } from '../../components/ui/confirm-dialog';
import { MehrLadenLeiste } from '../../components/ui/mehr-laden-leiste';
import type { NachladeListe } from '../../hooks/useNachladeListe';
import { stornoRueckfrage } from '../../lib/antragStorno';
import { AntragArtChip } from './AntragArtChip';
import { Bemerkung } from './AntragKarte';
import type { Rueckzugsanfrage } from './genehmigenApi';
import { typText, vomZeitraum, zeitraumText } from './urlaubsTexte';
import type { useAntragEntscheidung } from './useAntragEntscheidung';

interface RueckzugAbschnittProps {
    liste: NachladeListe<Rueckzugsanfrage>;
    entscheidung: ReturnType<typeof useAntragEntscheidung>;
}

/** Genehmigte Anträge, die ein Mitarbeiter zurückziehen möchte. Steht nur da, wenn es welche gibt. */
export function RueckzugAbschnitt({ liste, entscheidung }: RueckzugAbschnittProps) {
    if (liste.eintraege.length === 0) return null;
    return (
        <section aria-labelledby="moechten-zurueckziehen" className="space-y-3">
            <h2 id="moechten-zurueckziehen" className="flex items-center gap-2 text-lg font-semibold text-slate-900"><Undo2 aria-hidden="true" className="h-5 w-5 text-slate-500" />Möchten zurückziehen</h2>
            {liste.eintraege.map((anfrage) => <Anfrage key={anfrage.id} anfrage={anfrage} entscheidung={entscheidung} />)}
            {liste.gesamt > liste.eintraege.length && <MehrLadenLeiste angezeigt={liste.eintraege.length} gesamt={liste.gesamt} laedtMehr={liste.laedtMehr} onMehrLaden={liste.mehrLaden} />}
        </section>
    );
}

function Anfrage({ anfrage, entscheidung: { laeuftId, entscheide } }: { anfrage: Rueckzugsanfrage; entscheidung: RueckzugAbschnittProps['entscheidung'] }) {
    const confirm = useConfirm();
    const laeuft = laeuftId === anfrage.id;
    const worum = `${anfrage.typ === 'KRANKHEIT' ? 'Krankmeldung' : typText(anfrage.typ)} von ${anfrage.mitarbeiterName} ${vomZeitraum(anfrage)}`;

    const genehmigen = async () => {
        const weiter = await confirm({
            title: 'Zurückziehen genehmigen?', message: `${worum}. ${stornoRueckfrage(anfrage.typ).message}`,
            confirmLabel: 'Zurückziehen genehmigen', variant: 'warning', standardFokus: 'abbrechen',
        });
        if (weiter) await entscheide(anfrage.id, 'rueckzug/genehmigen', 'Zurückziehen genehmigt. Der Antrag ist storniert.', 'Das Zurückziehen konnte nicht genehmigt werden.');
    };
    const ablehnen = async () => {
        const weiter = await confirm({ title: 'Zurückziehen ablehnen?', message: `${worum} bleibt bestehen.`, confirmLabel: 'Ablehnen', variant: 'warning' });
        if (weiter) await entscheide(anfrage.id, 'rueckzug/ablehnen', 'Zurückziehen abgelehnt. Der Antrag bleibt genehmigt.', 'Das Zurückziehen konnte nicht abgelehnt werden.');
    };

    return (
        <Card data-antrag-id={anfrage.id} className="flex flex-col justify-between gap-4 p-4 transition-shadow md:flex-row md:items-center">
            <div className="min-w-0">
                <AntragArtChip typ={anfrage.typ} />
                <h3 className="mt-1 text-lg font-bold text-slate-900">{anfrage.mitarbeiterName}</h3>
                <p className="mt-1 flex items-center gap-1 text-sm text-slate-600"><Calendar aria-hidden="true" className="h-4 w-4" /><span className="tabular-nums">{zeitraumText(anfrage)}</span></p>
                {anfrage.bemerkung && <Bemerkung text={anfrage.bemerkung} />}
                {anfrage.schonBegonnen && (
                    <p className="mt-2 flex items-start gap-2 text-sm text-amber-800"><AlertTriangle aria-hidden="true" className="mt-0.5 h-4 w-4 shrink-0" /><span>Läuft schon oder ist vorbei. Beim Genehmigen wird der ganze Zeitraum storniert.</span></p>
                )}
            </div>
            <div className="flex shrink-0 items-center gap-2">
                <Button type="button" variant="outline" size="sm" disabled={laeuft} onClick={() => void ablehnen()}><X aria-hidden="true" className="mr-1 h-4 w-4" /> Ablehnen</Button>
                <Button type="button" size="sm" disabled={laeuft} onClick={() => void genehmigen()}>
                    {laeuft ? <Loader2 aria-hidden="true" className="mr-1 h-4 w-4 motion-safe:animate-spin" /> : <Check aria-hidden="true" className="mr-1 h-4 w-4" />} Zurückziehen genehmigen
                </Button>
            </div>
        </Card>
    );
}
