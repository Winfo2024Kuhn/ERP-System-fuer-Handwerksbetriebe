import { AlertTriangle, Calendar, Info } from 'lucide-react';
import { DatePicker } from '../../components/ui/datepicker';
import { DecimalInput } from '../../components/ui/decimal-input';
import { HintergrundInfo } from '../../components/ui/info-button';
import { Label } from '../../components/ui/label';
import { heuteIso } from '../../lib/datum';
import { austrittHinweis, pruefeAustritt } from './austritt';
import type { MitarbeiterEntwurf } from './mitarbeiterEntwurf';

interface Props {
    formular: MitarbeiterEntwurf;
    onChange: (teil: MitarbeiterEntwurf) => void;
    /** Das Wiedereinschalten von „Aktiv“ hat gerade ein vergangenes Austrittsdatum geleert. */
    datumHerausgenommen: boolean;
}

/** Abschnitt „Beschäftigung“: Eintritt, Austritt und Jahresurlaub. */
export function BeschaeftigungFelder({ formular, onChange, datumHerausgenommen }: Props) {
    const fehler = pruefeAustritt(formular.eintrittsdatum, formular.austrittsdatum);
    const warnung = austrittHinweis(formular, heuteIso());
    const hinweis = !formular.austrittsdatum && datumHerausgenommen
        ? 'Austrittsdatum herausgenommen, weil der Mitarbeiter wieder aktiv ist.' : null;
    return (
        <div className="space-y-3">
            <h3 className="text-sm font-semibold text-slate-500 uppercase tracking-wide flex items-center gap-2">
                <Calendar aria-hidden="true" className="w-4 h-4" /> Beschäftigung
            </h3>
            <div className="grid grid-cols-2 gap-3">
                <div className="space-y-1">
                    <div className="flex h-6 items-center"><Label htmlFor="eintrittsdatum" className="text-xs">Eintrittsdatum</Label></div>
                    <DatePicker
                        id="eintrittsdatum" aria-label="Eintrittsdatum"
                        value={formular.eintrittsdatum || ''}
                        onChange={value => onChange({ eintrittsdatum: value })}
                        placeholder="Datum wählen"
                    />
                </div>
                <div className="space-y-1">
                    <div className="flex h-6 items-center gap-1">
                        <Label htmlFor="austrittsdatum" className="text-xs">Austrittsdatum</Label>
                        <HintergrundInfo
                            titel="Austrittsdatum"
                            hintergrund="Trag den letzten Arbeitstag ein. Am Tag danach stellt das Programm den Mitarbeiter von selbst auf nicht aktiv."
                            wirkung="Seine Karte im Organigramm zeigt dann Position offen, und die Glocke meldet sich. In der Handy-App kann er sich dann nicht mehr anmelden. Einen Zugang am PC sperrst du selbst unter „Benutzer verwalten“. Zeiten, Lohnabrechnungen und Dokumente bleiben gespeichert. Resturlaub und Stundenkonto rechnet das Programm dadurch nicht um, prüfe sie vor dem Austritt."
                        />
                    </div>
                    <DatePicker
                        id="austrittsdatum" aria-label="Austrittsdatum" aria-describedby="austrittsdatum-hinweis"
                        value={formular.austrittsdatum || ''}
                        onChange={value => onChange({ austrittsdatum: value || null })}
                        error={fehler ?? undefined}
                        placeholder="Kein Austritt"
                    />
                </div>
                <div id="austrittsdatum-hinweis" role="status" className="col-span-2 empty:hidden">
                    {!fehler && warnung && (
                        <p className="flex items-start gap-2 text-sm text-amber-800"><AlertTriangle aria-hidden="true" className="mt-0.5 h-4 w-4 shrink-0 text-amber-600" />{warnung}</p>
                    )}
                    {hinweis && (
                        <p className="flex items-start gap-2 text-sm text-slate-700"><Info aria-hidden="true" className="mt-0.5 h-4 w-4 shrink-0 text-slate-500" />{hinweis}</p>
                    )}
                </div>
                <div className="space-y-1">
                    <Label htmlFor="jahresUrlaub" className="text-xs">Jahresurlaub (Tage)</Label>
                    <DecimalInput
                        id="jahresUrlaub"
                        min={0}
                        value={formular.jahresUrlaub ?? ''}
                        onChange={value => onChange({ jahresUrlaub: value })} required integer
                        placeholder="30"
                    />
                </div>
            </div>
        </div>
    );
}
