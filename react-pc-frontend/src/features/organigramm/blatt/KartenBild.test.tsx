import { render } from '@testing-library/react';
import { describe, expect, it } from 'vitest';
import { testKarte } from '../testDaten';
import type { Karte } from '../typen';
import { KartenBild } from './KartenBild';

const zeichne = (mehr: Partial<Karte>) => render(<svg><KartenBild karte={testKarte('a', 0, 0, mehr)} schriftPt={10} f={1} /></svg>).container;

describe('KartenBild', () => {
  it('zeichnet eine weiße Karte ohne Streifen, mit gleichmäßigem Rand und mittigem Text', () => {
    const bild = zeichne({ stil: 'SCHLICHT', titel: 'Max' });
    const [flaeche, rand, ...weitere] = bild.querySelectorAll('rect');
    expect(weitere).toHaveLength(0);
    expect(bild.querySelector('clipPath')).toBeNull();
    expect(flaeche.style.fill).toMatch(/#ffffff|rgb\(255, 255, 255\)/);
    expect(rand.style.stroke).toMatch(/#94a3b8|rgb\(148, 163, 184\)/);
    expect(bild.querySelector('text')?.getAttribute('transform')).toMatch(/^translate\(20 /);
  });
  it('bleibt bei einer offenen Stelle weiß und gestrichelt, egal welche Farbe gewählt ist', () => {
    const [flaeche, rand] = zeichne({ art: 'POSITION', offen: true, stil: 'KRAEFTIG' }).querySelectorAll('rect');
    expect(flaeche.style.fill).toMatch(/#ffffff|rgb\(255, 255, 255\)/);
    expect(rand).toHaveAttribute('stroke-dasharray');
  });
});
