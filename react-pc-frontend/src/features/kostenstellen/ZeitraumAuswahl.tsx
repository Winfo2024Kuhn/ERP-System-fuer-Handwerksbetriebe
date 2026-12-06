import { useId } from 'react';
import { Label } from '../../components/ui/label';
import { Select } from '../../components/ui/select-custom';
import { MONATSNAMEN, jahrListe } from './zeitraum';

const ALLE_JAHRE = 'alle';
const MONAT_OPTIONEN = [{ value: '', label: 'Ganzes Jahr' }, ...MONATSNAMEN.map((label, i) => ({ value: String(i + 1), label }))];
const MONAT_GESPERRT = 'Bei „Alle Jahre“ gibt es keinen Monat. Erst ein Jahr wählen.';

interface Props {
    /** `null` = „Alle Jahre“ (nur mit `mitAlleJahre`). */
    jahr: number | null;
    monat: number | null;
    jahrHeute: number;
    onJahr: (jahr: number | null) => void;
    onMonat: (monat: number | null) => void;
    /** Bietet zusätzlich „Alle Jahre“ an (Detailseite). */
    mitAlleJahre?: boolean;
}

/** Jahr- und Monatswahl, gleich in Übersicht und Detailseite. */
export function ZeitraumAuswahl({ jahr, monat, jahrHeute, onJahr, onMonat, mitAlleJahre = false }: Props) {
    const id = useId();
    const jahre = jahrListe(jahrHeute, jahr).map(j => ({ value: String(j), label: String(j) }));
    const jahrOptionen = mitAlleJahre ? [{ value: ALLE_JAHRE, label: 'Alle Jahre' }, ...jahre] : jahre;
    const ohneJahr = jahr === null;

    return (
        <>
            <div className="w-36">
                <Label htmlFor={`${id}-jahr`}>Jahr</Label>
                <Select
                    id={`${id}-jahr`}
                    value={ohneJahr ? ALLE_JAHRE : String(jahr)}
                    onChange={wert => onJahr(wert === ALLE_JAHRE ? null : Number(wert))}
                    options={jahrOptionen}
                />
            </div>
            <div className="w-44" title={ohneJahr ? MONAT_GESPERRT : undefined}>
                <Label htmlFor={`${id}-monat`}>Monat</Label>
                <Select
                    id={`${id}-monat`}
                    value={monat === null ? '' : String(monat)}
                    onChange={wert => onMonat(wert === '' ? null : Number(wert))}
                    options={MONAT_OPTIONEN}
                    placeholder="Ganzes Jahr"
                    disabled={ohneJahr}
                    aria-describedby={ohneJahr ? `${id}-grund` : undefined}
                />
                {ohneJahr && <span id={`${id}-grund`} className="sr-only">{MONAT_GESPERRT}</span>}
            </div>
        </>
    );
}
