import type { ReactNode } from 'react';
import { BarChart3, Bell, CalendarCheck, Percent, Shield, Users, Wallet } from 'lucide-react';
import { setzeFinanzenSichtbarkeitZurueck } from '../../../../features/finanzen/useFinanzenSichtbarkeit';
import { setzeZeiterfassungSichtbarkeitZurueck } from '../../../../features/zeiterfassung/useZeiterfassungSichtbarkeit';
import { KartenFuss } from '../../../themen/KartenFuss';
import { ThemenKarte } from '../../../themen/ThemenKarte';
import { useEntwurf } from '../../useEntwurf';
import { DOKUMENT_TYP_LABELS, schalteDokument, speichereRechte, type AbteilungBerechtigung, type Schalter } from './abteilungsRechte';
import { FinanzenRechtInfo, LohnRechtInfo } from './finanzRechteInfos';
import { AufschlaegeInfo, KostenstellenInfo, ZeiterfassungSichtbarkeitInfo } from './rechteInfos';

const HAEKCHEN = 'h-4 w-4 shrink-0 accent-rose-600 focus:ring-2 focus:ring-rose-500';

interface AbteilungsRechteKarteProps {
    abteilung: AbteilungBerechtigung;
    onGespeichert: (abteilung: AbteilungBerechtigung) => void;
}

/** Was die Mitarbeiter einer Abteilung sehen und tun dürfen. */
export function AbteilungsRechteKarte({ abteilung, onGespeichert }: AbteilungsRechteKarteProps) {
    const formular = useEntwurf({ wert: abteilung, setWert: onGespeichert });
    const wert = formular.wert ?? abteilung;
    const recht = (feld: Schalter) => ({ checked: wert[feld], onChange: () => formular.aendern({ ...wert, [feld]: !wert[feld] }) });

    const speichern = async () => {
        const ergebnis = await formular.speichern(speichereRechte, {
            erfolg: `Rechte für „${abteilung.abteilungName}“ gespeichert.`,
            fehler: 'Berechtigungen konnten nicht gespeichert werden.',
        });
        if (!('neu' in ergebnis)) return;
        // Betrifft die Änderung die eigene Abteilung, sollen Menü und Seiten sofort folgen.
        setzeZeiterfassungSichtbarkeitZurueck();
        setzeFinanzenSichtbarkeitZurueck();
    };

    return (
        <ThemenKarte
            icon={<Users aria-hidden="true" className="h-5 w-5 text-rose-600" />}
            titel={abteilung.abteilungName}
            satz="Was die Mitarbeiter dieser Abteilung sehen und tun dürfen."
            fuss={<KartenFuss geaendert={formular.geaendert} speichert={formular.speichert} onSpeichern={() => void speichern()}
                was={`den Rechten für „${abteilung.abteilungName}“`} />}
        >
            <fieldset disabled={formular.speichert} aria-label={`Rechte für ${abteilung.abteilungName}`} className="grid min-w-0 items-start gap-x-6 gap-y-5 xl:grid-cols-2">
                <div className="space-y-5">
                    <Gruppe icon={<Shield aria-hidden="true" className="h-4 w-4 text-slate-500" />} titel="Dokumente & Belege">
                        <table className="w-full text-sm">
                            <thead className="bg-slate-50 text-slate-600">
                                <tr>
                                    <th scope="col" className="px-3 py-1.5 text-left font-medium">Dokument</th>
                                    <th scope="col" className="w-24 px-3 py-1.5 text-center font-medium">Sehen</th>
                                    <th scope="col" className="w-24 px-3 py-1.5 text-center font-medium">Scannen</th>
                                </tr>
                            </thead>
                            <tbody>
                                {wert.berechtigungen.map((b) => {
                                    const label = DOKUMENT_TYP_LABELS[b.typ] ?? b.typ;
                                    return (
                                        <tr key={b.typ} className="border-t border-slate-100">
                                            <td className="px-3 py-1.5 text-slate-900">{label}</td>
                                            <td className="px-3 py-1.5 text-center">
                                                <input type="checkbox" checked={b.darfSehen}
                                                    aria-label={`${label} sehen`}
                                                    onChange={() => formular.aendern(schalteDokument(wert, b.typ, 'darfSehen'))}
                                                    className={HAEKCHEN} />
                                            </td>
                                            <td className="px-3 py-1.5 text-center">
                                                <input type="checkbox" checked={b.darfScannen}
                                                    aria-label={`${label} scannen`}
                                                    onChange={() => formular.aendern(schalteDokument(wert, b.typ, 'darfScannen'))}
                                                    className={HAEKCHEN} />
                                            </td>
                                        </tr>
                                    );
                                })}
                            </tbody>
                        </table>
                        <p className="px-3 py-2 text-xs text-slate-500">
                            Sehen: Der Mitarbeiter sieht diese Dokumente in der App. Scannen: Er darf sie auch hochladen, das schließt „Sehen“ mit ein.
                        </p>
                    </Gruppe>
                    <Gruppe icon={<Wallet aria-hidden="true" className="h-4 w-4 text-slate-500" />} titel="Eingangsrechnungen">
                        <RechtZeile {...recht('darfRechnungenGenehmigen')}
                            titel="Rechnungen genehmigen"
                            erklaerung="Sieht alle Eingangsrechnungen, kann sie genehmigen und überweisen." />
                        <RechtZeile {...recht('darfRechnungenSehen')}
                            titel="Genehmigte Rechnungen sehen"
                            erklaerung="Sieht nur schon genehmigte Eingangsrechnungen und kann sie überweisen und als bezahlt markieren (Buchhaltung)." />
                    </Gruppe>
                    <Gruppe icon={<Bell aria-hidden="true" className="h-4 w-4 text-slate-500" />} titel="Push-Nachrichten aufs Handy">
                        <RechtZeile {...recht('darfFreigabeAnnahmePushen')}
                            titel="Kunde hat angenommen"
                            erklaerung="Sobald ein Kunde ein Angebot oder eine Auftragsbestätigung digital annimmt." />
                        <RechtZeile {...recht('darfWebseitenAnfragenPushen')}
                            titel="Neue Anfrage über Webseite"
                            erklaerung="Sobald über das Webseiten-Formular eine neue Anfrage eingeht." />
                    </Gruppe>
                </div>
                <div className="space-y-5">
                    <Gruppe icon={<BarChart3 aria-hidden="true" className="h-4 w-4 text-slate-500" />} titel="Finanzen & Controlling">
                        <RechtZeile {...recht('darfFinanzenSehen')}
                            titel="Darf „Finanzen & Controlling“ sehen"
                            erklaerung="Zeigt am PC den Bereich mit Offenen Posten, Rechnungen, Belegen & Kasse, Mietabrechnung, Erfolgsanalyse und Kostenstellen."
                            info={<FinanzenRechtInfo />} />
                        <RechtZeile {...recht('darfLohnSehen')}
                            titel="Darf Löhne & Lohnabrechnungen sehen"
                            erklaerung="Sieht und bearbeitet Lohnabrechnungen, Stundenlöhne, Monatslöhne und die Lohnkosten."
                            info={<LohnRechtInfo />} />
                    </Gruppe>
                    <Gruppe icon={<Percent aria-hidden="true" className="h-4 w-4 text-slate-500" />} titel="Preise & Kostenstellen">
                        <RechtZeile {...recht('darfAufschlaegeAendern')}
                            titel="Aufschläge ändern"
                            erklaerung="Darf in der Artikelübersicht den Aufschlag für alle Artikel und für ganze Artikelkategorien einstellen."
                            info={<AufschlaegeInfo />} />
                        <RechtZeile {...recht('darfKostenstellenVerwalten')}
                            titel="Kostenstellen verwalten"
                            erklaerung="Darf neue Kostenstellen eintragen, umbenennen, löschen und gelöschte wiederherstellen."
                            info={<KostenstellenInfo />} />
                    </Gruppe>
                    <Gruppe icon={<CalendarCheck aria-hidden="true" className="h-4 w-4 text-slate-500" />} titel="Zeiterfassung, Monatsabschluss & Telefon">
                        <RechtZeile {...recht('darfZeiterfassungSehen')}
                            titel="Zeiterfassung im Menü sehen"
                            erklaerung="Zeigt am PC den Bereich „Zeiterfassung“ in der Menüleiste."
                            info={<ZeiterfassungSichtbarkeitInfo />} />
                        <RechtZeile {...recht('darfMonatAbschliessen')}
                            titel="Monate abschließen und wieder öffnen"
                            erklaerung="Darf Monatsstände prüfen und festhalten. Gilt auch für Administratoren nur mit diesem Recht." />
                        <RechtZeile {...recht('darfTelefonSehen')}
                            titel="Anrufe & Anrufbeantworter"
                            erklaerung="Sieht die Anrufliste, hört Nachrichten auf dem Anrufbeantworter ab und bekommt bei Anrufen das Anruf-Fenster." />
                    </Gruppe>
                </div>
            </fieldset>
        </ThemenKarte>
    );
}

interface RechtZeileProps {
    checked: boolean;
    onChange: () => void;
    titel: string;
    erklaerung: string;
    /** Optionales (i) neben dem Recht. Liegt bewusst außerhalb des Labels, damit es den Namen des Häkchens nicht verändert. */
    info?: ReactNode;
}

/** Ein Recht als Zeile: Häkchen, Titel und ein Satz, was es bewirkt. */
function RechtZeile({ checked, onChange, titel, erklaerung, info }: RechtZeileProps) {
    return (
        <div className="flex items-start gap-1 pr-2 transition-colors hover:bg-slate-50">
            <label className="flex flex-1 cursor-pointer items-start gap-3 px-3 py-2">
                <input type="checkbox" checked={checked} onChange={onChange} className={`mt-0.5 ${HAEKCHEN}`} />
                <span>
                    <span className="block text-sm font-medium text-slate-900">{titel}</span>
                    <span className="block text-xs text-slate-500">{erklaerung}</span>
                </span>
            </label>
            {info && <span className="mt-1.5 shrink-0">{info}</span>}
        </div>
    );
}

function Gruppe({ icon, titel, children }: { icon: ReactNode; titel: string; children: ReactNode }) {
    return (
        <fieldset className="min-w-0">
            <legend className="mb-1.5 flex items-center gap-2 text-sm font-semibold text-slate-900">
                {icon}
                {titel}
            </legend>
            <div className="divide-y divide-slate-100 overflow-hidden rounded-lg border border-slate-200">{children}</div>
        </fieldset>
    );
}
