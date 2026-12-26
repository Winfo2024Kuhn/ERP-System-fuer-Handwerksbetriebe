import { useCallback, useEffect, useMemo, useState } from 'react';
import { CalendarOff, PenLine } from 'lucide-react';
import { useSearchParams } from 'react-router-dom';
import { AbwesenheitBereich } from '../features/email/abwesenheit/AbwesenheitBereich';
import { liesZeitraum } from '../features/email/abwesenheit/abwesenheitEntwurf';
import { SignaturBereich } from '../features/email/signatur/SignaturBereich';
import { heuteIso } from '../lib/datum';
import { UngespeichertBereich } from './themen/UngespeichertBereich';
import { useUngespeichertWache } from './themen/useUngespeichert';
import { Reiter, ReiterPanel } from './ui/reiter';

type ReiterId = 'signaturen' | 'abwesenheit';

const REITER = [
    { id: 'signaturen' as const, label: 'Signaturen', icon: <PenLine aria-hidden="true" className="h-4 w-4" /> },
    { id: 'abwesenheit' as const, label: 'Abwesenheit', icon: <CalendarOff aria-hidden="true" className="h-4 w-4" /> },
];

/**
 * Reiterrahmen der E-Mail-Einstellungen. Der Reiter steht in der Adresse
 * (`?reiter=abwesenheit`), der Vorschlag der Glocke bringt mit `von` und `bis`
 * gleich den Zeitraum mit. Ein Reiter lädt beim ersten Öffnen und bleibt danach
 * stehen, damit Eingaben den Wechsel überleben. Beim Verlassen der Seite kommt
 * deshalb eine gemeinsame Rückfrage für beide Reiter.
 */
export default function EmailSettings() {
    const wache = useUngespeichertWache();
    const [params, setParams] = useSearchParams();
    const aktiv: ReiterId = params.get('reiter') === 'abwesenheit' ? 'abwesenheit' : 'signaturen';
    const [besucht, setBesucht] = useState<ReiterId[]>([aktiv]);
    if (!besucht.includes(aktiv)) setBesucht([...besucht, aktiv]);

    const mitZeitraum = params.has('von') || params.has('bis');
    const vorbelegung = useMemo(() => (mitZeitraum ? liesZeitraum(params, heuteIso()) : null), [mitZeitraum, params]);
    const zeige = useCallback((id: ReiterId) => setParams(id === 'signaturen' ? {} : { reiter: id }, { replace: true }), [setParams]);
    const adresseAufraeumen = useCallback(() => zeige('abwesenheit'), [zeige]);
    // Unbrauchbare Daten übergehen: Sie sollen auch nicht in der Adresse stehen bleiben.
    useEffect(() => { if (mitZeitraum && !vorbelegung) adresseAufraeumen(); }, [mitZeitraum, vorbelegung, adresseAufraeumen]);

    return (
        <UngespeichertBereich wache={wache}>
            <div className="space-y-5">
                <Reiter reiter={REITER} aktiv={aktiv} onWechsel={zeige} ariaLabel="E-Mail-Einstellungen" idPrefix="email-einstellungen" />
                <ReiterPanel idPrefix="email-einstellungen" id="signaturen" hidden={aktiv !== 'signaturen'}>
                    {besucht.includes('signaturen') && <SignaturBereich />}
                </ReiterPanel>
                <ReiterPanel idPrefix="email-einstellungen" id="abwesenheit" hidden={aktiv !== 'abwesenheit'}>
                    {besucht.includes('abwesenheit') && <AbwesenheitBereich vorbelegung={vorbelegung} onVorbelegungFertig={adresseAufraeumen} />}
                </ReiterPanel>
            </div>
        </UngespeichertBereich>
    );
}
