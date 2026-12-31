import type { Beleg, Sachkonto } from '../../../types';
import { LinkKnopf } from '../../../components/ui/button';
import { KontoWahl } from '../KontoWahl';
import { KostenzielFeld } from '../KostenzielFeld';
import { PruefAbschnitt } from './PruefAbschnitt';
import type { PruefFormular } from './pruefFormular';

const QUELLE = { KI: 'Vorschlag', HISTORIE: 'Wie beim letzten Mal', LIEFERANT_STANDARD: 'Beim Lieferanten hinterlegt' } as const;

interface Props {
    beleg: Beleg;
    f: PruefFormular;
    setze: (teil: Partial<PruefFormular>) => void;
    sachkonten: Sachkonto[];
    /** Projekt und Kostenstelle gibt es nur bei Barausgaben. */
    mitKostenziel: boolean;
}

function herkunft(beleg: Beleg, sachkontoId: number | null): string | null {
    const vorschlag = beleg.vorschlagSachkonto;
    if (sachkontoId === null) return beleg.kiKostenkontoHinweis ? `Kein Vorschlag: ${beleg.kiKostenkontoHinweis}` : null;
    if (vorschlag?.id === sachkontoId) return [QUELLE[vorschlag.quelle], vorschlag.begruendung].filter(Boolean).join(': ');
    return sachkontoId === beleg.sachkontoId ? null : 'Von dir gewählt.';
}

/** Nur bei Bargeld: wofür das Geld war und, wenn bekannt, für welches Projekt oder welche Kostenstelle. */
export function WofuerAbschnitt({ beleg, f, setze, sachkonten, mitKostenziel }: Props) {
    const hinweis = herkunft(beleg, f.sachkontoId);
    const verteilt = (beleg.zuordnung?.anzahl ?? 0) > 1;
    return (
        <PruefAbschnitt titel="Wofür war das?">
            <KontoWahl sachkonten={sachkonten} wert={f.sachkontoId} onChange={(sachkontoId) => setze({ sachkontoId })} />
            {hinweis && <p className="mt-1.5 text-sm text-slate-600">{hinweis}</p>}
            {mitKostenziel && (verteilt ? (
                <div className="mt-4 flex flex-wrap items-center justify-between gap-2 rounded-lg border border-slate-200 bg-slate-50 px-3 py-2 text-sm text-slate-700">
                    Die Kosten sind auf {beleg.zuordnung?.anzahl} Ziele verteilt. Das bleibt so.
                    <LinkKnopf to="/bestellungen" variant="ghost" size="sm">Zu den Bestellungen</LinkKnopf>
                </div>
            ) : <div className="mt-4"><KostenzielFeld wert={f.kosten} onChange={(kosten) => setze({ kosten, kostenGeaendert: true })} /></div>)}
        </PruefAbschnitt>
    );
}
