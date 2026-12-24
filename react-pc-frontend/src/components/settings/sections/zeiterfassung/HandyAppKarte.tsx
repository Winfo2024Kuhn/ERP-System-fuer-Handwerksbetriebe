import { CheckCircle, Copy, ExternalLink, Smartphone, UserCog } from 'lucide-react';
import { useEffect, useState } from 'react';
import { ThemenKarte } from '../../../themen/ThemenKarte';
import { Button } from '../../../ui/button';
import { useToast } from '../../../ui/toast';

/** Link zur Handy-App und wo die persönlichen QR-Codes der Mitarbeiter stehen. Speichert nichts. */
export function HandyAppKarte() {
    const toast = useToast();
    const [kopiert, setKopiert] = useState(false);
    const adresse = `${window.location.origin}/zeiterfassung`;

    useEffect(() => {
        if (!kopiert) return;
        const timer = window.setTimeout(() => setKopiert(false), 2000);
        return () => window.clearTimeout(timer);
    }, [kopiert]);

    const kopiere = () => {
        navigator.clipboard.writeText(adresse)
            .then(() => setKopiert(true))
            .catch(() => toast.error('Die Adresse konnte nicht kopiert werden. Bitte von Hand markieren und kopieren.'));
    };

    return (
        <ThemenKarte
            icon={<Smartphone aria-hidden="true" className="h-5 w-5 text-rose-600" />}
            titel="Handy-App: Link und QR-Codes"
            satz="Die Zeiterfassung ist eine Web-App (PWA), die Mitarbeiter auf ihrem Handy öffnen. Jeder bekommt einen eigenen QR-Code."
        >
            <div className="grid gap-6 xl:grid-cols-2">
                <section aria-label="Adresse der Zeiterfassung">
                    <h4 className="text-sm font-semibold text-slate-900">Aktuelle Zeiterfassungs-URL</h4>
                    <div className="mt-2 flex items-center gap-2">
                        <code className="min-w-0 flex-1 rounded border border-slate-200 bg-slate-100 px-3 py-2 font-mono text-sm text-slate-700 [overflow-wrap:anywhere]">{adresse}</code>
                        <Button variant="outline" size="sm" aria-label="Adresse kopieren" title="Adresse kopieren" onClick={kopiere}>
                            {kopiert ? <CheckCircle className="h-4 w-4 text-emerald-600" /> : <Copy className="h-4 w-4" />}
                        </Button>
                        <Button variant="outline" size="sm" aria-label="Zeiterfassung in neuem Tab öffnen" title="Zeiterfassung in neuem Tab öffnen"
                            onClick={() => window.open(adresse, '_blank')}>
                            <ExternalLink className="h-4 w-4" />
                        </Button>
                    </div>
                    <p role="status" className="mt-1 min-h-5 text-sm text-emerald-700">{kopiert && 'Adresse kopiert.'}</p>
                </section>
                <section aria-label="QR-Codes für Mitarbeiter">
                    <h4 className="text-sm font-semibold text-slate-900">QR-Codes für Mitarbeiter</h4>
                    <ul className="mt-2 list-disc space-y-1 pl-5 text-sm text-slate-700">
                        <li>
                            Jeder Mitarbeiter meldet sich mit einem persönlichen Code an. Den QR-Code findest du unter{' '}
                            <strong>Mitarbeiter</strong> → Mitarbeiter öffnen → Knopf „QR-Code“ oben rechts.
                        </li>
                        <li>Hat ein Mitarbeiter noch keinen Code, steht dort „Code erstellen“.</li>
                        <li>Ist ein Handy verloren, im selben Dialog „Neuen Code erstellen“: Der alte Code gilt dann sofort nicht mehr.</li>
                    </ul>
                    <Button variant="outline" size="sm" className="mt-3" onClick={() => { window.location.href = '/mitarbeiter'; }}>
                        <UserCog aria-hidden="true" className="h-4 w-4" />
                        Zum Mitarbeiter-Editor
                    </Button>
                </section>
            </div>
        </ThemenKarte>
    );
}
