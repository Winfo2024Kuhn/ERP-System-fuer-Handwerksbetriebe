import { AlertTriangle, Plus, Trash2 } from 'lucide-react';
import { Button } from '../../components/ui/button';
import { DecimalInput } from '../../components/ui/decimal-input';
import { HintergrundInfo } from '../../components/ui/info-button';
import { Input } from '../../components/ui/input';
import { Label } from '../../components/ui/label';
import { Select } from '../../components/ui/select-custom';
import { monatsName } from '../../lib/datum';
import { cn } from '../../lib/utils';
import { KiVorschlagMarke } from '../../components/pdfDialog/KiAnzeigen';
import type { SammelZeile, ZeilenPruefung } from './sammelZuordnung';
import type { SammelZuordnen } from './useSammelZuordnen';

/** Zuordnungsliste: eine Zeile je Abrechnung in der Sammel-PDF, darunter „Zeile hinzufügen“. */
export function SammelZeilen({ id, s }: { id: string; s: SammelZuordnen }) {
    return (
        <section aria-labelledby={`${id}-zeilen`} className="space-y-3">
            <div className="flex items-center gap-1">
                <h3 id={`${id}-zeilen`} className="text-sm font-semibold text-slate-900">Lohnabrechnungen in der PDF</h3>
                <HintergrundInfo
                    titel="Sammel-PDF"
                    hintergrund="Beim Ablegen geht die PDF an die eingestellte KI. Sie sucht jede Abrechnung, den Namen, die Seiten und den Bruttolohn. Beim Speichern schneidet das Programm für jeden Mitarbeiter nur seine Seiten aus und legt sie bei ihm ab."
                    wirkung="Jeder Mitarbeiter bekommt nur seine eigene Abrechnung in die Akte. Gespeichert wird alles zusammen oder gar nichts. Wer für den Monat schon eine Abrechnung hat, wird übersprungen."
                />
                {s.seitenGesamt != null && (
                    <span className="ml-auto text-xs text-slate-600 tabular-nums">PDF mit {s.seitenGesamt} {s.seitenGesamt === 1 ? 'Seite' : 'Seiten'}</span>
                )}
            </div>
            {s.zeilen.map((z, i) => (
                <ZeileFelder key={z.schluessel} id={`${id}-z${z.schluessel}`} nr={i + 1} zeile={z} s={s}
                    pruefung={s.pruefung.zeilen[z.schluessel]} />
            ))}
            <Button variant="outline" size="sm" onClick={s.fuegeZeileHinzu} disabled={s.sendet}>
                <Plus aria-hidden className="h-4 w-4" />
                Zeile hinzufügen
            </Button>
        </section>
    );
}

interface ZeileProps {
    id: string;
    nr: number;
    zeile: SammelZeile;
    s: SammelZuordnen;
    pruefung: ZeilenPruefung | undefined;
}

function ZeileFelder({ id, nr, zeile: z, s, pruefung }: ZeileProps) {
    const uebersprungen = !!pruefung?.uebersprungen;
    const name = s.name(z.mitarbeiterId) || z.gefundenerName || 'Dieser Mitarbeiter';
    const aktiviere = () => s.setAktiv(z.schluessel);
    return (
        <div role="group" aria-label={`Zeile ${nr}`} onFocusCapture={aktiviere} onClick={aktiviere}
            className={cn('space-y-2 rounded-lg border p-3', uebersprungen ? 'border-amber-200 bg-amber-50/60' : 'border-slate-200 bg-white')}>
            <div className="flex items-end gap-2">
                <div className="min-w-0 flex-1">
                    <Label htmlFor={`${id}-mitarbeiter`} className="text-xs">Mitarbeiter</Label>
                    <Select id={`${id}-mitarbeiter`} aria-label="Mitarbeiter" value={z.mitarbeiterId} disabled={s.mitarbeiterLaden || s.sendet}
                        placeholder={s.mitarbeiterLaden ? 'Mitarbeiter werden geladen …' : 'Mitarbeiter wählen'}
                        options={s.mitarbeiterOptionen} onChange={wert => s.aendereZeile(z.schluessel, { mitarbeiterId: wert })} />
                </div>
                <Button variant="ghost" size="sm" aria-label="Zeile entfernen" title="Zeile entfernen" disabled={s.sendet}
                    onClick={() => s.entferneZeile(z.schluessel)}>
                    <Trash2 aria-hidden className="h-4 w-4" />
                </Button>
            </div>
            {/* Den Namen aus der PDF immer zeigen: eine falsch zugeordnete Lohnabrechnung landet sonst unbemerkt in fremder Akte. */}
            {z.gefundenerName && (z.mitarbeiterId
                ? <p className="text-xs text-slate-600">In der PDF: {z.gefundenerName}</p>
                : <ZeilenHinweis text={`In der PDF: ${z.gefundenerName}. Bitte Mitarbeiter wählen.`} />)}
            {uebersprungen && s.vorhandenMonat && (
                <ZeilenHinweis text={`${name} hat für ${monatsName(s.vorhandenMonat.monat)} schon eine Lohnabrechnung und wird nicht gespeichert.`} />
            )}
            <div className="grid grid-cols-[minmax(0,6rem)_minmax(0,1fr)] gap-2">
                <div>
                    <Label htmlFor={`${id}-seiten`} className="text-xs">Seiten</Label>
                    <Input id={`${id}-seiten`} value={z.seiten} maxLength={50} placeholder="z. B. 1-2" disabled={s.sendet}
                        onChange={e => s.aendereZeile(z.schluessel, { seiten: e.target.value })} />
                </div>
                <div>
                    <Label htmlFor={`${id}-brutto`} className="text-xs">Bruttolohn in €</Label>
                    <DecimalInput id={`${id}-brutto`} value={z.bruttolohn} placeholder="z. B. 2.879,80" disabled={s.sendet}
                        onChange={wert => s.aendereZeile(z.schluessel, { bruttolohn: wert })} />
                </div>
            </div>
            {pruefung?.fehler && <p role="alert" className="text-sm text-rose-700">{pruefung.fehler}</p>}
            {z.ausKi && !uebersprungen && <KiVorschlagMarke />}
        </div>
    );
}

function ZeilenHinweis({ text }: { text: string }) {
    return (
        <p className="flex items-start gap-1.5 text-xs font-medium text-amber-800">
            <AlertTriangle aria-hidden className="mt-0.5 h-3.5 w-3.5 shrink-0 text-amber-600" />
            {text}
        </p>
    );
}
