import { Palmtree, TrendingUp } from 'lucide-react';
import { InfoAbschnitt, InfoButton } from '../../components/ui/info-button';
import { anspruchHinweis, formatUrlaubstage, vorjahresHinweis } from '../../lib/urlaubstage';
import type { JahresSaldo } from './jahresSaldo';
import { saldoText, stundenText } from './stundenText';

/** Gesamtstundenkonto und Resturlaub des gewählten Jahres. */
export function JahresUebersicht({ saldo }: { saldo: JahresSaldo }) {
    return (
        <div className="grid grid-cols-1 md:grid-cols-2 gap-4">
            <StundenkontoKarte gesamt={saldo.gesamt} jahr={saldo.jahr} />
            <ResturlaubKarte urlaub={saldo.urlaub} jahr={saldo.jahr} />
        </div>
    );
}

function StundenkontoKarte({ gesamt, jahr }: { gesamt: JahresSaldo['gesamt']; jahr: number }) {
    const imPlus = gesamt.saldo >= 0;
    return (
        <div className="bg-gradient-to-br from-slate-50 to-slate-100 p-4 rounded-lg border border-slate-200 shadow-sm">
            <div className="flex items-center gap-3">
                <div className={`p-2 rounded-lg ${imPlus ? 'bg-emerald-100 text-emerald-600' : 'bg-rose-100 text-rose-600'}`}>
                    <TrendingUp className="w-5 h-5" />
                </div>
                <div className="flex-1">
                    <p className="text-sm text-slate-500 font-medium">Gesamtstundenkonto {jahr}</p>
                    <p className={`text-2xl font-bold ${imPlus ? 'text-emerald-600' : 'text-rose-600'}`}>{saldoText(Number(gesamt.saldo))}</p>
                </div>
                <div className="text-right text-xs text-slate-400">
                    <p>Ist: {stundenText(Number(gesamt.istStunden))}</p>
                    <p>Soll: {stundenText(Number(gesamt.sollStunden))}</p>
                </div>
            </div>
        </div>
    );
}

function ResturlaubKarte({ urlaub, jahr }: { urlaub: JahresSaldo['urlaub']; jahr: number }) {
    const ausVorjahr = vorjahresHinweis(urlaub);
    const zumAnspruch = anspruchHinweis(urlaub.anspruchArt, urlaub.eintrittsdatum);
    return (
        <div className="bg-gradient-to-br from-green-50 to-emerald-50 p-4 rounded-lg border border-emerald-200 shadow-sm">
            <div className="flex items-center gap-3">
                <div className="p-2 bg-green-100 text-green-600 rounded-lg">
                    <Palmtree className="w-5 h-5" />
                </div>
                <div className="flex-1">
                    <p className="flex items-center gap-1 text-sm text-green-700 font-medium">
                        Resturlaub {jahr}
                        <InfoButton titel="Resturlaub">
                            <InfoAbschnitt titel="Was steckt dahinter?">
                                <p>Urlaub vor heute zählt als genommen, Urlaub ab heute als geplant. Halbe Urlaubstage zählen als 0,5 Tage. Korrekturen aus den Zeitkonto-Korrekturen werden dazugerechnet.</p>
                                <p className="mt-1">Urlaub, der im Vorjahr übrig war, wird mitgenommen und zuerst verbraucht. Was bis zum Verfallstag (Einstellungen → Zeiterfassung) nicht genommen ist, fällt weg.</p>
                            </InfoAbschnitt>
                            <InfoAbschnitt titel="Was bewirkt das?">
                                <p>Der Resturlaub ist Jahresanspruch plus Übertrag aus dem Vorjahr minus verfallene, genommene und geplante Tage plus Korrekturen – genau diese Zahl prüft das Programm, wenn ein neuer Urlaubsantrag kommt. Den Übertrag änderst du beim Mitarbeiter.</p>
                            </InfoAbschnitt>
                        </InfoButton>
                    </p>
                    <p className="text-2xl font-bold text-green-700 tabular-nums">{formatUrlaubstage(urlaub.verbleibend)} Tage</p>
                    {ausVorjahr && <p className="text-xs text-green-700">{ausVorjahr}</p>}
                </div>
                <div className="text-right text-xs text-green-600 tabular-nums">
                    <p>Anspruch: {formatUrlaubstage(urlaub.jahresanspruch)}</p>
                    {zumAnspruch && <p>{zumAnspruch}</p>}
                    {Number(urlaub.uebertragVorjahr) > 0 && <p>Aus {jahr - 1}: {formatUrlaubstage(urlaub.uebertragVorjahr)}</p>}
                    <p>Genommen: {formatUrlaubstage(urlaub.genommen)}</p>
                    {urlaub.geplant > 0 && <p>Geplant: {formatUrlaubstage(urlaub.geplant)}</p>}
                </div>
            </div>
        </div>
    );
}
