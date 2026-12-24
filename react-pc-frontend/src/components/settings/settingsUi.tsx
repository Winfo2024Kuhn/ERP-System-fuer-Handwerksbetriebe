import React, { useState } from 'react';
import { CheckCircle, Eye, EyeOff, Loader2, XCircle } from 'lucide-react';
import { Input } from '../ui/input';
import { Label } from '../ui/label';
import { cn } from '../../lib/utils';
import type { TestResult } from './settingsApi';

/** Kleine Bausteine der Einstellungs-Bereiche. Karte und Fußzeile kommen aus `components/themen`. */

interface PasswordFieldProps {
    id: string;
    label: string;
    value: string;
    onChange: (value: string) => void;
    /** Backend meldet, dass schon ein Passwort hinterlegt ist. */
    isSet?: boolean;
    placeholder?: string;
    /** Platzhalter, solange schon ein Passwort gespeichert ist. */
    isSetPlaceholder?: string;
    /** Gesperrt, z. B. weil der Server den Schlüssel gerade nicht speichern kann. */
    disabled?: boolean;
    /** Id eines Erklärtextes, den Screenreader zum Feld vorlesen. */
    beschreibungId?: string;
    /** Optionaler Info-Knopf (`InfoButton`) direkt neben der Beschriftung. */
    info?: React.ReactNode;
    className?: string;
}

/**
 * Passwortfeld mit Auge zum Aufdecken.
 *
 * <p>Ist bereits ein Passwort gespeichert, steht ein „✓ gesetzt" am Label und
 * der Platzhalter sagt „(leer lassen = unverändert)". Das Passwort selbst
 * kommt nie vom Server zurück — leer lassen heißt daher immer „so lassen",
 * nicht „löschen".</p>
 */
export function PasswordField({
    id,
    label,
    value,
    onChange,
    isSet = false,
    placeholder,
    isSetPlaceholder = '(leer lassen = unverändert)',
    disabled = false,
    beschreibungId,
    info,
    className,
}: PasswordFieldProps) {
    const [visible, setVisible] = useState(false);
    const beschriftung = (
        <Label htmlFor={id} className={info ? 'mb-0' : undefined}>
            {label}
            {isSet && !value && (
                <span className="ml-2 text-xs text-emerald-600 font-normal">✓ gesetzt</span>
            )}
        </Label>
    );
    return (
        <div className={className}>
            {/* Der Info-Knopf steht neben, nicht im Label – sonst hieße das Feld „… Mehr zu: …“. */}
            {info ? <div className="mb-1.5 flex items-center gap-1">{beschriftung}{info}</div> : beschriftung}
            {/* Auge NEBEN statt über dem Eingabefeld (gemeinsamer Rahmen): so verdeckt der
                Knopf nie Text und überlappt das Feld nicht – auch nicht in Dialogen. */}
            <div className={cn(
                'flex items-center rounded border border-slate-200 focus-within:ring-2 focus-within:ring-rose-500',
                disabled ? 'bg-slate-50' : 'bg-white',
            )}>
                <Input
                    id={id}
                    disabled={disabled}
                    aria-describedby={beschreibungId}
                    type={visible ? 'text' : 'password'}
                    value={value}
                    onChange={(e) => onChange(e.target.value)}
                    placeholder={isSet ? isSetPlaceholder : placeholder}
                    autoComplete="new-password"
                    className="min-w-0 flex-1 border-0 bg-transparent focus:ring-0 disabled:cursor-not-allowed disabled:text-slate-400"
                />
                <button
                    type="button"
                    disabled={disabled}
                    aria-label={visible ? 'Passwort verbergen' : 'Passwort anzeigen'}
                    className="mr-1 shrink-0 rounded p-1 text-slate-400 hover:text-slate-600 focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-rose-500 disabled:cursor-not-allowed disabled:hover:text-slate-400"
                    onClick={() => setVisible((prev) => !prev)}
                >
                    {visible ? <EyeOff className="w-4 h-4" /> : <Eye className="w-4 h-4" />}
                </button>
            </div>
        </div>
    );
}

/**
 * Grüner/roter Kasten mit dem Ergebnis eines Verbindungstests.
 *
 * <p>`role="status"` + `aria-live` sorgen dafür, dass Screenreader das
 * Ergebnis vorlesen — sonst bliebe der Test für sie stumm. Das Icon steht
 * zusätzlich zur Farbe, damit die Aussage nicht allein an Rot/Grün hängt.</p>
 */
export function TestResultBanner({ result, className }: { result: TestResult | null; className?: string }) {
    if (!result) return null;
    return (
        <div
            role="status"
            aria-live="polite"
            className={cn(
                'p-3 rounded-lg flex items-start gap-2 text-sm',
                result.success ? 'bg-emerald-50 text-emerald-800' : 'bg-red-50 text-red-800',
                className
            )}
        >
            {result.success ? (
                <CheckCircle className="w-4 h-4 mt-0.5 flex-shrink-0" />
            ) : (
                <XCircle className="w-4 h-4 mt-0.5 flex-shrink-0" />
            )}
            {result.message}
        </div>
    );
}

/** Ladezustand eines Bereichs, während seine Einstellungen geholt werden. */
export function SectionLoading() {
    return (
        <div className="flex items-center gap-2 text-slate-500 py-8">
            <Loader2 className="w-4 h-4 animate-spin" />
            Lade Einstellungen ...
        </div>
    );
}
