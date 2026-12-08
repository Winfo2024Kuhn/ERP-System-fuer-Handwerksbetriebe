import { User } from 'lucide-react';
import { DecimalInput } from '../../components/ui/decimal-input';
import { Label } from '../../components/ui/label';
import { ProduktiveStundenFeld } from './ProduktiveStundenFeld';

/** Ausschnitt des Mitarbeiter-Formulars, den die Karte liest und ändert (Zahlen als Entwurf). */
export interface GeschaeftsfuehrerFormular {
    istGeschaeftsfuehrer?: boolean | null;
    kalkulatorischerLohnMonat?: string;
    geldwertVorteilMonat?: string;
    produktiveStundenProWoche?: string;
}

/** Tooltip an Feldern, die nur Admins ändern dürfen (der Server übernimmt sie von anderen nicht). */
export const NUR_ADMINS = 'Nur Administratoren können das ändern.';

interface Props {
    formular: GeschaeftsfuehrerFormular;
    /** Nur Admins dürfen das Kennzeichen setzen; andere sehen es gesperrt. */
    istAdmin: boolean;
    onChange: (teil: Partial<GeschaeftsfuehrerFormular>) => void;
    /** Über einen Link geöffnet: das Feld „Produktive Stunden pro Woche“ anspringen. */
    fokusProduktiveStunden?: boolean;
    onFokusGesetzt?: () => void;
}

/**
 * Bereich „Geschäftsführer“ im Mitarbeiter-Formular (nur mit Lohn-Recht): Wunschlohn,
 * produktive Stunden pro Woche und Privatanteile für den Stundensatz-Rechner.
 */
export function GeschaeftsfuehrerKarte({ formular, istAdmin, onChange, fokusProduktiveStunden, onFokusGesetzt }: Props) {
    return (
        <div className="space-y-3">
            <h3 className="flex items-center gap-2 text-sm font-semibold uppercase tracking-wide text-slate-500">
                <User aria-hidden="true" className="h-4 w-4" /> Geschäftsführer
            </h3>
            <label
                title={istAdmin ? undefined : NUR_ADMINS}
                className={`flex items-start gap-3 rounded-lg border border-slate-200 p-3 transition-colors ${istAdmin ? 'cursor-pointer hover:bg-slate-50' : 'cursor-not-allowed bg-slate-50'}`}
            >
                <input
                    type="checkbox"
                    disabled={!istAdmin}
                    checked={!!formular.istGeschaeftsfuehrer}
                    onChange={e => onChange(e.target.checked
                        ? { istGeschaeftsfuehrer: true }
                        : { istGeschaeftsfuehrer: false, kalkulatorischerLohnMonat: '', geldwertVorteilMonat: '', produktiveStundenProWoche: '' })}
                    className="mt-0.5 h-5 w-5 rounded border-slate-300 text-rose-600 focus:ring-rose-500"
                />
                <div>
                    <span className="text-sm font-medium text-slate-700">Ist diese Person Geschäftsführer/in?</span>
                    <p className="mt-1 text-xs text-slate-500">
                        Dann rechnet der Stundensatz-Rechner statt mit einem echten Lohn mit dem Wunschlohn unten.
                    </p>
                </div>
            </label>

            {formular.istGeschaeftsfuehrer && (
                <div className="space-y-3 border-l-2 border-rose-200 pl-3">
                    <div className="space-y-1">
                        <Label htmlFor="kalkulatorischerLohnMonat" className="text-xs">Wunschlohn pro Monat (€)</Label>
                        <DecimalInput
                            id="kalkulatorischerLohnMonat"
                            min={0}
                            value={formular.kalkulatorischerLohnMonat ?? ''}
                            onChange={kalkulatorischerLohnMonat => onChange({ kalkulatorischerLohnMonat })}
                            placeholder="5000,00"
                        />
                        <p className="text-xs text-slate-500">Was Sie sich pro Monat als Lohn rechnen. Zählt 12-mal im Jahr in den Stundensatz.</p>
                    </div>
                    <ProduktiveStundenFeld
                        wert={formular.produktiveStundenProWoche ?? ''}
                        onChange={produktiveStundenProWoche => onChange({ produktiveStundenProWoche })}
                        fokus={fokusProduktiveStunden}
                        onFokusGesetzt={onFokusGesetzt}
                    />
                    <div className="space-y-1">
                        <Label htmlFor="geldwertVorteilMonat" className="text-xs">Auto, Telefon und andere Privatanteile pro Monat (€), freiwillig</Label>
                        <DecimalInput
                            id="geldwertVorteilMonat"
                            min={0}
                            value={formular.geldwertVorteilMonat ?? ''}
                            onChange={geldwertVorteilMonat => onChange({ geldwertVorteilMonat })}
                            placeholder="500,00"
                        />
                        <p className="text-xs text-slate-500">Pauschal, was die Firma privat für Sie trägt, zum Beispiel Firmenwagen und Handy.</p>
                    </div>
                </div>
            )}
        </div>
    );
}
