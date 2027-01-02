import { useEffect, useId, useRef } from 'react';
import { DatePicker } from '../../../../components/ui/datepicker';
import { DecimalInput } from '../../../../components/ui/decimal-input';
import { Input } from '../../../../components/ui/input';
import { Select } from '../../../../components/ui/select-custom';
import { cn } from '../../../../lib/utils';
import { ZAHLUNGSARTEN } from '../../../../lib/zahlungsart';
import { BezahltHaken } from '../../BezahltHaken';
import { AngabenFeld } from './AngabenFeld';
import { fehlendeAngaben, zeigtLiefertermin, zeigtMwstSatz, type DokumentFormular, type FeldFehler, type WichtigesFeld } from './dokumentFormular';
import { datumWort, DOKUMENT_TYPEN, nummerWort } from './dokumentWoerter';

const BEZAHLT_INFO = {
    hintergrund: 'Steht auf der Rechnung, dass sie bezahlt ist oder abgebucht wird, ist der Haken schon gesetzt.',
    wirkung: 'Mit Haken steht die Rechnung nicht in den offenen Posten und wird nicht überwiesen. Ohne Haken gilt sie als offen.',
};

interface Props {
    f: DokumentFormular;
    setze: (werte: Partial<DokumentFormular>) => void;
    fehler: FeldFehler;
    /** Die Datei wurde gelesen: Leere wichtige Felder fallen dann auf. */
    gelesen: boolean;
    /** Zu einer Bestellung ist es immer eine Rechnung, die Art steht dann fest. */
    festeArt: boolean;
    /** Auf der Rechnung steht eine andere Bestellnummer. */
    andereBestellnummer: string | null;
    gesperrt: boolean;
}

/** Die Angaben eines Dokuments, von oben nach unten in der Reihenfolge, in der man sie auf dem Papier findet. */
export function DokumentAngaben({ f, setze, fehler, gelesen, festeArt, andereBestellnummer, gesperrt }: Props) {
    const praefix = useId();
    const id = (feld: keyof DokumentFormular) => `${praefix}-${feld}`;
    const mitMwst = zeigtMwstSatz(f.dokumentTyp);
    const fehlend = gelesen ? fehlendeAngaben(f) : [];
    const fehlt = (feld: WichtigesFeld) => fehlend.includes(feld);
    const hinweisId = (feld: WichtigesFeld) => fehlt(feld) ? `${id(feld)}-hinweis` : undefined;
    // Neue Angaben bekommen den Fokus: Tab führt ins erste Feld, Vorleseprogramme lesen weiter.
    const flaeche = useRef<HTMLDivElement>(null);
    useEffect(() => { flaeche.current?.focus({ preventScroll: true }); }, []);
    const zahlungsarten = [{ value: '', label: 'Keine Angabe' }, ...ZAHLUNGSARTEN];
    if (!zahlungsarten.some((art) => art.value === f.zahlungsart)) zahlungsarten.push({ value: f.zahlungsart, label: f.zahlungsart });

    return (
        <div ref={flaeche} tabIndex={-1} role="group" aria-label="Angaben" className="space-y-5 focus:outline-none">
            <div className="grid gap-x-4 gap-y-3 sm:grid-cols-2">
                {!festeArt && (
                    <AngabenFeld id={id('dokumentTyp')} label="Was ist das?" className="sm:col-span-2">
                        <Select buttonClassName="max-lg:h-11" id={id('dokumentTyp')} value={f.dokumentTyp} onChange={(dokumentTyp) => setze({ dokumentTyp })} options={DOKUMENT_TYPEN} disabled={gesperrt} />
                    </AngabenFeld>
                )}
                <AngabenFeld id={id('dokumentNummer')} label={nummerWort(f.dokumentTyp)} fehlt={fehlt('dokumentNummer')}>
                    <Input id={id('dokumentNummer')} aria-describedby={hinweisId('dokumentNummer')} value={f.dokumentNummer} disabled={gesperrt} onChange={(e) => setze({ dokumentNummer: e.target.value })} placeholder="z. B. RE-2026-014" />
                </AngabenFeld>
                <AngabenFeld id={id('dokumentDatum')} label={datumWort(f.dokumentTyp)} fehlt={fehlt('dokumentDatum')}>
                    <DatePicker id={id('dokumentDatum')} aria-describedby={hinweisId('dokumentDatum')} value={f.dokumentDatum} disabled={gesperrt} onChange={(dokumentDatum) => setze({ dokumentDatum })} />
                </AngabenFeld>
                {zeigtLiefertermin(f.dokumentTyp) && (
                    <AngabenFeld id={id('liefertermin')} label="Liefertermin">
                        <DatePicker id={id('liefertermin')} value={f.liefertermin} disabled={gesperrt} onChange={(liefertermin) => setze({ liefertermin })} />
                    </AngabenFeld>
                )}
                <div className={cn('grid gap-x-4 gap-y-3 sm:col-span-2', mitMwst ? 'sm:grid-cols-[1fr_1fr_7rem]' : 'sm:grid-cols-2')}>
                    <AngabenFeld id={id('betragBrutto')} label="Betrag brutto (€)" fehlt={fehlt('betragBrutto')}>
                        <DecimalInput id={id('betragBrutto')} aria-describedby={hinweisId('betragBrutto')} nullBehalten value={f.betragBrutto} error={fehler.betragBrutto} disabled={gesperrt} onChange={(betragBrutto) => setze({ betragBrutto })} placeholder="0,00" className="text-right font-semibold tabular-nums" />
                    </AngabenFeld>
                    <AngabenFeld id={id('betragNetto')} label="Betrag netto (€)">
                        <DecimalInput id={id('betragNetto')} nullBehalten value={f.betragNetto} error={fehler.betragNetto} disabled={gesperrt} onChange={(betragNetto) => setze({ betragNetto })} placeholder="0,00" className="text-right tabular-nums" />
                    </AngabenFeld>
                    {mitMwst && (
                        <AngabenFeld id={id('mwstSatz')} label="MwSt-Satz (%)">
                            <DecimalInput id={id('mwstSatz')} nullBehalten value={f.mwstSatz} error={fehler.mwstSatz} disabled={gesperrt} onChange={(mwstSatz) => setze({ mwstSatz })} className="text-right tabular-nums" />
                        </AngabenFeld>
                    )}
                </div>
                <AngabenFeld id={id('bestellnummer')} label="Bestellnummer" hinweis={andereBestellnummer && `Auf der Rechnung steht Bestellnummer ${andereBestellnummer}`}>
                    <Input id={id('bestellnummer')} aria-describedby={andereBestellnummer ? `${id('bestellnummer')}-hinweis` : undefined} value={f.bestellnummer} disabled={gesperrt} onChange={(e) => setze({ bestellnummer: e.target.value })} />
                </AngabenFeld>
                <AngabenFeld id={id('referenzNummer')} label="Nummer von Anfrage oder AB">
                    <Input id={id('referenzNummer')} value={f.referenzNummer} disabled={gesperrt} onChange={(e) => setze({ referenzNummer: e.target.value })} />
                </AngabenFeld>
            </div>

            <section aria-label="Zahlung" className="space-y-3 border-t border-slate-200 pt-4">
                <h3 className="text-base font-semibold text-slate-900">Zahlung</h3>
                <div className="grid gap-x-4 gap-y-3 sm:grid-cols-2">
                    <AngabenFeld id={id('zahlungsziel')} label="Zahlbar bis">
                        <DatePicker id={id('zahlungsziel')} value={f.zahlungsziel} disabled={gesperrt} onChange={(zahlungsziel) => setze({ zahlungsziel })} />
                    </AngabenFeld>
                    <AngabenFeld id={id('zahlungsart')} label="Zahlungsart">
                        <Select buttonClassName="max-lg:h-11" id={id('zahlungsart')} value={f.zahlungsart} onChange={(zahlungsart) => setze({ zahlungsart })} options={zahlungsarten} disabled={gesperrt} />
                    </AngabenFeld>
                </div>
                <div className="grid grid-cols-3 items-end gap-x-4">
                    <AngabenFeld id={id('skontoProzent')} label="Skonto (%)">
                        <DecimalInput id={id('skontoProzent')} nullBehalten value={f.skontoProzent} error={fehler.skontoProzent} disabled={gesperrt} onChange={(skontoProzent) => setze({ skontoProzent })} className="text-right tabular-nums" />
                    </AngabenFeld>
                    <AngabenFeld id={id('skontoTage')} label="Skonto-Tage">
                        <DecimalInput id={id('skontoTage')} integer nullBehalten value={f.skontoTage} error={fehler.skontoTage} disabled={gesperrt} onChange={(skontoTage) => setze({ skontoTage })} className="text-right tabular-nums" />
                    </AngabenFeld>
                    <AngabenFeld id={id('nettoTage')} label="Tage ohne Abzug">
                        <DecimalInput id={id('nettoTage')} integer nullBehalten value={f.nettoTage} error={fehler.nettoTage} disabled={gesperrt} onChange={(nettoTage) => setze({ nettoTage })} className="text-right tabular-nums" />
                    </AngabenFeld>
                </div>
                <BezahltHaken bezahlt={f.bereitsGezahlt} onChange={(bereitsGezahlt) => setze({ bereitsGezahlt })} disabled={gesperrt} info={BEZAHLT_INFO} />
            </section>
        </div>
    );
}
