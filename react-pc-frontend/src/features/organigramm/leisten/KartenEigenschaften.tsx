import { Lock, LockOpen, Trash2, Undo2 } from 'lucide-react';
import { Button } from '../../../components/ui/button';
import { HintergrundInfo } from '../../../components/ui/info-button';
import { SearchableSelect } from '../../../components/ui/searchable-select';
import { anzeigeName, anzeigeRolle, istUnbesetzt, setzeRolle, TEXT_MAX } from '../karten';
import type { EditorAktionen } from '../useEditorAktionen';
import { gruppeVon, GRUPPEN_NAME, kartenDerGruppe, setzeStilDerGruppe } from '../stil';
import type { Karte, OrganigrammBausteine, OrganigrammInhalt } from '../typen';
import { FarbWahl } from './FarbWahl';
import { Gruppe } from './Gruppe';
import { GroessenFelder } from './GroessenFelder';
import { RollenFeld } from './RollenFeld';
import { TextFeld } from './TextFeld';

const ART_TEXT: Record<Karte['art'], string> = { MITARBEITER: 'Mitarbeiter', ABTEILUNG: 'Abteilung', POSITION: 'Offene Stelle', FREI: 'Freies Feld' };

/** Festsetzen als Knopf mit Zustand; der Info-Knopf erklärt, was das heißt. */
export function FestsetzenKnopf({ fest, onChange }: { fest: boolean; onChange: (fest: boolean) => void }) {
  return (
    <div className="flex items-center gap-1.5">
      <Button variant="secondary" size="sm" aria-pressed={fest} onClick={() => onChange(!fest)} className="flex-1">
        {fest ? <LockOpen className="h-4 w-4" aria-hidden="true" /> : <Lock className="h-4 w-4" aria-hidden="true" />}
        {fest ? 'Schloss lösen' : 'Festsetzen'}
      </Button>
      <HintergrundInfo
        titel="Festsetzen" hintergrund="Die Karte bleibt an ihrem Platz, auch bei Neu ordnen."
        wirkung="Zum Verschieben oder Löschen löst du das Schloss wieder."
      />
    </div>
  );
}

export function LoeschenKnopf({ text, grund, onClick }: { text: string; grund?: string | null; onClick: () => void }) {
  return (
    <Button variant="secondary" size="sm" onClick={onClick} disabled={!!grund} title={grund ?? undefined} className="w-full text-red-700">
      <Trash2 className="h-4 w-4" aria-hidden="true" />{text}
    </Button>
  );
}

interface KartenEigenschaftenProps {
  karte: Karte;
  inhalt: OrganigrammInhalt;
  bausteine: OrganigrammBausteine;
  aktionen: EditorAktionen;
  onAendere: (bezeichnung: string, aenderung: (alt: OrganigrammInhalt) => OrganigrammInhalt) => void;
  onGroesse: (groesse: { breite?: number; hoehe?: number }) => void;
  onUngueltig: (text: string) => void;
}

/** Eigenschaften einer einzelnen Karte. */
export function KartenEigenschaften({ karte, inhalt, bausteine, aktionen, onAendere, onGroesse, onUngueltig }: KartenEigenschaftenProps) {
  const unbesetzt = istUnbesetzt(karte);
  const verknuepft = karte.art !== 'FREI';
  const vorgesetzter = inhalt.verbindungen.find((v) => v.nach === karte.id)?.von ?? '';
  const gruppe = gruppeVon(karte);
  const weichenAb = kartenDerGruppe(inhalt.karten, gruppe).some((k) => k.stil !== karte.stil);
  const andere = inhalt.karten
    .filter((k) => k.id !== karte.id && !inhalt.verbindungen.some((v) => v.von === karte.id && v.nach === k.id))
    .map((k) => ({ value: k.id, label: anzeigeName(k), sublabel: anzeigeRolle(k) ?? undefined }));

  return (
    <div className="space-y-5">
      <p className="text-xs text-slate-500">{karte.art === 'MITARBEITER' && karte.offen ? 'Der Mitarbeiter ist nicht mehr aktiv.' : ART_TEXT[karte.art]}{karte.stammAbteilung && !unbesetzt ? `, ${karte.stammAbteilung}` : ''}</p>
      <Gruppe titel="Farbe">
        <FarbWahl beschriftung="Farbe" wert={karte.stil} onChange={(stil) => aktionen.aendereAuswahl('Farbe geändert', (k) => ({ ...k, stil }))} />
        {unbesetzt && <p className="text-xs text-slate-500">Die Farbe siehst du, sobald die Stelle besetzt ist.</p>}
        {weichenAb && (
          <Button variant="secondary" size="sm" className="w-full" onClick={() => onAendere('Farbe geändert', (alt) => setzeStilDerGruppe(alt, gruppe, karte.stil))}>
            Für alle {GRUPPEN_NAME[gruppe]}
          </Button>
        )}
      </Gruppe>
      {karte.stammFehlt && (
        <p className="rounded-lg border border-amber-200 bg-amber-50 px-3 py-2 text-sm text-amber-900">
          Diese {karte.art === 'ABTEILUNG' ? 'Abteilung' : 'Position'} gibt es nicht mehr. Die Karte zeigt den letzten Namen.
        </p>
      )}
      {unbesetzt ? (
        <Gruppe titel="Besetzen mit" htmlFor="org-besetzen">
          <SearchableSelect
            id="org-besetzen" ariaLabel="Besetzen mit" value="" leerbar={false} placeholder="Position offen" searchPlaceholder="Mitarbeiter suchen"
            options={bausteine.mitarbeiter.map((m) => ({ value: String(m.id), label: m.name, sublabel: m.positionName ?? undefined }))}
            onChange={(id) => { if (id) aktionen.besetzen(karte.id, Number(id)); }}
          />
        </Gruppe>
      ) : (
        <Gruppe
          titel="Name" htmlFor="org-name"
          info={verknuepft && (
            <HintergrundInfo
              titel="Name" hintergrund="Der Name kommt aus den Stammdaten."
              wirkung="Ein eigener Name gilt nur im Organigramm. Der Mitarbeiter oder die Abteilung behält im Programm den bisherigen Namen."
            />
          )}
        >
          <TextFeld id="org-name" beschriftung="Name" startWert={anzeigeName(karte)} maxLaenge={TEXT_MAX} onUebernehmen={(text) => aktionen.setzeTitel(karte.id, text)} />
          {verknuepft && karte.titel !== null && (
            <button
              type="button" onClick={() => aktionen.setzeTitel(karte.id, '')}
              className="inline-flex items-center gap-1.5 rounded text-left text-sm text-rose-700 transition-colors hover:text-rose-800 focus:outline-none focus-visible:ring-2 focus-visible:ring-rose-500"
            >
              <Undo2 className="h-3.5 w-3.5 shrink-0" aria-hidden="true" />Zurück zum Namen aus den Stammdaten
            </button>
          )}
        </Gruppe>
      )}
      <RollenFeld karte={karte} positionen={bausteine.positionen} onRolle={(wahl) => aktionen.aendereAuswahl('Rolle geändert', (k) => setzeRolle(k, wahl, bausteine))} />
      <Gruppe titel="Steht unter" htmlFor="org-vorgesetzter">
        <SearchableSelect
          id="org-vorgesetzter" ariaLabel="Steht unter" value={vorgesetzter} options={andere} placeholder="Niemandem" searchPlaceholder="Karte suchen"
          leerenText="Verbindung lösen" onChange={(id) => aktionen.ordneUnter(karte.id, id || null)}
        />
      </Gruppe>
      <Gruppe titel="Größe">
        <GroessenFelder breite={karte.breite} hoehe={karte.hoehe} gesperrt={karte.gesperrt} onGroesse={onGroesse} onUngueltig={onUngueltig} />
      </Gruppe>
      <div className="space-y-2 border-t border-slate-200 pt-4">
        <FestsetzenKnopf fest={karte.gesperrt} onChange={(gesperrt) => aktionen.aendereAuswahl(gesperrt ? 'Karte festgesetzt' : 'Schloss gelöst', (k) => ({ ...k, gesperrt }))} />
        <LoeschenKnopf text="Karte löschen" grund={karte.gesperrt ? 'Die Karte ist festgesetzt. Löse erst das Schloss.' : null} onClick={aktionen.loescheAuswahl} />
      </div>
    </div>
  );
}
