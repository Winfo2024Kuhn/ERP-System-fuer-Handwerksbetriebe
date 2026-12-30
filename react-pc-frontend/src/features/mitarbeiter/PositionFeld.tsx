import { useMemo } from 'react';
import { Label } from '../../components/ui/label';
import { Select } from '../../components/ui/select-custom';
import { usePositionen } from '../organigramm/positionen';
import type { MitarbeiterEntwurf } from './mitarbeiterEntwurf';

/** Auswahl „Position“. Gepflegt wird die Liste unter Firma, Organigramm, Positionen. */
export function PositionFeld({ formular, onChange }: { formular: MitarbeiterEntwurf; onChange: (teil: MitarbeiterEntwurf) => void }) {
    const { daten, laedt } = usePositionen();
    const { positionId, positionName } = formular;
    const optionen = useMemo(() => {
        const liste = (daten ?? []).map(p => ({ value: String(p.id), label: p.name }));
        // Solange die Liste fehlt, steht die bisherige Position trotzdem da und geht beim Speichern nicht verloren.
        if (positionId && positionName && !liste.some(o => o.value === String(positionId))) liste.unshift({ value: String(positionId), label: positionName });
        return [{ value: '', label: 'Keine Position' }, ...liste];
    }, [daten, positionId, positionName]);
    return (
        <div className="space-y-1">
            <Label htmlFor="position" className="text-xs">Position</Label>
            <Select
                id="position" aria-label="Position" value={positionId ? String(positionId) : ''} options={optionen}
                onChange={wert => onChange({ positionId: wert ? Number(wert) : null })}
            />
            {!laedt && daten?.length === 0 && (
                <p className="text-xs text-slate-500">Noch keine Positionen. Du trägst sie unter Firma im Reiter Organigramm ein.</p>
            )}
        </div>
    );
}
