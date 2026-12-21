import { useId, useState, type ReactNode } from 'react';
import { Info, Loader2 } from 'lucide-react';
import { Button } from '../../../components/ui/button';
import { Dialog, DialogContent, DialogFooter, DialogHeader, DialogTitle } from '../../../components/ui/dialog';
import { Input } from '../../../components/ui/input';
import { Label } from '../../../components/ui/label';
import { normalisiereIban } from '../../../lib/iban';
import { cn } from '../../../lib/utils';
import { IbanFeld } from './IbanFeld';
import { BESTAETIGUNG_FAELLT_WEG, entwurfAus, leererEntwurf, MAX_LAENGE, pruefeEntwurf, type BankverbindungEntwurf, type LieferantBankverbindung } from './bankverbindung';

interface Props {
    /** `null` = neue Bankverbindung anlegen. */
    bankverbindung: LieferantBankverbindung | null;
    darfBestaetigen: boolean;
    speichert: boolean;
    /** Liefert true, wenn gespeichert wurde; dann schließt der Dialog. */
    onSpeichern: (entwurf: BankverbindungEntwurf) => Promise<boolean>;
    onSchliessen: () => void;
}

const STANDARD_OHNE_RECHT = 'Den Standard legen alle fest, die Rechnungen genehmigen dürfen.';

/** Hinweis, was beim Speichern mit „bestätigt“ passiert (wie der Server). */
function bestaetigtHinweis(bankverbindung: LieferantBankverbindung | null, entwurf: BankverbindungEntwurf, darfBestaetigen: boolean): string | null {
    if (bankverbindung === null) {
        return darfBestaetigen
            ? 'Was du hier einträgst, gilt gleich als bestätigt. Prüfe eine neue IBAN vorher telefonisch beim Lieferanten.'
            : 'Du darfst keine Rechnungen genehmigen. Die Bankverbindung wird deshalb als „nicht bestätigt“ gespeichert.';
    }
    const vorher = entwurfAus(bankverbindung);
    const ibanGeaendert = normalisiereIban(entwurf.iban) !== bankverbindung.iban;
    if (darfBestaetigen) {
        return ibanGeaendert ? 'Die geänderte IBAN gilt gleich als bestätigt. Prüfe sie vorher telefonisch beim Lieferanten.' : null;
    }
    const geaendert = ibanGeaendert || entwurf.bic.trim() !== vorher.bic.trim() || entwurf.kontoinhaber.trim() !== vorher.kontoinhaber.trim();
    return bankverbindung.bestaetigt && geaendert ? BESTAETIGUNG_FAELLT_WEG : null;
}

/**
 * Dialog „Bankverbindung hinzufügen“ bzw. „… bearbeiten“. Speichern ist gesperrt (mit Grund), bis die
 * IBAN stimmt. Den Formularstand setzt der Aufrufer per `key` zurück.
 */
export function BankverbindungDialog({ bankverbindung, darfBestaetigen, speichert, onSpeichern, onSchliessen }: Props) {
    const id = useId();
    const [entwurf, setEntwurf] = useState<BankverbindungEntwurf>(() => bankverbindung ? entwurfAus(bankverbindung) : leererEntwurf());
    const setze = (teil: Partial<BankverbindungEntwurf>) => setEntwurf(vorher => ({ ...vorher, ...teil }));
    const fehler = pruefeEntwurf(entwurf);
    const hinweis = bestaetigtHinweis(bankverbindung, entwurf, darfBestaetigen);

    const schliessen = (auf: boolean) => { if (!auf && !speichert) onSchliessen(); };
    const speichern = async () => {
        if (fehler || speichert) return;
        if (await onSpeichern(entwurf)) onSchliessen();
    };

    return (
        <Dialog open onOpenChange={schliessen} aria-labelledby={`${id}-titel`} className="w-full max-w-lg">
            <DialogContent>
                <DialogHeader>
                    <DialogTitle id={`${id}-titel`}>{bankverbindung ? 'Bankverbindung bearbeiten' : 'Bankverbindung hinzufügen'}</DialogTitle>
                </DialogHeader>
                <form id={`${id}-form`} noValidate className="grid gap-4 py-2" onSubmit={(e) => { e.preventDefault(); void speichern(); }}>
                    <Feld id={`${id}-iban`} label="IBAN *">
                        <IbanFeld id={`${id}-iban`} wert={entwurf.iban} onAendern={iban => setze({ iban })} autoFocus={!bankverbindung} />
                    </Feld>
                    <div className="grid grid-cols-[10rem_1fr] gap-4">
                        <Feld id={`${id}-bic`} label="BIC">
                            <Input id={`${id}-bic`} className="h-10 font-mono uppercase" value={entwurf.bic} maxLength={MAX_LAENGE.bic}
                                aria-invalid={fehler?.feld === 'bic' || undefined}
                                aria-describedby={fehler?.feld === 'bic' ? `${id}-grund` : undefined}
                                onChange={e => setze({ bic: e.target.value.toUpperCase() })} />
                        </Feld>
                        <Feld id={`${id}-bank`} label="Bank">
                            <Input id={`${id}-bank`} className="h-10" value={entwurf.bankName} maxLength={MAX_LAENGE.bankName}
                                placeholder="z. B. Sparkasse Musterstadt" onChange={e => setze({ bankName: e.target.value })} />
                        </Feld>
                    </div>
                    <Feld id={`${id}-inhaber`} label="Kontoinhaber">
                        <Input id={`${id}-inhaber`} className="h-10" value={entwurf.kontoinhaber} maxLength={MAX_LAENGE.kontoinhaber}
                            placeholder="Leer = Name des Lieferanten" onChange={e => setze({ kontoinhaber: e.target.value })} />
                    </Feld>
                    <label className={cn('flex items-start gap-2 text-sm text-slate-700', darfBestaetigen ? 'cursor-pointer' : 'cursor-not-allowed')}>
                        <input type="checkbox" checked={entwurf.standard} onChange={e => setze({ standard: e.target.checked })}
                            disabled={!darfBestaetigen} aria-describedby={darfBestaetigen ? undefined : `${id}-standard-grund`}
                            className="mt-0.5 h-4 w-4 rounded border-slate-300 text-rose-600 focus:ring-rose-500 disabled:bg-slate-100" />
                        <span>
                            <span className="font-medium">Standard für Überweisungen</span>
                            <span className="block text-slate-500">Gilt, wenn auf einer Rechnung keine IBAN steht.</span>
                            {!darfBestaetigen && <span id={`${id}-standard-grund`} className="block text-slate-500">{STANDARD_OHNE_RECHT}</span>}
                        </span>
                    </label>
                    {hinweis && (
                        <p className={cn('flex items-start gap-2 rounded-lg px-3 py-2 text-sm', hinweis === BESTAETIGUNG_FAELLT_WEG
                            ? 'border border-amber-200 bg-amber-50 text-amber-900' : 'bg-slate-50 text-slate-600')}>
                            <Info aria-hidden className={cn('mt-0.5 h-4 w-4 shrink-0', hinweis === BESTAETIGUNG_FAELLT_WEG ? 'text-amber-600' : 'text-slate-400')} />
                            {hinweis}
                        </p>
                    )}
                </form>
                <DialogFooter className="items-center gap-2">
                    {fehler && <p id={`${id}-grund`} className="mr-auto text-sm text-slate-600">{fehler.feld === 'bic' ? fehler.meldung : 'Bitte eine gültige IBAN eintragen.'}</p>}
                    <Button type="button" variant="outline" disabled={speichert} onClick={() => schliessen(false)}>Abbrechen</Button>
                    <Button type="submit" form={`${id}-form`} disabled={Boolean(fehler) || speichert} title={fehler?.meldung}
                        aria-describedby={fehler ? `${id}-grund` : undefined}>
                        {speichert && <Loader2 aria-hidden className="mr-2 h-4 w-4 motion-safe:animate-spin" />}
                        {speichert ? 'Speichert …' : 'Speichern'}
                    </Button>
                </DialogFooter>
            </DialogContent>
        </Dialog>
    );
}

function Feld({ id, label, children }: { id: string; label: string; children: ReactNode }) {
    return (
        <div className="min-w-0 space-y-1.5">
            <Label htmlFor={id}>{label}</Label>
            {children}
        </div>
    );
}
