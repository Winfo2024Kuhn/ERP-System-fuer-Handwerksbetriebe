import { useState } from 'react';
import { AlertTriangle, Check, Eye, Users } from 'lucide-react';
import { HintergrundInfo } from '../../../ui/info-button';
import { SegmentAuswahl } from '../../../ui/segment-auswahl';
import { cn } from '../../../../lib/utils';
import { SaveButton, SettingsCard } from '../../settingsUi';
import { SICHT_ARTEN, type KalenderEinstellungen, type Sichtregel } from './kalenderEinstellungen';
import type { Abteilung } from './useKalenderEinstellungen';

const UMFANG = [
    { wert: 'alle', text: 'Alle' },
    { wert: 'abteilungen', text: 'Nur Abteilungen' },
];

const gleich = (a: Sichtregel[], b: Sichtregel[]) => JSON.stringify(a) === JSON.stringify(b);

interface SichtregelnKarteProps {
    gespeichert: Sichtregel[];
    abteilungen: Abteilung[];
    onSpeichern: (teil: Partial<KalenderEinstellungen>, erfolg: string) => Promise<KalenderEinstellungen | null>;
}

/**
 * Karte „Wer sieht was im Kalender“: je Art „Alle“ oder „Nur Abteilungen“ mit
 * den Abteilungen als Chips zum Anklicken.
 */
export function SichtregelnKarte({ gespeichert, abteilungen, onSpeichern }: SichtregelnKarteProps) {
    const [entwurf, setEntwurf] = useState<Sichtregel[]>(gespeichert);
    const [basis, setBasis] = useState<Sichtregel[]>(gespeichert);
    const [speichert, setSpeichert] = useState(false);
    const geaendert = !gleich(entwurf, basis);

    const aendere = (art: Sichtregel['art'], teil: Partial<Sichtregel>) =>
        setEntwurf(alt => alt.map(r => (r.art === art ? { ...r, ...teil } : r)));

    const umschalten = (regel: Sichtregel, abteilungId: number) => aendere(regel.art, {
        abteilungIds: regel.abteilungIds.includes(abteilungId)
            ? regel.abteilungIds.filter(i => i !== abteilungId)
            : [...regel.abteilungIds, abteilungId],
    });

    const speichern = async () => {
        if (!geaendert || speichert) return;
        setSpeichert(true);
        // Bei „Alle“ zählen keine Abteilungen; so speichert der Server es auch.
        const sichtregeln = entwurf.map(r => (r.nurAbteilungen ? r : { ...r, abteilungIds: [] }));
        const neu = await onSpeichern({ sichtregeln }, 'Sichtbarkeit im Kalender gespeichert.');
        if (neu) {
            setEntwurf(neu.sichtregeln);
            setBasis(neu.sichtregeln);
        }
        setSpeichert(false);
    };

    return (
        <SettingsCard
            icon={<Eye aria-hidden="true" className="h-5 w-5 text-rose-600" />}
            title="Wer sieht was im Kalender"
            info={<SichtInfo />}
            description={<p>Admin und Geschäftsführung sehen immer alles, jeder sieht seine eigenen Einträge. Für alle anderen legst du hier fest, was sie sehen.</p>}
        >
            <fieldset disabled={speichert} aria-label="Wer sieht was im Kalender" className="min-w-0 max-w-4xl">
                <ul className="divide-y divide-slate-100 rounded-lg border border-slate-200">
                    {SICHT_ARTEN.map(({ art, text }) => {
                        const regel = entwurf.find(r => r.art === art);
                        if (!regel) return null;
                        return (
                            <li key={art}>
                                <SichtZeile text={text} regel={regel} abteilungen={abteilungen}
                                    onUmfang={nur => aendere(art, { nurAbteilungen: nur })} onAbteilung={i => umschalten(regel, i)} />
                            </li>
                        );
                    })}
                </ul>
                <SaveButton onClick={() => void speichern()} saving={speichert} disabled={!geaendert}
                    title={!geaendert ? 'Keine Änderung zum Speichern.' : undefined}>
                    Sichtbarkeit speichern
                </SaveButton>
            </fieldset>
        </SettingsCard>
    );
}

interface SichtZeileProps {
    text: string;
    regel: Sichtregel;
    abteilungen: Abteilung[];
    onUmfang: (nurAbteilungen: boolean) => void;
    onAbteilung: (abteilungId: number) => void;
}

/** Eine Art: Name links, „Alle | Nur Abteilungen“ rechts, darunter bei Bedarf die Abteilungen. */
function SichtZeile({ text, regel, abteilungen, onUmfang, onAbteilung }: SichtZeileProps) {
    return (
        <div role="group" aria-label={text} className="space-y-3 px-4 py-3">
            <div className="flex flex-wrap items-center justify-between gap-3">
                <span className="text-sm font-medium text-slate-900">{text}</span>
                <SegmentAuswahl
                    beschriftung={`Wer sieht ${text}?`}
                    optionen={UMFANG}
                    wert={regel.nurAbteilungen ? 'abteilungen' : 'alle'}
                    onChange={wert => onUmfang(wert === 'abteilungen')}
                />
            </div>
            {regel.nurAbteilungen && (
                <div className="space-y-2">
                    {abteilungen.length === 0 ? (
                        <p className="text-sm text-slate-500">Es gibt noch keine Abteilungen. Lege sie unter „Abteilungen & Rechte“ an.</p>
                    ) : (
                        <div className="flex flex-wrap gap-1.5">
                            {abteilungen.map(a => {
                                const an = regel.abteilungIds.includes(a.id);
                                return (
                                    <button
                                        key={a.id}
                                        type="button"
                                        aria-pressed={an}
                                        onClick={() => onAbteilung(a.id)}
                                        className={cn(
                                            'inline-flex items-center gap-1 rounded-full border px-2.5 py-1 text-xs font-medium transition-colors',
                                            'focus:outline-none focus-visible:ring-2 focus-visible:ring-rose-500 disabled:cursor-not-allowed',
                                            an ? 'border-rose-300 bg-rose-50 text-rose-700 hover:bg-rose-100' : 'border-slate-200 bg-white text-slate-600 hover:bg-slate-50',
                                        )}
                                    >
                                        {an ? <Check aria-hidden="true" className="h-3.5 w-3.5" /> : <Users aria-hidden="true" className="h-3.5 w-3.5 text-slate-400" />}
                                        {a.name}
                                    </button>
                                );
                            })}
                        </div>
                    )}
                    {abteilungen.length > 0 && regel.abteilungIds.length === 0 && (
                        <p className="flex items-center gap-1.5 text-sm text-amber-800">
                            <AlertTriangle aria-hidden="true" className="h-4 w-4 shrink-0" />
                            Keine Abteilung gewählt: Das sehen nur Admin, Geschäftsführung und die Person selbst.
                        </p>
                    )}
                </div>
            )}
        </div>
    );
}

function SichtInfo() {
    return (
        <HintergrundInfo
            titel="Wer sieht was im Kalender"
            hintergrund="Admin und Geschäftsführung sehen immer alles, jeder sieht seine eigenen Einträge. Bei „Nur Abteilungen“ sehen den Eintrag nur Mitarbeiter in den gewählten Abteilungen."
            wirkung="Wer Krankheit nicht sehen darf, sieht nur „Abwesend“ ohne Grund und Notiz. Bei den anderen Arten fehlt der Eintrag ganz. Das gilt am PC und in der Handy-App gleich."
        />
    );
}
