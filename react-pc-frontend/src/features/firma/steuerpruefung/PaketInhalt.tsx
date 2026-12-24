import type { ReactNode } from 'react';

const DATEIEN: { name: string; inhalt: ReactNode }[] = [
    { name: 'dokumente.csv', inhalt: 'alle Ausgangsdokumente im Zeitraum (Rechnungen, Angebote, Storno usw.) mit Beträgen und Status.' },
    { name: 'audit.csv', inhalt: 'kompletter Audit-Trail mit Hash-Kette (chain_index, previous_hash, entry_hash). Jede Zeile lässt sich per SHA-256 prüfen.' },
    { name: 'nummern_protokoll.csv', inhalt: 'alle Änderungen an den Nummern für Belege, auch von außerhalb des Zeitraums. Dazu die Regel, die beim Export gilt.' },
    { name: 'INFO.txt', inhalt: 'Anleitung für den Prüfer: was enthalten ist, wie die Kette geprüft wird und der Stand beim Export.' },
    { name: 'manifest.sha256', inhalt: 'SHA-256 jeder Datei. Zeigt, dass das ZIP unterwegs nicht verändert wurde.' },
];

/** „Was ist im Prüfpaket enthalten?“: die Dateien im ZIP mit je einem Satz. */
export function PaketInhalt() {
    return (
        <section aria-labelledby="pruefpaket-inhalt">
            <h4 id="pruefpaket-inhalt" className="mb-3 text-sm font-semibold text-slate-900">Was ist enthalten?</h4>
            <ul className="divide-y divide-slate-100 rounded-lg border border-slate-200 text-sm">
                {DATEIEN.map(({ name, inhalt }) => (
                    <li key={name} className="px-4 py-2 text-slate-600">
                        <span className="font-medium text-slate-900">{name}</span>: {inhalt}
                    </li>
                ))}
            </ul>
        </section>
    );
}
