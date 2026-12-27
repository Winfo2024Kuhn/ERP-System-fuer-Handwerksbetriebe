import { Building2, Calendar } from 'lucide-react';
import { BeschaeftigungsWizard } from '../../components/mitarbeiter/BeschaeftigungsWizard';
import { DatePicker } from '../../components/ui/datepicker';
import { DecimalInput } from '../../components/ui/decimal-input';
import { Label } from '../../components/ui/label';
import { Select } from '../../components/ui/select-custom';
import { ArbeitszeitStatus } from './ArbeitszeitStatus';
import { GeschaeftsfuehrerKarte, NUR_ADMINS } from './GeschaeftsfuehrerKarte';
import { LohnartKarte } from './LohnartKarte';
import type { MitarbeiterEntwurf } from './mitarbeiterEntwurf';
import type { Abteilung } from './mitarbeiterTypen';
import { PRODUKTIVE_STUNDEN_FELD } from './produktiveStunden';
import type { Zeitkonto } from './useZeitkonto';

const QUALIFIKATIONEN = [
    { value: '', label: 'Keine Qualifikation' },
    { value: 'Auszubildender', label: 'Auszubildender' },
    { value: 'Facharbeiter', label: 'Facharbeiter' },
    { value: 'Meister', label: 'Meister' }
];

const ueberschrift = 'text-sm font-semibold text-slate-500 uppercase tracking-wide flex items-center gap-2';

interface Props {
    formular: MitarbeiterEntwurf;
    onChange: (teil: MitarbeiterEntwurf) => void;
    abteilungen: Abteilung[];
    /** Lohn-Recht: zeigt und speichert Lohnart, Lohn und Geschäftsführer-Angaben. */
    darfLohnSehen: boolean;
    /** Abteilungen und Geschäftsführer-Kennzeichen ändern nur Admins; andere sehen sie gesperrt. Arbeitszeit und Zeitkonto sehen nur Admins. */
    istAdmin: boolean;
    zeitkonto: Zeitkonto;
    /** Feld, das beim Öffnen den Fokus bekommt (Link aus dem Stundensatz-Rechner). */
    fokusFeld: string | null;
    onFokusGesetzt: () => void;
}

/** Rechte Spalte des Bearbeiten-Dialogs: Zuordnung, Beschäftigung, Lohn (nur mit Lohn-Recht), Status und Arbeitszeit. */
export function ArbeitsdatenFelder({ formular, onChange, abteilungen, darfLohnSehen, istAdmin, zeitkonto, fokusFeld, onFokusGesetzt }: Props) {
    const gewaehlt = formular.abteilungIds || [];
    return (
        <div className="space-y-6">
            {/* Abteilungen & Qualifikation */}
            <div className="space-y-3">
                <h3 className={ueberschrift}>
                    <Building2 className="w-4 h-4" /> Zuordnung
                </h3>
                <div className="space-y-1">
                    <Label className="text-xs">Abteilung(en)</Label>
                    <div className="flex flex-wrap gap-2 border border-slate-200 rounded-lg p-3 bg-slate-50/50">
                        {abteilungen.map(a => (
                            <label
                                key={a.id}
                                title={istAdmin ? undefined : NUR_ADMINS}
                                className={`flex items-center gap-2 ${istAdmin ? 'cursor-pointer' : 'cursor-not-allowed opacity-70'} px-3 py-1.5 rounded-full border transition-colors text-sm ${gewaehlt.includes(a.id)
                                    ? 'bg-rose-100 border-rose-300 text-rose-700'
                                    : 'bg-white border-slate-200 text-slate-600 hover:border-rose-200'
                                    }`}
                            >
                                <input
                                    type="checkbox"
                                    disabled={!istAdmin}
                                    checked={gewaehlt.includes(a.id)}
                                    onChange={(e) => onChange({
                                        abteilungIds: e.target.checked ? [...gewaehlt, a.id] : gewaehlt.filter(id => id !== a.id),
                                    })}
                                    className="sr-only"
                                />
                                {a.name}
                            </label>
                        ))}
                        {abteilungen.length === 0 && (
                            <p className="text-xs text-slate-400">Keine Abteilungen verfügbar</p>
                        )}
                    </div>
                </div>
                <div className="space-y-1">
                    <Label htmlFor="qualifikation" className="text-xs">Qualifikation</Label>
                    <Select id="qualifikation" aria-label="Qualifikation" value={formular.qualifikation || ''}
                        onChange={value => onChange({ qualifikation: value })} options={QUALIFIKATIONEN} />
                </div>
            </div>

            {/* Beschäftigung */}
            <div className="space-y-3">
                <h3 className={ueberschrift}>
                    <Calendar className="w-4 h-4" /> Beschäftigung
                </h3>
                <div className="grid grid-cols-2 gap-3">
                    <div className="space-y-1">
                        <Label htmlFor="eintrittsdatum" className="text-xs">Eintrittsdatum</Label>
                        <DatePicker
                            value={formular.eintrittsdatum || ''}
                            onChange={value => onChange({ eintrittsdatum: value })}
                            placeholder="Datum wählen"
                        />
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

            {/* Anstellungsart-Wizard (Beschäftigungsart, Krankenkasse, Kinder) */}
            <BeschaeftigungsWizard
                grenzeZeigen={!(darfLohnSehen && formular.lohnart === 'MINIJOB_GRENZE')}
                value={{
                    beschaeftigungsart: formular.beschaeftigungsart ?? null,
                    krankenkasseId: formular.krankenkasseId ?? null,
                    kinderlos: formular.kinderlos ?? null,
                }}
                onChange={v => onChange({
                    beschaeftigungsart: v.beschaeftigungsart,
                    krankenkasseId: v.krankenkasseId,
                    kinderlos: v.kinderlos,
                })}
            />

            {/* Lohnkarten nur mit Lohn-Recht: der Server liefert Lohnfelder anderen leer. */}
            {darfLohnSehen && (
                <>
                    <LohnartKarte formular={formular} onChange={onChange} />
                    <GeschaeftsfuehrerKarte
                        formular={formular}
                        istAdmin={istAdmin}
                        onChange={onChange}
                        fokusProduktiveStunden={fokusFeld === PRODUKTIVE_STUNDEN_FELD}
                        onFokusGesetzt={onFokusGesetzt}
                    />
                </>
            )}

            {/* Status */}
            <div className="space-y-3">
                <h3 className="text-sm font-semibold text-slate-500 uppercase tracking-wide">Status</h3>
                <label className="flex items-center gap-3 cursor-pointer p-3 border border-slate-200 rounded-lg hover:bg-slate-50 transition-colors">
                    <input
                        type="checkbox"
                        checked={formular.aktiv ?? true}
                        onChange={e => onChange({ aktiv: e.target.checked })}
                        className="h-5 w-5 rounded border-slate-300 text-rose-600 focus:ring-rose-500"
                    />
                    <div>
                        <span className="text-sm font-medium text-slate-700">Aktiv</span>
                        <p className="text-xs text-slate-500">Mitarbeiter ist im System aktiv und kann sich anmelden</p>
                    </div>
                </label>
                {formular.id ? (
                    istAdmin && <ArbeitszeitStatus zeitkonto={zeitkonto} istGeschaeftsfuehrer={!!formular.istGeschaeftsfuehrer} />
                ) : (
                    <label className="flex items-start gap-3 cursor-pointer p-3 border border-slate-200 rounded-lg hover:bg-slate-50 transition-colors">
                        <input
                            type="checkbox"
                            checked={formular.fuehrtZeitkonto ?? true}
                            onChange={e => onChange({ fuehrtZeitkonto: e.target.checked })}
                            className="mt-0.5 h-5 w-5 rounded border-slate-300 text-rose-600 focus:ring-rose-500"
                        />
                        <div>
                            <span className="text-sm font-medium text-slate-700">Arbeitszeit erfassen</span>
                            <p className="text-xs text-slate-500 mt-1">
                                {formular.istGeschaeftsfuehrer
                                    ? 'Für Geschäftsführer ist die Arbeitszeit optional. Projektbezogenes Stempeln ist auch ohne Arbeitszeitkonto möglich.'
                                    : `Ausschalten, wenn diese Person nicht stempelt, zum Beispiel als Chef. ${istAdmin ? 'Die Arbeitszeit richtest du nach dem Speichern bewusst ein.' : 'Die Arbeitszeit richtet danach ein Administrator ein.'}`}
                            </p>
                        </div>
                    </label>
                )}
            </div>
        </div>
    );
}
