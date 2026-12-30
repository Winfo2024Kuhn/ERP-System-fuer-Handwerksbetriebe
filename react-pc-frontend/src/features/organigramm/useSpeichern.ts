import { useRef, useState } from 'react';
import { useConfirm } from '../../components/ui/confirm-dialog';
import { useToast } from '../../components/ui/toast';
import { useBeiRueckkehr } from '../../hooks/useBeiRueckkehr';
import { useNavigationsSperre } from '../../hooks/useNavigationsSperre';
import { fehlerText } from '../../lib/apiFehler';
import { refreshNotifications } from '../../lib/notificationRefresh';
import type { Konflikt } from './KonfliktDialog';
import { istVeraltet, speichereOrganigramm, ueberschreibeOrganigramm } from './organigrammApi';
import { meldeOrganigrammGespeichert } from './organigrammChannel';
import { bekannteIds } from './stammdaten';
import type { Organigramm, OrganigrammBausteine, OrganigrammInhalt } from './typen';
import type { EditorVerlauf } from './useEditorVerlauf';
import { useServerStand } from './useServerStand';

/** Speichern mit Version: Hat inzwischen jemand anderes gespeichert, entscheidet der Nutzer, nichts geht still verloren. */
export function useSpeichern(start: Organigramm, startBausteine: OrganigrammBausteine, verlauf: EditorVerlauf, leer: OrganigrammInhalt) {
  const toast = useToast();
  const confirm = useConfirm();
  const stand = useServerStand(start, startBausteine);
  const { organigramm: server, bausteine } = stand;
  const [speichert, setSpeichert] = useState(false);
  const [konflikt, setKonflikt] = useState<Konflikt | null>(null);
  const [laedtNeu, setLaedtNeu] = useState(false);
  const gesichert = useRef<{ version: number | null }>({ version: null });

  useBeiRueckkehr(() => { if (!speichert && !laedtNeu) stand.ladeNach(); });

  const ersetzeBlatt = (organigramm: Organigramm) => {
    const inhalt = organigramm.inhalt ?? leer;
    verlauf.ersetze(inhalt, inhalt);
  };

  /** Bei „inzwischen geändert“ den Dialog zeigen; false = anderer Fehler, den meldet der Aufrufer. */
  const zeigeKonflikt = (err: unknown, kannUeberschreiben: boolean): boolean => {
    if (!istVeraltet(err)) return false;
    setKonflikt({ meldung: err.message, kannUeberschreiben });
    return true;
  };

  const sende = async (senden: (inhalt: OrganigrammInhalt) => Promise<Organigramm>, erfolg: string) => {
    if (speichert) return;
    const gesendet = verlauf.inhalt;
    setKonflikt(null);
    setSpeichert(true);
    // Eine Antwort von vor dem Speichern würde schon Bestätigtes wieder als offen zeigen.
    stand.brichNachladenAb();
    try {
      const neu = await senden(gesendet);
      stand.uebernimm(neu);
      if (neu.inhalt) verlauf.gespeichert(gesendet, neu.inhalt);
      meldeOrganigrammGespeichert();
      refreshNotifications();
      toast.success(erfolg);
    } catch (err) {
      if (!zeigeKonflikt(err, true)) toast.error(fehlerText(err, 'Das Organigramm konnte nicht gespeichert werden.'));
    } finally {
      setSpeichert(false);
    }
  };
  const bekannt = bekannteIds(bausteine);
  const speichern = () => sende((inhalt) => speichereOrganigramm(server.version, inhalt, bekannt), 'Organigramm gespeichert.');
  const ueberschreiben = () => sende(
    (inhalt) => ueberschreibeOrganigramm(inhalt, bekannt, gesichert.current), 'Organigramm gespeichert. Der andere Stand liegt unter „Stände“.',
  );

  /** Der Dialog bleibt solange offen und sperrt damit das Bearbeiten; bei einem Fehler auch danach. */
  const neuLaden = async () => {
    setLaedtNeu(true);
    try {
      ersetzeBlatt(await stand.ladeAllesNeu());
      setKonflikt(null);
      toast.success('Organigramm neu geladen.');
    } catch (err) {
      toast.error(fehlerText(err, 'Das Organigramm konnte nicht geladen werden.'));
    } finally {
      setLaedtNeu(false);
    }
  };

  const { ungespeichert } = verlauf;
  useNavigationsSperre({
    sperren: ungespeichert,
    beimSchliessenWarnen: ungespeichert,
    entscheiden: () => confirm({
      title: 'Änderungen verwerfen?', message: 'Das Organigramm hat ungespeicherte Änderungen.',
      confirmLabel: 'Verwerfen', cancelLabel: 'Weiter bearbeiten', variant: 'warning', standardFokus: 'abbrechen',
    }),
  });

  return {
    server, bausteine, bekannt, nachgeladen: stand.nachgeladen, speichert, speichern,
    konfliktDialog: { konflikt, laedtNeu, onUeberschreiben: () => void ueberschreiben(), onNeuLaden: () => void neuLaden(), onWeiter: () => setKonflikt(null) },
    /** Beim Wiederherstellen war nicht der eigene Stand gemeint, deshalb ohne „Meinen Stand speichern“. */
    beiKonflikt: (err: unknown) => zeigeKonflikt(err, false),
    /** Ein wiederhergestellter Stand ersetzt alles. */
    uebernimmStand: (organigramm: Organigramm) => {
      stand.brichNachladenAb();
      stand.uebernimm(organigramm, true);
      ersetzeBlatt(organigramm);
      meldeOrganigrammGespeichert();
    },
  };
}
