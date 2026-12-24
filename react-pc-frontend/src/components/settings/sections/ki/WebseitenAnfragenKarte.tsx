import { useState } from 'react';
import { MessageSquareWarning } from 'lucide-react';
import { apiJson, fehlerText } from '../../../../lib/apiFehler';
import { useToast } from '../../../ui/toast';
import { EinstellungsKarte } from '../../EinstellungsKarte';
import type { Einstellung } from '../../useEinstellung';
import { WebseitenAnfragenInfo } from './kiInfos';
import { SPAMFILTER_PFAD, type SpamfilterStand } from './spamfilterApi';

/**
 * Spam-Filter für Anfragen über das Webseiten-Formular.
 *
 * <p>Er arbeitet ebenfalls mit einem Sprachmodell, hängt aber nicht an den
 * KI-Anbietern: Standardmäßig fragt er ein lokales Modell auf dem eigenen
 * Server (Ollama), wahlweise einen eingestellten externen Dienst
 * (`anfrage.funnel.spamfilter.provider`). Ist kein Modell eingerichtet oder
 * erreichbar, lässt er jede Anfrage durch (siehe AnfrageFunnelSpamFilterService).</p>
 *
 * <p>Der Haken speichert sofort. Schlägt das fehl, springt er zurück.</p>
 */
export function WebseitenAnfragenKarte({ einstellung }: { einstellung: Einstellung<SpamfilterStand> }) {
    const toast = useToast();
    const [unterwegs, setUnterwegs] = useState<boolean | null>(null);
    const aktiv = unterwegs ?? einstellung.wert?.aktiv ?? true;

    const umschalten = async (neu: boolean) => {
        setUnterwegs(neu);
        try {
            await apiJson<unknown>(SPAMFILTER_PFAD, {
                method: 'PUT', headers: { 'Content-Type': 'application/json' }, body: JSON.stringify({ aktiv: neu }),
            }, 'Speichern fehlgeschlagen.');
            einstellung.setWert({ aktiv: neu });
            toast.success(neu ? 'KI-Filter für Webseiten-Anfragen aktiviert.' : 'KI-Filter für Webseiten-Anfragen deaktiviert.');
        } catch (e) {
            toast.error(fehlerText(e, 'Speichern fehlgeschlagen.'));
        } finally {
            setUnterwegs(null);
        }
    };

    return (
        <EinstellungsKarte
            icon={<MessageSquareWarning aria-hidden="true" className="h-5 w-5 text-rose-600" />}
            titel="Anfragen von der Webseite"
            info={<WebseitenAnfragenInfo />}
            satz="Ein Sprachmodell auf dem eigenen Server prüft neue Anfragen aus dem Webseiten-Formular auf Spaß-Eingaben. Einen KI-Schlüssel braucht es dafür nicht."
            stand={einstellung}
        >
            <label className="flex cursor-pointer select-none items-start gap-3">
                <input type="checkbox" checked={aktiv} disabled={unterwegs !== null} onChange={(e) => void umschalten(e.target.checked)}
                    className="mt-1 h-4 w-4 accent-rose-600 focus:ring-2 focus:ring-rose-500" />
                <span>
                    <span className="block text-sm font-medium text-slate-900">Spaß-Anfragen automatisch prüfen</span>
                    <span className="block text-xs text-slate-500">
                        Achtet z. B. auf „asdf“, „leck mich“, Test-Eingaben oder unsinnige E-Mail-Adressen. Abgewiesen oder in der
                        Anfragenliste markiert wird dabei noch nichts. Wird sofort gespeichert.
                    </span>
                </span>
            </label>
        </EinstellungsKarte>
    );
}
