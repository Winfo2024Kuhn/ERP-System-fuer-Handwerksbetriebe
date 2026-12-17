import React from 'react';
import { AlertCircle, Lock, Mail, Phone, User } from 'lucide-react';
import type { LucideIcon } from 'lucide-react';
import { Card } from '../../components/ui/card';
import { alsKundenArt, fehlenSteuerAngaben } from '../../lib/kundenSteuerAngaben';
import type { KundeDetail } from '../../types';
import { KundenArtSchild } from './KundenArtSchild';

const SCHILD = 'inline-flex items-center px-2 py-0.5 rounded-full text-[10px] font-semibold uppercase tracking-wider';

/** Zeile mit Symbol; Text in eigenem <span> mit min-w-0, sonst bricht ein langer Wert nicht um. */
const KartenZeile: React.FC<{ symbol: LucideIcon; children: React.ReactNode }> = ({ symbol: Symbol, children }) => (
    <p className="flex items-center gap-2">
        <Symbol className="w-4 h-4 text-rose-400 shrink-0" />
        <span className="min-w-0 break-words">{children}</span>
    </p>
);

/** Kunde in der Kundenübersicht; Klick öffnet die Akte. */
export const KundenKarte: React.FC<{ kunde: KundeDetail; onSelect: () => void }> = ({ kunde, onSelect }) => {
    const ortText = [kunde.plz, kunde.ort].filter(Boolean).join(' ');
    const art = alsKundenArt(kunde.kundenart);
    return (
        <Card className="p-4 cursor-pointer hover:border-rose-200 hover:shadow-md transition-colors bg-white h-full flex flex-col" onClick={onSelect}>
            <div className="gap-3 flex-1 flex flex-col">
                <div>
                    <div className="flex items-center justify-between">
                        <p className="text-xs uppercase text-slate-500 tracking-wide">{kunde.kundennummer || 'ohne Nr.'}</p>
                        {kunde.gesperrt ? (
                            <span className={`${SCHILD} gap-1 bg-slate-100 text-slate-700 border border-slate-300`}>
                                <Lock className="w-3 h-3" aria-hidden="true" /> Gesperrt
                            </span>
                        ) : (
                            <span className={`${SCHILD} ${kunde.hatProjekte
                                ? 'bg-emerald-50 text-emerald-700 border border-emerald-200'
                                : 'bg-amber-50 text-amber-700 border border-amber-200'}`}>
                                {kunde.hatProjekte ? 'Kunde' : 'Anfrager'}
                            </span>
                        )}
                    </div>
                    {/* Langer Name bricht auf zwei Zeilen um; title trägt den vollen Namen. */}
                    <h3 className="font-semibold text-slate-900 line-clamp-2" title={kunde.name || '-'} data-kuerzung-erlaubt>{kunde.name || '-'}</h3>
                    {ortText && <p className="text-sm text-slate-500 break-words">{ortText}</p>}
                    <div className="mt-1.5 flex flex-wrap items-center gap-x-3 gap-y-1">
                        <KundenArtSchild art={art} />
                        {fehlenSteuerAngaben(kunde) && (
                            <span className="inline-flex items-center gap-1 text-xs text-rose-700">
                                <AlertCircle className="w-3.5 h-3.5" aria-hidden="true" />
                                {art === 'FIRMA' ? 'USt-IdNr. fehlt' : 'Leitweg-ID fehlt'}
                            </span>
                        )}
                    </div>
                </div>
                <div className="text-sm text-slate-600 space-y-1 mt-auto">
                    {kunde.ansprechspartner && <KartenZeile symbol={User}>{kunde.ansprechspartner}</KartenZeile>}
                    {kunde.telefon && <KartenZeile symbol={Phone}>{kunde.telefon}</KartenZeile>}
                    {kunde.kundenEmails?.[0] && <KartenZeile symbol={Mail}>{kunde.kundenEmails[0]}</KartenZeile>}
                </div>
            </div>
        </Card>
    );
};
