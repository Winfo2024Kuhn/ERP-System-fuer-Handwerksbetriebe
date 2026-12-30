import type { ReactNode } from 'react';

/** Ein Feld in den Eigenschaften: Beschriftung, optional ein Info-Knopf, darunter die Eingabe. */
export function Gruppe({ titel, htmlFor, info, children }: { titel: string; htmlFor?: string; info?: ReactNode; children: ReactNode }) {
  return (
    <div className="space-y-1.5">
      <div className="flex min-h-5 items-center gap-1.5">
        {htmlFor
          ? <label htmlFor={htmlFor} className="text-sm font-medium text-slate-700">{titel}</label>
          : <span className="text-sm font-medium text-slate-700">{titel}</span>}
        {info}
      </div>
      {children}
    </div>
  );
}
