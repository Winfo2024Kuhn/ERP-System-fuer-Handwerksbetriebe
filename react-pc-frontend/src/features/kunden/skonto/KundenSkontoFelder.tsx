import { ExternalLink, Lock } from 'lucide-react';
import { Link } from 'react-router-dom';
import { useOptionalAuth } from '../../../auth/AuthContext';
import { SkontoFelder } from '../../../components/skonto/SkontoFelder';
import { HintergrundInfo } from '../../../components/ui/info-button';
import { Select } from '../../../components/ui/select-custom';
import { SKONTO_EINSTELLUNG_PFAD, skontoFuerKunden, skontoText, type SkontoRegel } from '../../../lib/skonto';
import type { KundenSkontoSteuerung } from './useKundenSkonto';

/** Skonto neben dem Zahlungsziel: je Kunde wählbar, für alle gleich gesperrt, ausgeschaltet unsichtbar. */
export function KundenSkontoFelder({ skonto }: { skonto: KundenSkontoSteuerung }) {
    const { vorgabe, regel } = skonto;
    const istAdmin = useOptionalAuth()?.isAdmin ?? false;
    if (!vorgabe || vorgabe.modus === 'AUS') return null;
    const standard = skontoText(skontoFuerKunden(vorgabe, {}));
    return (
        <div className="min-w-0">
            {/* Feste Höhe wie die Beschriftung daneben, der Info-Knopf soll das Feld nicht nach unten schieben. */}
            <div className="mb-1.5 flex h-5 items-center gap-1">
                <span className="text-sm font-medium text-slate-700">Skonto</span>
                <HintergrundInfo
                    titel="Skonto"
                    hintergrund="Der Wert kommt in neue Angebote für diesen Kunden und von dort in Auftragsbestätigung und Rechnung. Bei Rechnungen ohne Angebot gilt er direkt."
                    wirkung="Bestehende Dokumente ändern sich nicht. Auf dem einzelnen Dokument kannst du davon abweichen."
                />
            </div>
            {vorgabe.modus === 'FUER_ALLE' ? (
                <div className="space-y-1 text-sm">
                    <p className="flex items-center gap-1.5 font-medium text-slate-900">
                        <Lock aria-hidden="true" className="h-4 w-4 shrink-0 text-slate-500" />{standard}
                    </p>
                    <p className="text-slate-600">Für alle Kunden gleich festgelegt. Ändern kann das nur ein Admin in den Einstellungen.</p>
                    {istAdmin && (
                        // Neuer Tab, damit die Eingaben im Formular stehen bleiben.
                        <Link to={SKONTO_EINSTELLUNG_PFAD} target="_blank" className="inline-flex items-center gap-1 rounded font-medium text-rose-700 hover:underline focus:outline-none focus-visible:ring-2 focus-visible:ring-rose-500">
                            Skonto in den Einstellungen<ExternalLink aria-hidden="true" className="h-3.5 w-3.5" />
                        </Link>
                    )}
                </div>
            ) : (
                <div className="space-y-2">
                    <Select
                        aria-label="Skonto"
                        value={regel}
                        onChange={wert => skonto.setRegel(wert as SkontoRegel)}
                        options={[
                            { value: 'STANDARD', label: `Wie in den Einstellungen (${standard})` },
                            { value: 'EIGENES', label: 'Eigenes Skonto' },
                            { value: 'KEIN', label: 'Kein Skonto' },
                        ]}
                    />
                    {regel === 'EIGENES' && <SkontoFelder entwurf={skonto.entwurf} onChange={skonto.setEntwurf} zeigeFehlende={skonto.fehlerZeigen} />}
                </div>
            )}
        </div>
    );
}
