import { useId } from 'react';
import { AlertTriangle, Euro } from 'lucide-react';
import type { Beschaeftigungsart } from '../../components/mitarbeiter/BeschaeftigungsWizard';
import { DecimalInput } from '../../components/ui/decimal-input';
import { Label } from '../../components/ui/label';
import { Schalter } from '../../components/ui/schalter';
import { SegmentAuswahl } from '../../components/ui/segment-auswahl';
import { LOHNART_TEXTE, lohnartOderStandard, minijobGrenzeSperrgrund, type Lohnart } from './lohnartEntwurf';
import { KeineVerkaufbarenStundenInfo, LohnInfo } from './lohnInfos';
import { MinijobGrenzeAnzeige } from './MinijobGrenzeAnzeige';

/** Ausschnitt des Mitarbeiter-Formulars, den die Karte liest und ändert (Zahlen als Entwurf). */
export interface LohnartFormular {
    id?: number;
    lohnart?: Lohnart | null;
    stundenlohn?: string;
    festerMonatslohn?: string;
    keineVerkaufbarenStunden?: boolean | null;
    monatslohnAktuell?: number | null;
    beschaeftigungsart?: Beschaeftigungsart | null;
    istGeschaeftsfuehrer?: boolean | null;
}

interface Props {
    formular: LohnartFormular;
    onChange: (teil: Partial<LohnartFormular>) => void;
}

/**
 * Bereich „Lohn“ im Mitarbeiter-Formular: Lohnart (Stundenlohn, fester
 * Monatslohn, Minijob-Grenze), der passende Betrag und „Keine verkaufbaren
 * Stunden“. Geprüft wird beim Speichern über `pruefeLohnart`.
 */
export function LohnartKarte({ formular, onChange }: Props) {
    const id = useId();
    const lohnart = lohnartOderStandard(formular.lohnart);
    const sperrgrund = minijobGrenzeSperrgrund(formular.beschaeftigungsart);
    const geschaeftsfuehrer = !!formular.istGeschaeftsfuehrer;

    return (
        <div className="space-y-3">
            <h3 className="flex items-center gap-2 text-sm font-semibold uppercase tracking-wide text-slate-500">
                <Euro aria-hidden="true" className="h-4 w-4" /> Lohn <LohnInfo />
            </h3>
            {geschaeftsfuehrer ? (
                <p className="text-xs text-slate-500">Bei Geschäftsführern rechnet der Stundensatz-Rechner mit dem Wunschlohn weiter unten.</p>
            ) : (
                <SegmentAuswahl
                    beschriftung="Lohnart"
                    wert={lohnart}
                    onChange={w => onChange({ lohnart: w as Lohnart })}
                    optionen={[
                        { wert: 'STUNDENLOHN', text: LOHNART_TEXTE.STUNDENLOHN },
                        { wert: 'MONATSLOHN', text: LOHNART_TEXTE.MONATSLOHN },
                        { wert: 'MINIJOB_GRENZE', text: LOHNART_TEXTE.MINIJOB_GRENZE, gesperrt: lohnart === 'MINIJOB_GRENZE' ? null : sperrgrund },
                    ]}
                />
            )}
            {(geschaeftsfuehrer || lohnart === 'STUNDENLOHN') && <StundenlohnFeld id={`${id}-stundenlohn`} formular={formular} onChange={onChange} />}
            {!geschaeftsfuehrer && lohnart === 'MONATSLOHN' && (
                <div className="space-y-1">
                    <Label htmlFor={`${id}-monat`} className="text-xs">Monatslohn (€) *</Label>
                    <DecimalInput id={`${id}-monat`} aria-label="Monatslohn (€)" min={0} placeholder="2500,00"
                        value={formular.festerMonatslohn ?? ''} onChange={festerMonatslohn => onChange({ festerMonatslohn })} />
                    <p className="text-xs text-slate-500">Brutto im Monat, gilt jeden Monat gleich.</p>
                </div>
            )}
            {!geschaeftsfuehrer && lohnart === 'MINIJOB_GRENZE' && (sperrgrund
                ? <p role="alert" className="flex items-start gap-2 rounded-md border border-amber-200 bg-amber-50 p-2 text-xs text-amber-900"><AlertTriangle aria-hidden="true" className="h-4 w-4 shrink-0" />{sperrgrund} Bitte eine andere Lohnart wählen.</p>
                : <MinijobGrenzeAnzeige ersatz={formular.monatslohnAktuell ?? null} />)}
            <div className="flex items-center gap-1">
                <Schalter
                    an={!!formular.keineVerkaufbarenStunden}
                    onChange={keineVerkaufbarenStunden => onChange({ keineVerkaufbarenStunden })}
                    beschriftung="Keine verkaufbaren Stunden (z. B. Büro)"
                />
                <KeineVerkaufbarenStundenInfo />
            </div>
        </div>
    );
}

function StundenlohnFeld({ id, formular, onChange }: { id: string } & Props) {
    const bestehend = formular.id != null;
    const beschriftung = bestehend ? 'Aktueller Stundenlohn (€)' : 'Stundenlohn (€) ab Eintrittsdatum';
    return (
        <div className="space-y-1">
            <Label htmlFor={id} className="text-xs">{beschriftung}</Label>
            <DecimalInput id={id} aria-label={beschriftung} min={0} placeholder="25,00" disabled={bestehend}
                value={formular.stundenlohn ?? ''} onChange={stundenlohn => onChange({ stundenlohn })} />
            {bestehend && <p className="text-xs text-slate-500">Wird im Reiter „Stundenlohn-Verlauf“ gepflegt, auch rückwirkend für alte Zeitbuchungen.</p>}
        </div>
    );
}
