import React from 'react';
import { BadgePercent, Cake, CreditCard, FileCheck, Landmark, Mail, MapPin, Phone, Smartphone, User } from 'lucide-react';
import type { LucideIcon } from 'lucide-react';
import GoogleMapsEmbed from '../../components/GoogleMapsEmbed';
import { alsKundenArt } from '../../lib/kundenSteuerAngaben';
import type { KundeDetail } from '../../types';
import { WeitereRufnummern } from '../telefon/WeitereRufnummern';
import { skontoFuerKunden, skontoText } from '../../lib/skonto';
import { geburtstagAnzeige } from './kundenGeburtstag';
import { useSkontoVorgabe } from '../../hooks/useSkontoVorgabe';

/** Eine Zeile der Kontaktdaten. min-w-0 + break-words: lange Werte brechen um, statt die Spalte aufzuschieben. */
const KontaktZeile: React.FC<{ symbol: LucideIcon; beschriftung: string; children: React.ReactNode }> = ({ symbol: Symbol, beschriftung, children }) => (
    <div className="p-3 bg-slate-50 rounded-lg flex items-center gap-3">
        <div className="p-2 bg-white rounded-md shadow-sm text-slate-400 shrink-0">
            <Symbol className="w-4 h-4" />
        </div>
        <div className="min-w-0 flex-1">
            <p className="text-xs text-slate-500">{beschriftung}</p>
            {children}
        </div>
    </div>
);

const WERT = 'font-medium text-slate-900 break-words';

/** Wert oder ruhiger Hinweis, dass er fehlt. */
const WertOderLeer: React.FC<{ wert?: string | null }> = ({ wert }) => (
    wert ? <p className={`${WERT} tabular-nums`}>{wert}</p> : <p className="text-sm text-rose-700">Nicht eingetragen</p>
);

interface KundenKontaktSpalteProps {
    kunde: KundeDetail;
    /** Gesperrte Kunden zeigen keine gemerkten Rufnummern. */
    gesperrt: boolean;
    darfTelefon: boolean;
}

/** Rechte Spalte der Kundenakte: Kontaktdaten und Standort. */
export const KundenKontaktSpalte: React.FC<KundenKontaktSpalteProps> = ({ kunde, gesperrt, darfTelefon }) => {
    const geburtstag = geburtstagAnzeige(kunde.geburtstag);
    const art = alsKundenArt(kunde.kundenart);
    const skontoVorgabe = useSkontoVorgabe();
    return (
        <>
            <h2 className="text-lg font-semibold text-slate-900 mb-4 flex items-center gap-2">
                <Phone className="w-5 h-5 text-rose-500" />
                Kontaktdaten
            </h2>
            <div className="space-y-4">
                {kunde.ansprechspartner && (
                    <KontaktZeile symbol={User} beschriftung="Ansprechpartner">
                        <p className={WERT}>{kunde.ansprechspartner}</p>
                    </KontaktZeile>
                )}
                {geburtstag && (
                    <KontaktZeile symbol={Cake} beschriftung="Geburtstag">
                        <p className={WERT}>{geburtstag}</p>
                    </KontaktZeile>
                )}
                <KontaktZeile symbol={Phone} beschriftung="Telefon">
                    <p className={WERT}>{kunde.telefon || '-'}</p>
                </KontaktZeile>
                <KontaktZeile symbol={Smartphone} beschriftung="Mobiltelefon">
                    <p className={WERT}>{kunde.mobiltelefon || '-'}</p>
                </KontaktZeile>
                {/* Beim Zuordnen von Anrufen gemerkte Nummern (erscheint nur, wenn es welche gibt). */}
                {!gesperrt && <WeitereRufnummern typ="KUNDE" kontaktId={kunde.id} darfLoeschen={darfTelefon} />}
                <KontaktZeile symbol={Mail} beschriftung="E-Mail">
                    <div className="flex flex-col">
                        {kunde.kundenEmails && kunde.kundenEmails.length > 0 ? (
                            kunde.kundenEmails.map(email => (
                                // Umbrechen statt kürzen: eine Adresse ist keine Überschrift.
                                <a key={email} href={`mailto:${email}`} className="font-medium text-rose-600 hover:underline break-words block">{email}</a>
                            ))
                        ) : (
                            <span className="text-slate-400">-</span>
                        )}
                    </div>
                </KontaktZeile>
                {art === 'OEFFENTLICH' && (
                    <KontaktZeile symbol={Landmark} beschriftung="Leitweg-ID">
                        <WertOderLeer wert={kunde.leitwegId} />
                    </KontaktZeile>
                )}
                {/* Bei Behörden ist die USt-IdNr. Nebensache: nur zeigen, wenn eingetragen. */}
                {(art === 'FIRMA' || (art === 'OEFFENTLICH' && kunde.ustIdNr)) && (
                    <KontaktZeile symbol={FileCheck} beschriftung="USt-IdNr.">
                        <WertOderLeer wert={kunde.ustIdNr} />
                    </KontaktZeile>
                )}
                <KontaktZeile symbol={CreditCard} beschriftung="Zahlungsziel">
                    <p className={WERT}>{kunde.zahlungsziel ?? 8} Tage</p>
                </KontaktZeile>
                {skontoVorgabe && skontoVorgabe.modus !== 'AUS' && (
                    <KontaktZeile symbol={BadgePercent} beschriftung="Skonto">
                        <p className={WERT}>{skontoText(skontoFuerKunden(skontoVorgabe, kunde))}</p>
                    </KontaktZeile>
                )}
            </div>

            <div className="mt-8 pt-6 border-t border-slate-100 flex-1 flex flex-col min-h-0">
                <h3 className="text-sm font-medium text-slate-900 mb-3 flex items-center gap-2 shrink-0">
                    <MapPin className="w-4 h-4 text-slate-400" /> Standort
                </h3>
                <div className="flex-1 min-h-[200px] rounded-lg overflow-hidden border border-slate-200">
                    <GoogleMapsEmbed strasse={kunde.strasse} plz={kunde.plz} ort={kunde.ort} className="w-full h-full" />
                </div>
            </div>
        </>
    );
};
