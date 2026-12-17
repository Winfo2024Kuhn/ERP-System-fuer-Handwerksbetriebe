import React from 'react';
import { ChevronLeft } from 'lucide-react';
import { Button } from './ui/button';
import { Input } from './ui/input';
import { Label } from './ui/label';
import { Select } from './ui/select-custom';
import { AddressAutocomplete } from './AddressAutocomplete';
import { PhoneInput } from './PhoneInput';
import { KundeDuplikatHinweis } from './KundeDuplikatHinweis';
import { KundeDuplikatBestaetigungModal } from './KundeDuplikatBestaetigungModal';
import type { Kunde } from '../types';
import { cn } from '../lib/utils';
import { KUNDEN_ANREDE_AUSWAHL, KUNDENART_TEXTE } from '../features/kunden/kundenArt';
import { KundenArtAuswahl } from '../features/kunden/KundenArtAuswahl';
import { KundenSteuerFelder } from '../features/kunden/KundenSteuerFelder';
import { useKundeAnlegen } from '../features/kunden/useKundeAnlegen';

interface KundeAnlegenFormProps {
    onSuccess: (kunde: Kunde) => void;
    onBack: () => void;
    /** Kompakte Variante (z.B. innerhalb eines Modals): kein "Zurück"-Header. */
    headerVariant?: 'voll' | 'kompakt';
}

/**
 * Geteiltes Formular zum Anlegen eines neuen Kunden – verwendet von
 * ProjektErstellenModal und AnfrageEditor. Kundenart-Kacheln und Steuerfelder
 * teilt es mit dem Kundenformular der Kundenseite; Zustand und Speichern
 * (inkl. Duplikat-Rückfrage bei 409) liegen in `useKundeAnlegen`.
 */
export const KundeAnlegenForm: React.FC<KundeAnlegenFormProps> = ({
    onSuccess, onBack, headerVariant = 'voll',
}) => {
    const f = useKundeAnlegen(onSuccess);
    const { daten, setFeld } = f;
    const artText = KUNDENART_TEXTE[daten.kundenart];

    const handleSubmit = (e: React.FormEvent) => {
        e.preventDefault();
        void f.speichern(false);
    };

    return (
        <div className="space-y-4">
            {headerVariant === 'voll' && (
                <div className="flex items-center gap-3 mb-4">
                    <button type="button" onClick={onBack} aria-label="Zurück" title="Zurück" className="text-slate-500 hover:text-slate-700">
                        <ChevronLeft className="w-5 h-5" />
                    </button>
                    <h3 className="text-lg font-semibold text-slate-900">Neuen Kunden anlegen</h3>
                </div>
            )}

            <form onSubmit={handleSubmit} className="space-y-4">
                {f.error && (
                    <div className="p-3 bg-red-50 border border-red-200 rounded-lg text-red-700 text-sm">{f.error}</div>
                )}

                <KundeDuplikatHinweis
                    email={daten.email}
                    telefon={daten.telefon}
                    mobiltelefon={daten.mobiltelefon}
                    name={daten.name}
                    plz={daten.plz}
                    strasse={daten.strasse}
                    onTrefferKlick={f.bestehendenWaehlen}
                />

                <KundenArtAuswahl wert={daten.kundenart} onAendern={f.artWaehlen} />

                <div className="grid grid-cols-1 md:grid-cols-2 gap-4">
                    <div>
                        <Label htmlFor="kunde-anlegen-name">{artText.nameBeschriftung} *</Label>
                        <Input
                            id="kunde-anlegen-name"
                            value={daten.name}
                            onChange={e => setFeld('name', e.target.value)}
                            placeholder={artText.namePlatzhalter}
                            className="rounded-lg"
                        />
                    </div>
                    <div>
                        <div className="flex items-center justify-between mb-1.5">
                            <Label htmlFor="kunde-anlegen-nummer" className="mb-0">Kundennummer</Label>
                            <label className="flex items-center gap-1.5 text-sm cursor-pointer select-none">
                                <input
                                    type="checkbox"
                                    checked={f.autoKundennummer}
                                    onChange={e => f.setAutomatisch(e.target.checked)}
                                    className="accent-rose-600 w-4 h-4"
                                />
                                <span className="text-slate-600">Automatisch</span>
                            </label>
                        </div>
                        <Input
                            id="kunde-anlegen-nummer"
                            value={daten.kundennummer}
                            onChange={e => setFeld('kundennummer', e.target.value)}
                            placeholder={f.autoKundennummer ? 'Wird automatisch vergeben' : 'z. B. K-1234'}
                            disabled={f.autoKundennummer}
                            aria-invalid={f.kundennummerError ? 'true' : 'false'}
                            className={cn('rounded-lg disabled:bg-slate-50 disabled:text-slate-400', f.kundennummerError && 'border-red-600 bg-red-50')}
                        />
                        {f.kundennummerError && <p className="mt-1 text-xs text-red-700">{f.kundennummerError}</p>}
                    </div>
                </div>

                <div className="grid grid-cols-1 md:grid-cols-2 gap-4">
                    <div>
                        <Label>Anrede</Label>
                        <Select
                            options={[...KUNDEN_ANREDE_AUSWAHL]}
                            value={daten.anrede}
                            onChange={val => setFeld('anrede', val)}
                            placeholder="Anrede wählen"
                        />
                    </div>
                    <div>
                        <Label htmlFor="kunde-anlegen-ansprechpartner">Ansprechpartner</Label>
                        <Input
                            id="kunde-anlegen-ansprechpartner"
                            value={daten.ansprechspartner}
                            onChange={e => setFeld('ansprechspartner', e.target.value)}
                            placeholder="Vor- und Nachname"
                            className="rounded-lg"
                        />
                    </div>
                </div>

                <KundenSteuerFelder
                    kundenart={daten.kundenart}
                    ustIdNr={daten.ustIdNr}
                    leitwegId={daten.leitwegId}
                    onAendern={(feld, wert) => setFeld(feld, wert)}
                    fehlerZeigen={f.steuerFehlerZeigen}
                />

                <div>
                    <Label htmlFor="kunde-anlegen-email">E-Mail</Label>
                    <Input
                        id="kunde-anlegen-email"
                        type="email"
                        value={daten.email}
                        onChange={e => setFeld('email', e.target.value)}
                        placeholder="email@example.com"
                        className="rounded-lg"
                    />
                </div>

                <div className="grid grid-cols-1 md:grid-cols-2 gap-4">
                    <div>
                        <Label>Telefon</Label>
                        <PhoneInput
                            value={daten.telefon}
                            onChange={v => setFeld('telefon', v)}
                            variant="festnetz"
                            autoPrefillAreaCode
                            plz={daten.plz}
                            ort={daten.ort}
                        />
                    </div>
                    <div>
                        <Label>Mobiltelefon</Label>
                        <PhoneInput value={daten.mobiltelefon} onChange={v => setFeld('mobiltelefon', v)} variant="mobil" />
                    </div>
                </div>

                <AddressAutocomplete
                    value={{ strasse: daten.strasse, plz: daten.plz, ort: daten.ort }}
                    onChange={next => f.setDaten(prev => ({ ...prev, strasse: next.strasse, plz: next.plz, ort: next.ort }))}
                />

                <div className="md:w-1/3">
                    <Label htmlFor="kunde-anlegen-zahlungsziel">Zahlungsziel (Tage)</Label>
                    <Input
                        id="kunde-anlegen-zahlungsziel"
                        type="text"
                        inputMode="numeric"
                        value={daten.zahlungsziel}
                        onChange={e => setFeld('zahlungsziel', e.target.value)}
                        placeholder="8"
                        className="rounded-lg"
                    />
                </div>

                <div className="flex justify-end gap-3 pt-2">
                    <Button type="button" variant="outline" onClick={onBack} disabled={f.saving}>
                        Abbrechen
                    </Button>
                    <Button type="submit" disabled={f.saving}>
                        {f.saving ? 'Speichert …' : 'Kunde anlegen'}
                    </Button>
                </div>
            </form>

            <KundeDuplikatBestaetigungModal
                isOpen={!!f.duplikate}
                duplikate={f.duplikate || []}
                onAbbrechen={() => f.setDuplikate(null)}
                onBestehendenWaehlen={f.bestehendenWaehlen}
                onTrotzdemAnlegen={() => {
                    f.setDuplikate(null);
                    void f.speichern(true);
                }}
            />
        </div>
    );
};

export default KundeAnlegenForm;
