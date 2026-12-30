import { AlertTriangle, Bell, Ruler } from 'lucide-react';
import { Button } from '../../../components/ui/button';

interface HinweisStreifenProps {
  aenderungen: string | null;
  lesbarkeit: string | null;
  onZeigen: () => void;
}

/** Schmaler Streifen über der Zeichenfläche: was sich im Betrieb geändert hat und ob die Schrift zu klein wird. */
export function HinweisStreifen({ aenderungen, lesbarkeit, onZeigen }: HinweisStreifenProps) {
  if (!aenderungen && !lesbarkeit) return null;
  return (
    <div className="flex shrink-0 flex-wrap items-center gap-x-6 gap-y-1 border-b border-amber-200 bg-amber-50 px-4 py-1.5 text-sm text-amber-900">
      {aenderungen && (
        <p role="status" className="flex items-center gap-2">
          <Bell className="h-4 w-4 shrink-0 text-amber-600" aria-hidden="true" />{aenderungen}. Speichern bestätigt das.
          <Button variant="ghost" size="sm" className="py-0.5 text-amber-900 underline underline-offset-2 hover:bg-amber-100" onClick={onZeigen}>Zeigen</Button>
        </p>
      )}
      {lesbarkeit && (
        <p role="status" className="flex min-h-7 items-center gap-2">
          {aenderungen ? <Ruler className="h-4 w-4 shrink-0 text-amber-600" aria-hidden="true" /> : <AlertTriangle className="h-4 w-4 shrink-0 text-amber-600" aria-hidden="true" />}{lesbarkeit}
        </p>
      )}
    </div>
  );
}
