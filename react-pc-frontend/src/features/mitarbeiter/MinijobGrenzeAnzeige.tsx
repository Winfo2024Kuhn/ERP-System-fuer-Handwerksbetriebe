import { Link } from 'react-router-dom';
import { heuteIso } from '../../lib/datum';
import { formatEur } from '../../lib/dezimalZahl';
import { gueltigeGrenze } from './minijobGrenzen';
import { useMinijobGrenzen } from './useMinijobGrenzen';
import { firmaPfad } from '../firma/firmaThemen';

/**
 * „Zurzeit 603,00 € im Monat“: die heute gültige Minijob-Grenze aus den
 * Lohn-Stammdaten. `ersatz` (Monatslohn laut Server) gilt, solange nichts geladen ist.
 */
export function MinijobGrenzeAnzeige({ ersatz }: { ersatz: number | null }) {
    const { zustand } = useMinijobGrenzen();
    const betrag = zustand.art === 'fertig' ? gueltigeGrenze(zustand.grenzen, heuteIso())?.betragMonat ?? null : ersatz;
    if (zustand.art === 'laedt' && betrag == null) return <p className="text-sm text-slate-500">Minijob-Grenze wird geladen …</p>;
    return (
        <div className="rounded-md border border-slate-200 bg-slate-50 p-2 text-sm text-slate-700">
            {betrag != null
                ? <>Zurzeit <span className="font-semibold tabular-nums text-slate-900">{formatEur(betrag)}</span> im Monat, laut Firma → Lohn-Stammdaten.</>
                : <>Für heute ist keine Minijob-Grenze eingetragen. <Link className="font-medium text-rose-700 underline hover:text-rose-800" to={firmaPfad('lohn-stammdaten', 'minijob')}>Grenze eintragen</Link></>}
        </div>
    );
}
