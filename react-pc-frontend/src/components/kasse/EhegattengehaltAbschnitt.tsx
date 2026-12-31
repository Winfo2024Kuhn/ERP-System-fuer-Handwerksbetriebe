import { Link } from 'react-router-dom';
import { AlertTriangle } from 'lucide-react';
import { FormFeld } from '../../features/kasse/buchen/FormFeld';
import { EhegattengehaltInfo } from '../../features/kasse/gehalt/EhegattengehaltInfo';
import type { AktiverMitarbeiter } from '../../features/mitarbeiter/aktiveMitarbeiter';
import { formatEur } from '../../lib/dezimalZahl';
import type { KasseEinstellung } from '../../types';
import { AuswahlKarten } from '../ui/auswahl-karten';
import { DecimalInput } from '../ui/decimal-input';
import { Schalter } from '../ui/schalter';
import { Select } from '../ui/select-custom';
import { ehegattengehaltBetrag, ehegattengehaltOptionen } from './ehegattengehaltRegeln';

interface Props {
    einstellung: KasseEinstellung;
    /** Stand vom Server, für den Betrag der gespeicherten Person. */
    gespeichert: KasseEinstellung;
    mitarbeiter: AktiverMitarbeiter[];
    laedt: boolean;
    tag: string;
    onTag: (tag: string) => void;
    onChange: (teil: Partial<KasseEinstellung>) => void;
}

/** Abschnitt „Ehegattengehalt“ der Kassen-Einstellungen: erinnern ja oder nein, Person, Zahlweg, Tag. Den Betrag zeigt er nur an. */
export function EhegattengehaltAbschnitt({ einstellung, gespeichert, mitarbeiter, laedt, tag, onTag, onChange }: Props) {
    const personId = einstellung.ehegattengehaltMitarbeiterId ?? null;
    const betrag = ehegattengehaltBetrag(personId, mitarbeiter, { mitarbeiterId: gespeichert.ehegattengehaltMitarbeiterId ?? null, betrag: gespeichert.ehegattengehaltBetrag ?? null });
    const personName = mitarbeiter.find((m) => m.id === personId)?.name ?? einstellung.ehegattengehaltMitarbeiterName ?? 'dieser Person';
    return (
        <section className="space-y-4 border-t border-slate-200 pt-5">
            <div>
                <h4 className="flex items-center gap-1.5 font-semibold text-slate-900">Ehegattengehalt <EhegattengehaltInfo /></h4>
                <p className="mt-1 text-sm text-slate-600">Das Programm erinnert dich am Stichtag. Gebucht wird erst, wenn du die Zahlung bestätigst.</p>
            </div>
            <Schalter an={einstellung.ehegattengehaltAktiv} onChange={(ehegattengehaltAktiv) => onChange({ ehegattengehaltAktiv })} beschriftung="Jeden Monat an das Gehalt erinnern" />
            {einstellung.ehegattengehaltAktiv && (
                <>
                    <FormFeld titel="Wer bekommt das Gehalt?">
                        <Select aria-label="Wer bekommt das Gehalt?" disabled={laedt} placeholder={laedt ? 'Mitarbeiter werden geladen …' : 'Person auswählen'} value={personId == null ? '' : String(personId)}
                            onChange={(v) => onChange({ ehegattengehaltMitarbeiterId: v ? Number(v) : null })}
                            options={ehegattengehaltOptionen(mitarbeiter, { id: gespeichert.ehegattengehaltMitarbeiterId ?? null, name: gespeichert.ehegattengehaltMitarbeiterName ?? null })} />
                        {personId != null && !laedt && (betrag != null
                            ? <p className="mt-1.5 text-sm text-slate-700"><strong className="font-semibold tabular-nums text-slate-900">{formatEur(betrag)}</strong> im Monat, laut Mitarbeiter</p>
                            : <p className="mt-2 flex items-start gap-2 rounded-lg border border-amber-200 bg-amber-50 p-3 text-sm text-amber-950">
                                <AlertTriangle aria-hidden="true" className="mt-0.5 h-4 w-4 shrink-0" />
                                <span>Bei {personName} ist kein fester Monatslohn eingetragen. Trag ihn unter Mitarbeiter, Lohn ein. <Link to="/mitarbeiter" className="font-medium underline">Zu den Mitarbeitern</Link></span>
                            </p>)}
                    </FormFeld>
                    <FormFeld titel="Wie wird gezahlt?">
                        <AuswahlKarten beschriftung="Wie wird gezahlt?" wert={einstellung.ehegattengehaltZahlweg ?? 'BAR'} onChange={(ehegattengehaltZahlweg) => onChange({ ehegattengehaltZahlweg })} optionen={[
                            { wert: 'BAR', titel: 'Bar aus der Kasse', text: 'Mit Lohnquittung zum Unterschreiben.' },
                            { wert: 'UEBERWEISUNG', titel: 'Überweisung', text: 'Der Kontoauszug ist der Nachweis. Im Kassenbuch steht nichts.' },
                        ]} />
                    </FormFeld>
                    <FormFeld titel="Tag des Monats (1–28)"><DecimalInput integer aria-label="Tag des Monats (1–28)" value={tag} onChange={onTag} className="max-w-32" /></FormFeld>
                </>
            )}
        </section>
    );
}
