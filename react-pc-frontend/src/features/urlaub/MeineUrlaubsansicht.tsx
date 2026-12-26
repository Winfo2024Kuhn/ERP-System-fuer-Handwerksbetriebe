import { useState } from 'react';
import { CalendarCheck, UserX } from 'lucide-react';
import { useAuth } from '../../auth/AuthContext';
import { Button, LinkKnopf } from '../../components/ui/button';
import { Card } from '../../components/ui/card';
import { LadenOderFehler } from '../../components/ui/laden-oder-fehler';
import { useToast } from '../../components/ui/toast';
import { useGeladeneDaten } from '../../hooks/useGeladeneDaten';
import { useNachladeListe } from '../../hooks/useNachladeListe';
import { refreshNotifications } from '../../lib/notificationRefresh';
import { AntragFormular } from './AntragFormular';
import { MeineAntraege, type AntragFilter } from './MeineAntraege';
import { ladeMeineAntraege, ladeMeinUrlaub, type MeinAntrag, type MeinUrlaub } from './meinUrlaubApi';
import { ResturlaubKarte } from './ResturlaubKarte';
import { abwesenheitLink, zeitraumText } from './urlaubsTexte';

/** Die eigenen Abwesenheiten: Resturlaub, Antrag stellen, alle eigenen Anträge samt Verlauf. */
export function MeineUrlaubsansicht() {
    const toast = useToast();
    const { daten: konto, fehler, neuLaden } = useGeladeneDaten('mein-urlaub', ladeMeinUrlaub, toast.error);
    if (!konto) return <LadenOderFehler text="Dein Urlaub wird geladen …" fehler={fehler} onErneut={neuLaden} />;
    return konto.mitarbeiterZugeordnet ? <Inhalt konto={konto} kontoNeuLaden={neuLaden} /> : <OhneMitarbeiter />;
}

function Inhalt({ konto, kontoNeuLaden }: { konto: MeinUrlaub; kontoNeuLaden: () => void }) {
    const toast = useToast();
    const [filter, setFilter] = useState<AntragFilter>('ALLE');
    const liste = useNachladeListe<MeinAntrag>(filter, (seite, signal) => ladeMeineAntraege(filter === 'ALLE' ? null : filter, seite, signal), toast.error);
    const [genehmigt, setGenehmigt] = useState<MeinAntrag | null>(null);
    // Zählt hoch, wenn sich der Resturlaub geändert hat: Die Vorschau rechnet dann neu.
    const [stand, setStand] = useState(0);

    const nachAenderung = () => {
        kontoNeuLaden();
        setStand((s) => s + 1);
        refreshNotifications();
    };
    const nachAntrag = (antrag: MeinAntrag) => {
        setGenehmigt(antrag.abwesenheitVorschlagen ? antrag : null);
        // Unter „Abgelehnt“ wäre der neue Antrag nicht zu sehen.
        setFilter('ALLE');
        liste.neuLaden();
        nachAenderung();
    };
    const nachRueckzug = (antrag: MeinAntrag) => {
        if (filter === 'ALLE') liste.ersetze(antrag); else liste.neuLaden();
        nachAenderung();
    };
    return (
        <div className="space-y-6">
            {genehmigt && <Genehmigt antrag={genehmigt} onSchliessen={() => setGenehmigt(null)} />}
            <div className="grid items-start gap-5 lg:grid-cols-[18rem_minmax(0,1fr)]">
                <ResturlaubKarte konto={konto} />
                <AntragFormular stand={stand} onGestellt={nachAntrag} />
            </div>
            <MeineAntraege liste={liste} filter={filter} onFilter={setFilter} onZurueckgezogen={nachRueckzug} />
        </div>
    );
}

/** Gleich nach dem Antrag, wenn er sofort gilt: Jetzt denkt man noch an die automatische Antwort. */
function Genehmigt({ antrag, onSchliessen }: { antrag: MeinAntrag; onSchliessen: () => void }) {
    return (
        <Card role="region" aria-label="Dein Urlaub ist genehmigt" className="flex flex-wrap items-center gap-4 p-5">
            <span className="flex h-10 w-10 shrink-0 items-center justify-center rounded-lg bg-emerald-50 text-emerald-700 ring-1 ring-emerald-200"><CalendarCheck aria-hidden="true" className="h-5 w-5" /></span>
            <div className="min-w-0 flex-1">
                <p className="font-semibold text-slate-900">Dein Urlaub ist genehmigt</p>
                <p className="text-sm text-slate-700">{zeitraumText(antrag)}. Soll dein Postfach in dieser Zeit automatisch antworten?</p>
            </div>
            <div className="flex items-center gap-2">
                <Button type="button" variant="ghost" onClick={onSchliessen}>Nicht nötig</Button>
                <LinkKnopf to={abwesenheitLink(antrag)}>Abwesenheit einstellen</LinkKnopf>
            </div>
        </Card>
    );
}

function OhneMitarbeiter() {
    const { isAdmin } = useAuth();
    return (
        <Card className="flex flex-col items-center px-6 py-12 text-center">
            <span className="flex h-14 w-14 items-center justify-center rounded-lg bg-slate-100 text-slate-600"><UserX aria-hidden="true" className="h-7 w-7" /></span>
            <p className="mt-4 max-w-prose text-slate-900">Dir ist noch kein Mitarbeiter zugeordnet. Das macht ein Admin in der Benutzerverwaltung.</p>
            {isAdmin && <LinkKnopf to="/benutzer" variant="outline" className="mt-5">Zur Benutzerverwaltung</LinkKnopf>}
        </Card>
    );
}
