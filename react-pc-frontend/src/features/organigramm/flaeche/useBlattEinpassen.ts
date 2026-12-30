import { useReactFlow, useViewportStore } from '@xyflow/react';
import { useCallback, useEffect } from 'react';
import { blattMasse } from '../blatt';
import { PX_JE_MM } from '../einrasten';
import type { BlattAusrichtung, BlattFormat, Punkt } from '../typen';

/** Zoomt so, dass das ganze Blatt zu sehen ist: beim Öffnen, bei neuem Format und auf Knopfdruck. */
export function useBlattEinpassen(format: BlattFormat, ausrichtung: BlattAusrichtung) {
  const { fitBounds } = useReactFlow();
  // Erst mit einer Größe größer null lässt sich einpassen; danach zählt nur noch das Format.
  const bereit = useViewportStore((s) => s.width > 0 && s.height > 0);
  const einpassen = useCallback(() => {
    const { breite, hoehe } = blattMasse(format, ausrichtung);
    void fitBounds({ x: 0, y: 0, width: breite * PX_JE_MM, height: hoehe * PX_JE_MM }, { padding: '24px' });
  }, [fitBounds, format, ausrichtung]);
  useEffect(() => { if (bereit) einpassen(); }, [bereit, einpassen]);
  return einpassen;
}

/** Mitte des sichtbaren Ausschnitts in Millimetern; dort landet, was man anklickt statt zieht. */
export function useSichtMitte(): () => Punkt {
  const { getViewport } = useReactFlow();
  const breite = useViewportStore((s) => s.width);
  const hoehe = useViewportStore((s) => s.height);
  return () => {
    const { x, y, zoom } = getViewport();
    return { x: (breite / 2 - x) / zoom / PX_JE_MM, y: (hoehe / 2 - y) / zoom / PX_JE_MM };
  };
}
