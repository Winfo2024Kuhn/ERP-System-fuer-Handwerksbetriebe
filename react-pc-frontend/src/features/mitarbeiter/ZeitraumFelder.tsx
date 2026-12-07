import { Label } from '../../components/ui/label';
import { Select } from '../../components/ui/select-custom';
import { KiVorschlagMarke } from '../../components/pdfDialog/KiAnzeigen';

export interface ZeitraumWahl {
    wert: string;
    optionen: { value: string; label: string; disabled?: boolean }[];
    gesperrt?: boolean;
    onWahl: (wert: string) => void;
}

/** Monat und Jahr einer Lohnabrechnung nebeneinander, mit Kennzeichen, wenn die KI sie aus der PDF übernommen hat. */
export function ZeitraumFelder({ id, monat, jahr, vorgeschlagen }: { id: string; monat: ZeitraumWahl; jahr: ZeitraumWahl; vorgeschlagen?: boolean }) {
    return (
        <div>
            <div className="grid grid-cols-2 gap-3">
                <div>
                    <Label htmlFor={`${id}-monat`}>Monat</Label>
                    <Select id={`${id}-monat`} aria-label="Monat" placeholder="Monat wählen" disabled={monat.gesperrt}
                        options={monat.optionen} value={monat.wert} onChange={monat.onWahl} />
                </div>
                <div>
                    <Label htmlFor={`${id}-jahr`}>Jahr</Label>
                    <Select id={`${id}-jahr`} aria-label="Jahr" disabled={jahr.gesperrt}
                        options={jahr.optionen} value={jahr.wert} onChange={jahr.onWahl} />
                </div>
            </div>
            {vorgeschlagen && <KiVorschlagMarke />}
        </div>
    );
}
