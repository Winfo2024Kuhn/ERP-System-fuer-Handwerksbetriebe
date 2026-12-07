import { Label } from '../../components/ui/label';
import { Select } from '../../components/ui/select-custom';
import { useAktiveMitarbeiter } from './aktiveMitarbeiter';
import { ZeitraumFelder, type ZeitraumWahl } from './ZeitraumFelder';

interface Props {
    id: string;
    /** Fester Mitarbeiter (gesperrt); ohne Angabe Auswahl aus den aktiven Mitarbeitern. */
    mitarbeiterFest?: { id: number; name: string };
    mitarbeiterId: string;
    onMitarbeiter?: (id: string, name: string) => void;
    monat: ZeitraumWahl;
    jahr: ZeitraumWahl;
    /** Monat und Jahr hat die KI aus der PDF übernommen. */
    zeitraumVorgeschlagen?: boolean;
}

/** Mitarbeiter, Monat und Jahr einer Lohnabrechnung; beim Bearbeiten alles gesperrt. */
export function LohnKopfFelder({ id, mitarbeiterFest, mitarbeiterId, onMitarbeiter, monat, jahr, zeitraumVorgeschlagen }: Props) {
    return (
        <div className="space-y-4">
            <div>
                <Label htmlFor={`${id}-mitarbeiter`}>Mitarbeiter</Label>
                {mitarbeiterFest
                    ? <Select id={`${id}-mitarbeiter`} aria-label="Mitarbeiter" disabled value={String(mitarbeiterFest.id)}
                        options={[{ value: String(mitarbeiterFest.id), label: mitarbeiterFest.name }]} onChange={() => {}} />
                    : <MitarbeiterAuswahl id={`${id}-mitarbeiter`} wert={mitarbeiterId} onWahl={onMitarbeiter ?? (() => {})} />}
            </div>
            <ZeitraumFelder id={id} monat={monat} jahr={jahr} vorgeschlagen={zeitraumVorgeschlagen} />
        </div>
    );
}

function MitarbeiterAuswahl({ id, wert, onWahl }: { id: string; wert: string; onWahl: (id: string, name: string) => void }) {
    const { mitarbeiter, laedt } = useAktiveMitarbeiter();
    return (
        <Select id={id} aria-label="Mitarbeiter" disabled={laedt} value={wert}
            placeholder={laedt ? 'Mitarbeiter werden geladen …' : 'Mitarbeiter wählen'}
            options={mitarbeiter.map(m => ({ value: String(m.id), label: m.name }))}
            onChange={neu => onWahl(neu, mitarbeiter.find(m => String(m.id) === neu)?.name ?? '')} />
    );
}
