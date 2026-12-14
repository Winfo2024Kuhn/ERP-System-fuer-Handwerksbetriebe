import React, { useId } from 'react';
import { Save, X } from 'lucide-react';
import { AddressAutocomplete } from '../../components/AddressAutocomplete';
import { KundeDuplikatBestaetigungModal } from '../../components/KundeDuplikatBestaetigungModal';
import { KundeDuplikatHinweis, type KundeDuplikatTreffer } from '../../components/KundeDuplikatHinweis';
import { PhoneInput } from '../../components/PhoneInput';
import { Button } from '../../components/ui/button';
import { DatePicker } from '../../components/ui/datepicker';
import { Input } from '../../components/ui/input';
import { Label } from '../../components/ui/label';
import { Select } from '../../components/ui/select-custom';
import { ANREDE_AUSWAHL } from '../../lib/briefanrede';
import { heuteIso } from '../../lib/datum';
import type { KundeDetail } from '../../types';
import { KundenEmailFelder } from './KundenEmailFelder';
import { useKundenFormular } from './useKundenFormular';

const ANREDE_OPTIONS = [{ value: '', label: 'Bitte wählen' }, ...ANREDE_AUSWAHL];

export interface KundenFormularProps {
    kunde: KundeDetail;
    isCreating: boolean;
    onSave: (kunde: KundeDetail) => void;
    onCancel: () => void;
    /** Duplikat-Treffer gewählt: Formular schließen und den vorhandenen Kunden öffnen. */
    onBestehendenOeffnen: (kundeId: number) => void;
}

/** Dialog „Neuen Kunden anlegen“ bzw. „Kunde bearbeiten“. */
export const KundenFormular: React.FC<KundenFormularProps> = ({ kunde, isCreating, onSave, onCancel, onBestehendenOeffnen }) => {
    const f = useKundenFormular({ kunde, isCreating, onSave });
    const { formData, setFeld } = f;
    const titelId = useId();

    const handleBestehendenWaehlen = (treffer: KundeDuplikatTreffer) => {
        f.setDuplikate(null);
        onBestehendenOeffnen(treffer.id);
    };

    return (
        <div className="fixed inset-0 bg-black/50 flex items-center justify-center z-50">
            <div role="dialog" aria-modal="true" aria-labelledby={titelId} className="bg-white rounded-2xl shadow-xl w-full max-w-2xl mx-4 max-h-[90vh] overflow-y-auto">
                <div className="p-6 space-y-6">
                    <div className="flex items-center justify-between gap-3">
                        <div>
                            <p className="text-xs uppercase tracking-wide text-slate-500">
                                {isCreating ? 'Neuanlage' : 'Bearbeitung'}
                            </p>
                            <h3 id={titelId} className="text-xl font-semibold text-slate-900">
                                {isCreating ? 'Neuen Kunden anlegen' : 'Kunde bearbeiten'}
                            </h3>
                        </div>
                        <button onClick={onCancel} aria-label="Schließen" className="text-slate-400 hover:text-slate-600">
                            <X className="w-6 h-6" />
                        </button>
                    </div>

                    {f.error && (
                        <div className="p-3 bg-rose-50 border border-rose-200 text-sm text-rose-800 rounded-lg">
                            {f.error}
                        </div>
                    )}

                    {isCreating && (
                        <KundeDuplikatHinweis
                            email={f.emails.find(e => e.trim()) || ''}
                            telefon={formData.telefon || ''}
                            mobiltelefon={formData.mobiltelefon || ''}
                            name={formData.name || ''}
                            plz={formData.plz || ''}
                            strasse={formData.strasse || ''}
                            onTrefferKlick={handleBestehendenWaehlen}
                        />
                    )}

                    <div className="grid grid-cols-1 md:grid-cols-2 gap-4">
                        <div>
                            <div className="flex items-center justify-between mb-1">
                                <Label htmlFor="kundennummer">Kundennummer</Label>
                                {isCreating && (
                                    <label className="flex items-center gap-1.5 text-sm cursor-pointer select-none">
                                        <input
                                            type="checkbox"
                                            checked={f.autoKundennummer}
                                            onChange={e => f.setAutomatisch(e.target.checked)}
                                            className="accent-rose-600 w-4 h-4"
                                        />
                                        <span className="text-slate-600">Automatisch</span>
                                    </label>
                                )}
                            </div>
                            <Input
                                id="kundennummer"
                                value={formData.kundennummer}
                                onChange={e => setFeld('kundennummer', e.target.value)}
                                placeholder={f.autoKundennummer ? 'Wird automatisch vergeben' : 'Kundennummer eingeben'}
                                disabled={isCreating && f.autoKundennummer}
                            />
                        </div>
                        <div>
                            <Label htmlFor="name">Kundenname *</Label>
                            <Input id="name" value={formData.name} onChange={e => setFeld('name', e.target.value)} placeholder="Unternehmensname" />
                        </div>
                        <div>
                            <Label htmlFor="ansprechspartner">Ansprechpartner</Label>
                            <Input id="ansprechspartner" value={formData.ansprechspartner || ''} onChange={e => setFeld('ansprechspartner', e.target.value)} placeholder="Max Mustermann" />
                        </div>
                        <div>
                            <Label htmlFor="anrede">Anrede</Label>
                            <Select
                                value={formData.anrede || ''}
                                onChange={(value) => setFeld('anrede', value)}
                                options={ANREDE_OPTIONS}
                                placeholder="Anrede wählen"
                            />
                        </div>
                        <div>
                            <Label htmlFor="geburtstag">Geburtstag</Label>
                            <DatePicker
                                id="geburtstag"
                                value={formData.geburtstag || ''}
                                onChange={value => setFeld('geburtstag', value || null)}
                                max={heuteIso()}
                                placeholder="Geburtstag wählen"
                                aria-describedby="geburtstag-hinweis"
                            />
                            <p id="geburtstag-hinweis" className="mt-1 text-xs text-slate-500">Bei Firmen der Geburtstag des Ansprechpartners. Freiwillig, erscheint im Kalender ohne Alter.</p>
                        </div>
                    </div>

                    <AddressAutocomplete
                        value={{ strasse: formData.strasse || '', plz: formData.plz || '', ort: formData.ort || '' }}
                        onChange={next => f.setFormData(prev => ({ ...prev, strasse: next.strasse, plz: next.plz, ort: next.ort }))}
                    />

                    <div className="grid grid-cols-1 md:grid-cols-3 gap-4">
                        <div>
                            <Label htmlFor="zahlungsziel">Zahlungsziel (Tage)</Label>
                            <Input id="zahlungsziel" type="text" inputMode="numeric" value={f.zahlungszielText} onChange={e => f.setZahlungszielText(e.target.value)} placeholder="8" />
                        </div>
                    </div>

                    <div className="grid grid-cols-1 md:grid-cols-2 gap-4">
                        <div>
                            <Label htmlFor="telefon">Telefon</Label>
                            <PhoneInput
                                id="telefon"
                                value={formData.telefon || ''}
                                onChange={v => setFeld('telefon', v)}
                                variant="festnetz"
                                autoPrefillAreaCode
                                plz={formData.plz}
                                ort={formData.ort}
                            />
                        </div>
                        <div>
                            <Label htmlFor="mobiltelefon">Mobiltelefon</Label>
                            <PhoneInput id="mobiltelefon" value={formData.mobiltelefon || ''} onChange={v => setFeld('mobiltelefon', v)} variant="mobil" />
                        </div>
                    </div>

                    <KundenEmailFelder
                        zeilen={f.emailZeilen}
                        max={f.maxEmails}
                        onAendern={f.emailAendern}
                        onHinzufuegen={f.emailHinzufuegen}
                        onEntfernen={f.emailEntfernen}
                    />

                    <div className="flex gap-3 pt-2 border-t">
                        <Button className="bg-rose-600 text-white hover:bg-rose-700" onClick={() => f.speichern(false)} disabled={f.saving}>
                            <Save className="w-4 h-4" />
                            {f.saving ? 'Speichern...' : (isCreating ? 'Speichern' : 'Aktualisieren')}
                        </Button>
                        <Button variant="outline" onClick={onCancel}>
                            <X className="w-4 h-4" /> Abbrechen
                        </Button>
                    </div>
                </div>

                <KundeDuplikatBestaetigungModal
                    isOpen={!!f.duplikate}
                    duplikate={f.duplikate || []}
                    onAbbrechen={() => f.setDuplikate(null)}
                    onBestehendenWaehlen={handleBestehendenWaehlen}
                    onTrotzdemAnlegen={() => {
                        f.setDuplikate(null);
                        void f.speichern(true);
                    }}
                />
            </div>
        </div>
    );
};
