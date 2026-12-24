import type { LucideIcon } from 'lucide-react';
import { DecimalInput } from '../../../components/ui/decimal-input';

// Bausteine des Mahnverfahren-Zeitstrahls (nur auf der Firma-Seite verwendet). Der Umbruch
// kommt erst ab `xl`: Neben dem Inhaltsverzeichnis ist die Karte schmaler als das Fenster.

/** Eine Station auf dem Zeitstrahl: Kreis-Marker mit Icon, Label daneben (mobil) bzw. darunter (Desktop). */
export function ZeitstrahlStation({ icon: Icon, label }: { icon: LucideIcon; label: string }) {
    return (
        <div className="flex shrink-0 items-center gap-3 xl:w-32 xl:flex-col xl:gap-2">
            <div className="flex h-10 w-10 shrink-0 items-center justify-center rounded-full border-2 border-rose-300 bg-rose-50 text-rose-600">
                <Icon className="h-5 w-5" />
            </div>
            <span className="text-sm font-medium text-slate-700 xl:text-center">{label}</span>
        </div>
    );
}

/** Verbindung zwischen zwei Stationen mit Tage-Eingabefeld: mobil vertikal, ab xl horizontal. */
export function ZeitstrahlAbstand({ value, onChange, beschriftung }: { value: string; onChange: (tage: string) => void; beschriftung: string }) {
    return (
        <div className="flex xl:flex-1 xl:flex-col">
            {/* Verbindungslinie: mobil senkrecht unter dem Kreis, ab xl waagerecht auf Kreis-Mitte */}
            <div className="flex w-10 shrink-0 justify-center self-stretch xl:h-5 xl:w-full xl:items-end xl:self-auto">
                <div className="min-h-[3.5rem] w-px bg-rose-200 xl:h-px xl:min-h-0 xl:w-full" />
            </div>
            <div className="flex items-center gap-2 py-3 xl:mt-2 xl:flex-col xl:gap-1 xl:px-2 xl:py-0">
                <DecimalInput
                    aria-label={beschriftung}
                    required integer
                    min={1}
                    value={value}
                    onChange={onChange}
                    className="w-20 text-center"
                />
                <span className="text-xs text-slate-500 xl:text-center">{beschriftung}</span>
            </div>
        </div>
    );
}
