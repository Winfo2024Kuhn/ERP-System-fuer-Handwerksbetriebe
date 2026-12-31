import { Lock } from 'lucide-react';
import { Card } from './card';

/** Fehlendes Recht (403): sagt, wer helfen kann. Sieht bewusst anders aus als ein Ladefehler. */
export function KeinRechtKarte({ wofuer }: { wofuer: string }) {
    return (
        <Card className="border-amber-200 bg-amber-50 p-12 text-center">
            <Lock className="mx-auto mb-3 h-10 w-10 text-amber-700" aria-hidden="true" />
            <p className="font-medium text-amber-950">Keine Berechtigung für {wofuer}</p>
            <p className="mx-auto mt-2 max-w-md text-sm text-amber-900">
                Ein Administrator kann deine Abteilung unter <strong>Einstellungen, Abteilungen &amp; Rechte</strong> dafür freischalten.
                Prüf auch, ob dein Login mit einem Mitarbeiter verknüpft ist (gleiche E-Mail).
            </p>
        </Card>
    );
}
