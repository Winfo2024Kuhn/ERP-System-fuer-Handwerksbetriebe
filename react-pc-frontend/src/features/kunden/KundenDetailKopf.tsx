import React from 'react';
import { ArrowLeft, Edit2, MapPin, User } from 'lucide-react';
import { Button } from '../../components/ui/button';
import { Card } from '../../components/ui/card';
import { formatEur } from '../../lib/dezimalZahl';
import { alsKundenArt } from '../../lib/kundenSteuerAngaben';
import type { KundeDetail } from '../../types';
import { KundeGesperrtBand, KundeLoeschenKnopf } from './KundeDatenschutz';
import { KundenArtSchild } from './KundenArtSchild';

interface KundenDetailKopfProps {
    kunde: KundeDetail;
    onBack: () => void;
    onEdit: () => void;
    istAdmin: boolean;
    onGeloescht: () => void;
    onGesperrt: (kunde: KundeDetail) => void;
}

/**
 * Kopf der Kundenakte: Name, Nummer, Ansprechpartner, Adresse, Kennzahlen, Bearbeiten/Löschen.
 * Titelblock, Kennzahlen und Knöpfe brechen unabhängig um: reicht der Platz nicht, rutschen
 * zuerst die Kennzahlen unter den Titel, nie die Knöpfe aus der Karte (Layout-Spec 14 Zoll).
 */
export const KundenDetailKopf: React.FC<KundenDetailKopfProps> = ({ kunde, onBack, onEdit, istAdmin, onGeloescht, onGesperrt }) => {
    const gesperrt = kunde.gesperrt === true;
    const initials = kunde.name.slice(0, 2).toUpperCase();
    return (
        <Card className="p-6">
            {gesperrt && <KundeGesperrtBand kunde={kunde} onAnonymisiert={onGesperrt} />}
            <div className="flex flex-wrap items-start gap-4">
                <div className="flex items-start gap-4 flex-1 min-w-[18rem]">
                    <Button variant="ghost" size="sm" onClick={onBack} className="-ml-2 h-auto py-1 self-start">
                        <ArrowLeft className="w-5 h-5" />
                    </Button>
                    <div className="w-16 h-16 rounded-full bg-rose-100 text-rose-600 flex items-center justify-center text-xl font-bold shrink-0">
                        {initials}
                    </div>
                    <div className="min-w-0">
                        {/* min-w-0 an der <h1> selbst: sonst schiebt ein einziges langes Wort die Zeile auf. */}
                        <div className="flex items-center gap-3 flex-wrap">
                            <h1 className="text-2xl font-bold text-slate-900 break-words min-w-0">{kunde.name}</h1>
                            <span className="px-2.5 py-0.5 rounded-full bg-slate-100 text-slate-600 text-xs font-medium border border-slate-200">
                                {kunde.kundennummer}
                            </span>
                            <KundenArtSchild art={alsKundenArt(kunde.kundenart)} />
                        </div>
                        <div className="mt-1 text-slate-500 space-y-0.5">
                            {kunde.ansprechspartner && <p className="flex items-center gap-2"><User className="w-4 h-4 shrink-0" /> <span className="min-w-0 break-words">{kunde.ansprechspartner}</span></p>}
                            <p className="flex items-center gap-2"><MapPin className="w-4 h-4 shrink-0" /> <span className="min-w-0 break-words">{kunde.strasse}, {kunde.plz} {kunde.ort}</span></p>
                        </div>
                    </div>
                </div>

                {/* shrink-0 + min-w je Kasten hält „Gesamtumsatz“/„Gewinn“ lesbar; die Reihe bricht um statt sich zu quetschen. */}
                <div className="flex flex-wrap gap-4 shrink-0">
                    <div className="bg-slate-50 p-3 rounded-xl border border-slate-100 min-w-[7rem]">
                        <p className="text-xs text-slate-500 uppercase tracking-wide">Gesamtumsatz</p>
                        <p className="text-lg font-semibold text-slate-900">{formatEur(kunde.statistik?.gesamtUmsatz ?? 0)}</p>
                    </div>
                    <div className="bg-emerald-50 p-3 rounded-xl border border-emerald-100 min-w-[7rem]">
                        <p className="text-xs text-emerald-600 uppercase tracking-wide">Gewinn</p>
                        <p className="text-lg font-semibold text-emerald-900">{formatEur(kunde.statistik?.gesamtGewinn ?? 0)}</p>
                    </div>
                </div>

                {/* ml-auto: beim Umbruch bleibt der Knopfblock rechts. */}
                {!gesperrt && (
                    <div className="flex flex-wrap items-start shrink-0 ml-auto gap-2">
                        <Button variant="outline" onClick={onEdit}>
                            <Edit2 className="w-4 h-4 mr-2" /> Bearbeiten
                        </Button>
                        {istAdmin && (
                            <KundeLoeschenKnopf kunde={kunde} onGeloescht={onGeloescht} onGesperrt={onGesperrt} />
                        )}
                    </div>
                )}
            </div>
        </Card>
    );
};
