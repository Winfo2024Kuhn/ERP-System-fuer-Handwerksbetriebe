import { useCallback, useEffect, useRef, useState } from 'react';
import { useToast } from '../../components/ui/toast';
import { fehlerText } from '../../lib/apiFehler';
import { hinweisText } from './bausteine';
import { ladeMitBausteinen } from './organigrammApi';
import type { Organigramm, OrganigrammBausteine } from './typen';

interface ServerStand {
  organigramm: Organigramm;
  bausteine: OrganigrammBausteine;
  /** Die Bausteine sind neuer als die Namen auf den Karten. */
  nachgeladen: boolean;
}

/**
 * Was der Editor vom Server kennt. `ladeNach` holt nur Bausteine und offene Änderungen; Blatt und Version bleiben,
 * damit eigene Arbeit nicht verschwindet und das Speichern einen Konflikt noch bemerkt.
 */
export function useServerStand(startOrganigramm: Organigramm, startBausteine: OrganigrammBausteine) {
  const toast = useToast();
  const [stand, setStand] = useState<ServerStand>({ organigramm: startOrganigramm, bausteine: startBausteine, nachgeladen: false });
  const laufend = useRef<AbortController | null>(null);

  const brichNachladenAb = useCallback(() => {
    laufend.current?.abort();
    laufend.current = null;
  }, []);
  useEffect(() => brichNachladenAb, [brichNachladenAb]);

  const ladeNach = () => {
    if (laufend.current) return;
    const abbruch = new AbortController();
    laufend.current = abbruch;
    ladeMitBausteinen(abbruch.signal)
      .then(({ organigramm: neu, bausteine }) => {
        if (abbruch.signal.aborted) return;
        // Zusammen, nie einzeln: Bestätigt wird nur, was auch zu sehen ist.
        setStand((s) => ({ organigramm: { ...s.organigramm, aenderungen: neu.aenderungen }, bausteine, nachgeladen: true }));
      })
      .catch((err: unknown) => {
        if (!abbruch.signal.aborted) toast.error(fehlerText(err, 'Mitarbeiter und Abteilungen konnten nicht neu geladen werden.'));
      })
      .finally(() => { if (laufend.current === abbruch) laufend.current = null; });
  };

  /** Antwort nach Speichern oder Wiederherstellen. Steht noch etwas an, kommen die Bausteine dazu gleich nach. */
  const uebernimm = (organigramm: Organigramm, blattIstNeu = false) => {
    setStand((s) => ({ ...s, organigramm, nachgeladen: s.nachgeladen && !blattIstNeu }));
    if (hinweisText(organigramm.aenderungen)) ladeNach();
  };

  /** Alles frisch vom Server, auch das Blatt. */
  const ladeAllesNeu = async (): Promise<Organigramm> => {
    brichNachladenAb();
    const { organigramm, bausteine } = await ladeMitBausteinen();
    setStand({ organigramm, bausteine, nachgeladen: false });
    return organigramm;
  };

  return { ...stand, ladeNach, brichNachladenAb, uebernimm, ladeAllesNeu };
}
