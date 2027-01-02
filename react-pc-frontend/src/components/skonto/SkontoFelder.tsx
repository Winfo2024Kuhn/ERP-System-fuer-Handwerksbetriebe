import { useId } from 'react';
import { pruefeSkonto, type SkontoEntwurf } from '../../lib/skonto';
import { Input } from '../ui/input';

interface Props {
    entwurf: SkontoEntwurf;
    onChange: (entwurf: SkontoEntwurf) => void;
    /** Feld verlassen oder Enter: für Stellen, die ohne „Speichern“ übernehmen. */
    onFertig?: () => void;
    /** Auch leere Felder melden, z. B. nach „Speichern“. Falsch Ausgefülltes steht sofort da. */
    zeigeFehlende?: boolean;
    disabled?: boolean;
}

/** „2 % bei Zahlung innerhalb von 10 Tagen“: die beiden Skonto-Felder für Einstellungen, Kunde und Rechnung. */
export function SkontoFelder({ entwurf, onChange, onFertig, zeigeFehlende = false, disabled }: Props) {
    const id = useId();
    const pruefung = pruefeSkonto(entwurf);
    const fehlerBei = (feld: 'prozent' | 'tage') => {
        const fehler = pruefung.gueltig ? undefined : feld === 'prozent' ? pruefung.prozentFehler : pruefung.tageFehler;
        return entwurf[feld].trim() || zeigeFehlende ? fehler : undefined;
    };
    const fehler = [fehlerBei('prozent'), fehlerBei('tage')].filter(Boolean);
    const feld = (name: 'prozent' | 'tage', beschriftung: string) => (
        <Input
            aria-label={beschriftung}
            aria-invalid={fehlerBei(name) ? true : undefined}
            aria-describedby={fehlerBei(name) ? `${id}-fehler` : undefined}
            inputMode={name === 'prozent' ? 'decimal' : 'numeric'}
            maxLength={5}
            autoComplete="off"
            disabled={disabled}
            value={entwurf[name]}
            onChange={e => onChange({ ...entwurf, [name]: e.target.value })}
            onBlur={onFertig}
            onKeyDown={e => { if (e.key === 'Enter') onFertig?.(); }}
            className="h-9 w-16 text-right tabular-nums disabled:bg-slate-50 disabled:text-slate-500"
        />
    );
    return (
        <div className="space-y-1.5">
            <p className="flex flex-wrap items-center gap-x-2 gap-y-1.5 text-sm text-slate-700">
                {feld('prozent', 'Skonto in Prozent')} % bei Zahlung innerhalb von {feld('tage', 'Tage für Skonto')} Tagen
            </p>
            {fehler.length > 0 && <div id={`${id}-fehler`} role="alert" className="text-sm text-red-700">{fehler.map(text => <p key={text}>{text}</p>)}</div>}
        </div>
    );
}
