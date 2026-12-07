import { Gem } from 'lucide-react';
import { KiHinweis, KiLiestAnzeige, KiVorschlagMarke } from '../../../components/pdfDialog/KiAnzeigen';
import { WarnHinweis } from '../../../components/pdfDialog/WarnHinweis';
import { Button } from '../../../components/ui/button';
import { DecimalInput } from '../../../components/ui/decimal-input';
import { Label } from '../../../components/ui/label';
import { Select } from '../../../components/ui/select-custom';
import { formatProzent } from '../../../lib/dezimalZahl';
import { useKiFunktionAktiv } from '../../ki/useKiAktiv';
import { jahrOptionen, satzAusEingaben } from './bgBescheidRegeln';
import { BeitragInfo, FassungenInfo, KiAuslesenInfo, LohnsummeInfo } from './bgInfos';
import type { BgFeld } from './bgBeitragTypen';
import type { BgBescheidFormular } from './useBgBescheidFormular';

interface Props {
    id: string;
    f: BgBescheidFormular;
    heute: Date;
}

/** Linke Spalte im Dialog „BG-Bescheid eintragen/korrigieren“: KI auf Wunsch, Jahr, Beitrag, Lohnsumme und der Satz daraus. */
export function BgBescheidFelder({ id, f, heute }: Props) {
    const satz = satzAusEingaben(f.werte.beitrag, f.werte.lohnsumme);
    return (
        <div className="space-y-4">
            <KiAuslesen f={f} />
            <div>
                <Label htmlFor={`${id}-jahr`}>Jahr</Label>
                <Select id={`${id}-jahr`} aria-label="Jahr" options={jahrOptionen(heute)} value={f.werte.jahr}
                    onChange={wert => f.setze('jahr', wert)} disabled={f.sendet} error={f.fehler.jahr} />
                {f.ki.gefuellt.includes('jahr') && <KiVorschlagMarke />}
            </div>
            {f.ersetztBisherigen && (
                <WarnHinweis ansage text={`Für ${f.werte.jahr} ist schon ein Bescheid eingetragen. Der bisherige bleibt als frühere Fassung erhalten.`} />
            )}
            {f.jahrBelegtBeimKorrigieren && <WarnHinweis ansage text={`Für ${f.werte.jahr} ist schon ein Bescheid eingetragen. Bitte dort korrigieren.`} />}
            <BetragFeld id={`${id}-beitrag`} name="Beitrag laut Bescheid in €" info={<BeitragInfo />} feld="beitrag" f={f} beispiel="z. B. 3.786,00" />
            <BetragFeld id={`${id}-lohnsumme`} name="Lohnsumme laut Bescheid in €" info={<LohnsummeInfo />} feld="lohnsumme" f={f} beispiel="z. B. 176.900,00" />
            <p className="rounded-lg bg-slate-50 px-3 py-2 text-sm text-slate-700" aria-live="polite">
                {satz != null
                    ? <>Daraus ergibt sich ein Satz von <span className="font-semibold tabular-nums text-slate-900">{formatProzent(satz)}</span>.</>
                    : 'Der Satz ergibt sich aus Beitrag geteilt durch Lohnsumme.'}
            </p>
            {f.bescheid && (
                <p className="flex items-center gap-1 text-sm text-slate-600">
                    Der bisherige Stand bleibt als frühere Fassung erhalten.
                    <FassungenInfo />
                </p>
            )}
        </div>
    );
}

function KiAuslesen({ f }: { f: BgBescheidFormular }) {
    const kiAktiv = useKiFunktionAktiv('LOHN_AUSLESEN');
    if (!f.datei || !kiAktiv) return null;
    return (
        <div className="space-y-2">
            <div className="flex items-center gap-1">
                <Button variant="outline" size="sm" onClick={f.kiAuslesen} disabled={f.ki.liest || f.sendet}>
                    <Gem aria-hidden className="h-4 w-4" />
                    Mit KI auslesen
                </Button>
                <KiAuslesenInfo />
            </div>
            {f.ki.liest && <KiLiestAnzeige />}
            {!f.ki.liest && f.ki.gefuellt.length > 0 && (
                <p role="status" className="flex items-center gap-1 text-sm font-medium text-rose-700">
                    <Gem aria-hidden className="h-4 w-4" />
                    Von der KI gelesen. Bitte prüfen.
                </p>
            )}
            {!f.ki.liest && f.ki.hinweis && <KiHinweis text={f.ki.hinweis} />}
        </div>
    );
}

function BetragFeld({ id, name, info, feld, f, beispiel }: { id: string; name: string; info: React.ReactNode; feld: BgFeld; f: BgBescheidFormular; beispiel: string }) {
    return (
        <div>
            <div className="flex items-center gap-1">
                <Label htmlFor={id} className="mb-0">{name}</Label>
                {info}
            </div>
            <DecimalInput id={id} aria-label={name} value={f.werte[feld]} onChange={wert => f.setze(feld, wert)} placeholder={beispiel}
                error={f.fehler[feld]} disabled={f.sendet} className="mt-1.5 tabular-nums" />
            {f.ki.gefuellt.includes(feld) && <KiVorschlagMarke />}
        </div>
    );
}
