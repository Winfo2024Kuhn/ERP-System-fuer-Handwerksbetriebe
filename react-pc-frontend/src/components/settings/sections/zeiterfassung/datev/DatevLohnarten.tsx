import { DATEV_KATEGORIEN, STUNDENART_TEXT } from '../../../../../features/monatsabschluss/datevRegeln';
import type { Konfiguration } from '../../../../../features/monatsabschluss/types';
import { cn } from '../../../../../lib/utils';
import { Select } from '../../../../ui/select-custom';
import { NichtExportierenInfo } from '../ZeiterfassungInfos';
import { DatevAbschnitt, NummerFeld, type DatevTeilProps } from './DatevFelder';
import { KOPF, KOPFZELLE, TABELLE, ZELLE } from './datevTabelle';

type Zuordnung = Konfiguration['zuordnungen'][number];

/**
 * Übergabe-Art einer Lohnkategorie, wie sie das Formular zeigt:
 * `''` = noch nicht entschieden, `null` = „Lohnart zuordnen“ mit noch leerem Feld.
 */
function uebergabe(z: Zuordnung): '' | 'lohn' | 'aus' {
    if (z.ausgeschlossen) return 'aus';
    return z.lohnart !== '' ? 'lohn' : '';
}

/** Welche Lohnart jede Art von Stunden bekommt. */
export function DatevLohnarten({ config, speichert, onChange }: DatevTeilProps) {
    const setze = (kategorie: string, aenderung: Partial<Zuordnung>) =>
        onChange({ ...config, zuordnungen: config.zuordnungen.map((row) => row.kategorie === kategorie ? { ...row, ...aenderung } : row) });
    return (
        <DatevAbschnitt titel="Lohnarten" erklaerung="Welche Lohnart bekommt jede Art von Stunden? Zeitkontokorrekturen werden nicht ausgezahlt.">
            <div className="overflow-hidden rounded-lg border border-slate-200">
                <table className={TABELLE}>
                    <thead className={KOPF}>
                        <tr>
                            <th scope="col" className={KOPFZELLE}>Stunden</th>
                            <th scope="col" className={KOPFZELLE}><span className="inline-flex items-center gap-1">Übergabe<NichtExportierenInfo /></span></th>
                            <th scope="col" className={cn(KOPFZELLE, 'w-48')}>Lohnart <span className="font-normal text-slate-500">(1–4 Ziffern)</span></th>
                        </tr>
                    </thead>
                    <tbody>
                        {DATEV_KATEGORIEN.map(([kategorie, label]) => {
                            const z = config.zuordnungen.find((row) => row.kategorie === kategorie)!;
                            const modus = uebergabe(z);
                            return (
                                <tr key={kategorie} className="border-t border-slate-100">
                                    <th scope="row" className={cn(ZELLE, 'text-left font-medium text-slate-900')}>
                                        {label}
                                        {kategorie === 'ARBEIT' && <span className="block text-xs font-normal text-slate-500">{STUNDENART_TEXT[config.stundenart].kurz} laut „Zugang &amp; Stunden“</span>}
                                    </th>
                                    <td className={cn(ZELLE, 'w-72')}>
                                        <Select aria-label={`Export für ${label}`} disabled={speichert} value={modus}
                                            options={[{ value: '', label: 'Bitte wählen' }, { value: 'lohn', label: 'Lohnart zuordnen' }, { value: 'aus', label: 'Nicht exportieren' }]}
                                            onChange={(v) => setze(kategorie, { ausgeschlossen: v === 'aus', lohnart: v === 'lohn' ? null : '' })} />
                                    </td>
                                    <td className={ZELLE}>
                                        {modus === 'lohn'
                                            ? <NummerFeld ariaLabel={`Lohnart für ${label}`} value={z.lohnart ?? ''} onChange={(lohnart) => setze(kategorie, { lohnart: lohnart || null })} />
                                            : <span className="text-slate-400" aria-hidden="true">–</span>}
                                    </td>
                                </tr>
                            );
                        })}
                    </tbody>
                </table>
            </div>
        </DatevAbschnitt>
    );
}
