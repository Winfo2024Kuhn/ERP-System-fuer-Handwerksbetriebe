import { Link } from 'react-router-dom';
import { AlertTriangle } from 'lucide-react';
import { DecimalInput } from '../ui/decimal-input';
import { HintergrundInfo } from '../ui/info-button';
import { Schalter } from '../ui/schalter';
import { Select } from '../ui/select-custom';
import type { AktiverMitarbeiter } from '../../features/mitarbeiter/aktiveMitarbeiter';
import type { KasseEinstellung } from '../../types';
import { modalInputCls } from './belegFormat';
import { formatBetrag } from '../../lib/dezimalZahl';
import { ehegattengehaltBetrag, ehegattengehaltOptionen } from './ehegattengehaltRegeln';
import { FieldRow } from './NeueBuchungDialog';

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

/**
 * Abschnitt „Ehegattengehalt-Automatik“ der Kassen-Einstellungen: Ein/Aus,
 * die Person und der Tag. Den Betrag zeigt er nur an, er kommt vom Mitarbeiter.
 */
export function EhegattengehaltAbschnitt({ einstellung, gespeichert, mitarbeiter, laedt, tag, onTag, onChange }: Props) {
    const personId = einstellung.ehegattengehaltMitarbeiterId ?? null;
    const betrag = ehegattengehaltBetrag(personId, mitarbeiter, { mitarbeiterId: gespeichert.ehegattengehaltMitarbeiterId ?? null, betrag: gespeichert.ehegattengehaltBetrag ?? null });
    const personName = mitarbeiter.find(m => m.id === personId)?.name ?? einstellung.ehegattengehaltMitarbeiterName ?? 'dieser Person';
    return (
        <>
            <h3 className="font-semibold text-slate-900 mb-2 text-sm pt-2 border-t border-slate-200">Ehegattengehalt-Automatik</h3>
            <p className="text-xs text-slate-500 mb-3">
                Wird am Stichtag automatisch auf <strong>Löhne &amp; Gehälter</strong> gebucht, reine Buchhaltung, keine Kostenstelle.
            </p>
            <Schalter className="mb-3" an={einstellung.ehegattengehaltAktiv} onChange={ehegattengehaltAktiv => onChange({ ehegattengehaltAktiv })} beschriftung="Jeden Monat automatisch buchen" />
            {einstellung.ehegattengehaltAktiv && (
                <>
                    <div className="mb-1 flex items-center gap-1 text-xs font-semibold uppercase tracking-wide text-slate-500">
                        Wer bekommt das Gehalt? <WerBekommtInfo />
                    </div>
                    <div className="mb-3">
                        <Select
                            aria-label="Wer bekommt das Gehalt?"
                            disabled={laedt}
                            placeholder={laedt ? 'Mitarbeiter werden geladen …' : '– bitte wählen –'}
                            value={personId == null ? '' : String(personId)}
                            onChange={v => onChange({ ehegattengehaltMitarbeiterId: v ? Number(v) : null })}
                            options={ehegattengehaltOptionen(mitarbeiter, { id: gespeichert.ehegattengehaltMitarbeiterId ?? null, name: gespeichert.ehegattengehaltMitarbeiterName ?? null })}
                        />
                        {personId != null && !laedt && (betrag != null
                            ? <p className="mt-1 text-sm text-slate-700"><span className="font-semibold tabular-nums text-slate-900">{formatBetrag(betrag)} €</span> im Monat, laut Mitarbeiter</p>
                            : <p className="mt-2 flex items-start gap-2 rounded-md border border-amber-200 bg-amber-50 p-2 text-xs text-amber-900">
                                <AlertTriangle aria-hidden="true" className="h-4 w-4 shrink-0" />
                                <span>Bei {personName} ist kein fester Monatslohn hinterlegt. Bitte unter Mitarbeiter → Lohn eintragen. <Link to="/mitarbeiter" className="font-medium underline hover:text-amber-950">Zu den Mitarbeitern</Link></span>
                            </p>)}
                    </div>
                    <FieldRow label="Tag des Monats (1–28)">
                        <DecimalInput aria-label="Tag des Monats (1–28)" value={tag} onChange={onTag} className={modalInputCls} />
                    </FieldRow>
                </>
            )}
        </>
    );
}

const WerBekommtInfo = () => (
    <HintergrundInfo
        titel="Wer bekommt das Gehalt?"
        hintergrund="Am eingestellten Tag bucht das Programm jeden Monat den Lohn dieser Person als Barauszahlung aus der Kasse (Konto 4120). Den Betrag nimmt es vom Mitarbeiter: fester Monatslohn oder die Minijob-Grenze des Monats."
        wirkung="Den Betrag ändern Sie nur beim Mitarbeiter. Reicht das Bargeld nicht, bucht das Programm vorher eine Privateinlage. Schon gebuchte Monate bleiben unverändert. Zu jeder Zahlung legt das Programm eine Lohnquittung an. Lassen Sie sie unterschreiben und heben Sie sie auf: Das Finanzamt erkennt ein Ehegattengehalt nur an, wenn es jeden Monat pünktlich gezahlt wird. Am sichersten ist eine Überweisung auf ein Konto, über das die Person selbst verfügt."
    />
);
