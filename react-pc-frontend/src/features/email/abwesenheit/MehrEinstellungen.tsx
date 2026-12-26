import { useId, useRef } from 'react';
import { Plus } from 'lucide-react';
import { Aufklappbar } from '../../../components/ui/aufklappbar';
import { InfoAbschnitt, InfoButton } from '../../../components/ui/info-button';
import { Input } from '../../../components/ui/input';
import { Label } from '../../../components/ui/label';
import { Schalter } from '../../../components/ui/schalter';
import type { AbwesenheitEntwurf } from './abwesenheitEntwurf';
import type { Wer } from './abwesenheitTexte';
import { betreffLesbar, betreffRoh, lesbarerPlatzhalter, PLATZHALTER_TEXT, type PlatzhalterName } from './platzhalter';

const MAX_BETREFF = 300;
const MAX_TITEL = 200;

interface MehrEinstellungenProps {
    entwurf: AbwesenheitEntwurf;
    wer: Wer;
    signaturVorhanden: boolean;
    onChange: (teil: Partial<AbwesenheitEntwurf>) => void;
    /** Setzt den Platzhalter an die Schreibstelle der Nachricht. */
    onDatumEinfuegen: (name: PlatzhalterName) => void;
}

/** Seltenes: Name, Betreff, Signatur, Datum einfügen. Zugeklappt steht in der Zeile, was gerade gilt. */
export function MehrEinstellungen({ entwurf, wer, signaturVorhanden, onChange, onDatumEinfuegen }: MehrEinstellungenProps) {
    const betreff = betreffLesbar(entwurf.betreff);
    const stand = `Betreff „${betreff || 'Automatische Antwort'}“, ${entwurf.signaturAnhaengen ? 'mit' : 'ohne'} Signatur`;
    const eigene = wer.art === 'du';
    return (
        <Aufklappbar className="border-t border-slate-200 pt-4" titel={
            <span className="min-w-0 [overflow-wrap:anywhere]">Mehr Einstellungen <span className="block font-normal text-slate-600 sm:ml-1 sm:inline">{stand}</span></span>
        }>
            <div className="space-y-5">
                {wer.art === 'betrieb' && <NameFeld wert={entwurf.titel} onChange={(titel) => onChange({ titel })} />}
                <BetreffFeld wert={betreff} onChange={(neu) => onChange({ betreff: betreffRoh(neu) })} />
                <div>
                    <p className="text-sm text-slate-800">Datum in die Nachricht einfügen</p>
                    <div className="mt-1.5 flex flex-wrap items-center gap-2">
                        {(['start', 'ende'] as const).map((name) => <EinfuegeChip key={name} name={name} wohin="in die Nachricht" onClick={() => onDatumEinfuegen(name)} />)}
                    </div>
                    <p className="mt-1.5 text-xs text-slate-600">„Beginn“ und „Ende“ zeigen in der Mail immer das eingestellte Datum, auch wenn du es später änderst.</p>
                </div>
                <div>
                    <div className="flex items-center gap-1">
                        <Schalter beschriftung={eigene ? 'Meine Signatur anhängen' : 'Signatur anhängen'} an={entwurf.signaturAnhaengen} onChange={(signaturAnhaengen) => onChange({ signaturAnhaengen })} />
                        {eigene && (
                            <InfoButton titel="Meine Signatur anhängen">
                                <InfoAbschnitt titel="Was passiert im Hintergrund?"><p>Beim Verschicken kommt immer deine aktuelle Signatur darunter.</p></InfoAbschnitt>
                                <InfoAbschnitt titel="Was bewirkt das?"><p>Änderst du sie, ändert sich auch die automatische Antwort.</p></InfoAbschnitt>
                            </InfoButton>
                        )}
                    </div>
                    {entwurf.signaturAnhaengen && !signaturVorhanden && <p className="mt-1 text-xs text-slate-600">{ohneSignatur(wer)}</p>}
                </div>
            </div>
        </Aufklappbar>
    );
}

function ohneSignatur(wer: Wer): string {
    if (wer.art === 'du') return 'Du hast noch keine Signatur. Leg sie im Reiter „Signaturen“ an, dann kommt sie darunter.';
    return wer.art === 'betrieb' ? 'Für automatische E-Mails gibt es noch keine Signatur.' : `Für ${wer.name} gibt es noch keine Signatur.`;
}

function NameFeld({ wert, onChange }: { wert: string; onChange: (wert: string) => void }) {
    const id = useId();
    return (
        <div>
            <Label htmlFor={id}>Name (sieht nur ihr)</Label>
            <Input id={id} value={wert} maxLength={MAX_TITEL} placeholder="z. B. Weihnachten" onChange={(e) => onChange(e.target.value)} />
        </div>
    );
}

function BetreffFeld({ wert, onChange }: { wert: string; onChange: (wert: string) => void }) {
    const id = useId();
    const feldRef = useRef<HTMLInputElement>(null);
    const einfuegen = (name: PlatzhalterName) => {
        const feld = feldRef.current;
        const [von, bis] = [feld?.selectionStart ?? wert.length, feld?.selectionEnd ?? wert.length];
        onChange((wert.slice(0, von) + lesbarerPlatzhalter(name) + wert.slice(bis)).slice(0, MAX_BETREFF));
        feld?.focus();
    };
    return (
        <div>
            <Label htmlFor={id}>Betreff</Label>
            <Input ref={feldRef} id={id} value={wert} maxLength={MAX_BETREFF} placeholder="Automatische Antwort: [Betreff der Mail]" onChange={(e) => onChange(e.target.value)} />
            <div className="mt-1.5 flex flex-wrap items-center gap-2">
                {(['subject', 'start', 'ende'] as const).map((name) => <EinfuegeChip key={name} name={name} wohin="in den Betreff" onClick={() => einfuegen(name)} />)}
            </div>
        </div>
    );
}

function EinfuegeChip({ name, wohin, onClick }: { name: PlatzhalterName; wohin: string; onClick: () => void }) {
    return (
        // mousedown nicht durchlassen: Die Schreibstelle im Feld soll bleiben.
        <button type="button" aria-label={`${PLATZHALTER_TEXT[name]} ${wohin} einfügen`} onMouseDown={(e) => e.preventDefault()} onClick={onClick}
            className="inline-flex min-h-7 items-center gap-1 rounded-lg border border-rose-300 bg-white px-2 py-1 text-sm font-medium text-rose-700 transition-colors hover:bg-rose-50 focus:outline-none focus-visible:ring-2 focus-visible:ring-rose-500">
            <Plus aria-hidden="true" className="h-3.5 w-3.5" />{PLATZHALTER_TEXT[name]}
        </button>
    );
}
