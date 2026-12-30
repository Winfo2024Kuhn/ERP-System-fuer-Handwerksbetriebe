import { BaseEdge, type EdgeProps } from '@xyflow/react';
import { memo } from 'react';
import { LINIEN_FARBE, LINIEN_RUNDUNG, LINIEN_STAERKE, strichMuster } from '../blatt/linienStil';
import { PX_JE_MM } from '../einrasten';
import { linienPfad } from '../linienPfad';
import type { LinienKantenTyp } from './knoten';

/** Zeichnet genau die gespeicherten Punkte, damit Bildschirm und PDF gleich aussehen. */
export const LinienKante = memo(function LinienKante({ id, data, selected }: EdgeProps<LinienKantenTyp>) {
  if (!data) return null;
  const { verbindung, f } = data;
  const punkte = verbindung.punkte;
  const enden = [punkte[0], punkte[punkte.length - 1]];
  return (
    <>
      <BaseEdge
        id={id} path={linienPfad(punkte, LINIEN_RUNDUNG * f, PX_JE_MM)} interactionWidth={18}
        style={{
          stroke: selected ? '#e11d48' : LINIEN_FARBE, strokeWidth: LINIEN_STAERKE * f * PX_JE_MM * (selected ? 1.6 : 1),
          strokeDasharray: strichMuster(verbindung.linie, f, PX_JE_MM),
        }}
      />
      {selected && enden.map((p, i) => (
        <circle key={i} className="org-linienende" cx={p.x * PX_JE_MM} cy={p.y * PX_JE_MM} />
      ))}
    </>
  );
});
