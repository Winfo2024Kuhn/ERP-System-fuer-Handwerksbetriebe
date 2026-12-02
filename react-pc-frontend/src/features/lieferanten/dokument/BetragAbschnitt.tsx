import { DecimalInput } from '../../../components/ui/decimal-input';
import { HintergrundInfo } from '../../../components/ui/info-button';
import { SegmentAuswahl } from '../../../components/ui/segment-auswahl';
import { formatEur } from '../../../lib/dezimalZahl';
import type { MwstAuswahl } from './betragRechnung';
import { berechne, wechsleBetragArt, wechsleMwst } from './dokumentFormular';
import type { AbschnittProps } from './abschnittProps';

const INFO_HINTERGRUND = 'Steht auf der Rechnung nur ein Steuersatz, reicht ein Betrag: Das Programm rechnet den anderen Betrag und die MwSt aus. Stehen mehrere Sätze darauf (z. B. 22 % und 19 %), „Gemischt“ wählen und Netto und Brutto von der Rechnung abschreiben.';
const INFO_WIRKUNG = 'Das Netto verteilt sich als Kosten auf Projekte und Kostenstellen, das Brutto steht in den Offenen Posten und ist der Betrag, der bezahlt wird.';

/** Beträge: Steuersatz wählen und EINEN Betrag eintragen; bei „Gemischt“ Netto und Brutto. */
export function BetragAbschnitt({ formular, setFormular, gesperrt, fehler }: AbschnittProps) {
    const b = berechne(formular);
    const gesperrtGrund = gesperrt ? 'Erst „Bearbeiten“ klicken.' : null;
    const optionen = [
        { wert: '19', text: '19 %' },
        { wert: '7', text: '7 %' },
        { wert: '0', text: '0 %' },
        { wert: 'gemischt', text: 'Gemischt' },
    ].map(o => ({ ...o, gesperrt: gesperrtGrund }));

    return (
        <section className="space-y-3" aria-labelledby="betrag-titel">
            <div className="flex items-center gap-1.5">
                <h3 id="betrag-titel" className="text-sm font-semibold text-slate-900">Betrag</h3>
                <HintergrundInfo titel="MwSt-Satz" hintergrund={INFO_HINTERGRUND} wirkung={INFO_WIRKUNG} />
            </div>
            <SegmentAuswahl
                beschriftung="MwSt-Satz"
                wert={formular.mwst}
                onChange={wert => setFormular(f => wechsleMwst(f, wert as MwstAuswahl))}
                optionen={optionen}
            />

            {formular.mwst === 'gemischt' ? (
                <div className="space-y-1">
                    <div className="grid grid-cols-2 gap-3">
                        <DecimalInput label="Netto" value={formular.netto} placeholder="0,00" disabled={gesperrt} error={fehler.netto}
                            onChange={wert => setFormular(f => ({ ...f, netto: wert }))} className="text-right tabular-nums" />
                        <DecimalInput label="Brutto" value={formular.brutto} placeholder="0,00" disabled={gesperrt} error={fehler.brutto}
                            onChange={wert => setFormular(f => ({ ...f, brutto: wert }))} className="text-right tabular-nums" />
                    </div>
                    {b.mwst != null && <p className="text-sm tabular-nums text-slate-600">= {formatEur(b.mwst)} MwSt</p>}
                </div>
            ) : (
                <div className="space-y-1">
                    <div className="flex items-start gap-2">
                        <SegmentAuswahl
                            beschriftung="Betrag eingeben als"
                            wert={formular.betragArt}
                            onChange={wert => setFormular(f => wechsleBetragArt(f, wert === 'netto' ? 'netto' : 'brutto'))}
                            optionen={[
                                { wert: 'brutto', text: 'Brutto', gesperrt: gesperrtGrund },
                                { wert: 'netto', text: 'Netto', gesperrt: gesperrtGrund },
                            ]}
                            className="shrink-0"
                        />
                        <div className="min-w-0 flex-1">
                            <DecimalInput
                                value={formular.betrag}
                                onChange={wert => setFormular(f => ({ ...f, betrag: wert }))}
                                aria-label={`Betrag ${formular.betragArt}`}
                                placeholder="0,00"
                                disabled={gesperrt}
                                error={fehler.betrag}
                                className="text-right tabular-nums"
                            />
                        </div>
                    </div>
                    {b.netto != null && b.brutto != null && b.mwst != null && (
                        <p className="text-sm tabular-nums text-slate-600">
                            = {formular.betragArt === 'brutto' ? `${formatEur(b.netto)} netto` : `${formatEur(b.brutto)} brutto`} · {formatEur(b.mwst)} MwSt
                        </p>
                    )}
                </div>
            )}
        </section>
    );
}
