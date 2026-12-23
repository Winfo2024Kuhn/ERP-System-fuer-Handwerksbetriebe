import { Chart as ChartJS } from 'chart.js';
import { describe, expect, it } from 'vitest';
import './diagrammGrundlagen';

describe('diagrammGrundlagen', () => {
    it('meldet beim Laden alles bei Chart.js an, was die Diagramme brauchen', () => {
        for (const element of ['bar', 'line', 'point', 'arc']) expect(ChartJS.registry.getElement(element)).toBeDefined();
        for (const skala of ['category', 'linear']) expect(ChartJS.registry.getScale(skala)).toBeDefined();
        for (const plugin of ['title', 'tooltip', 'legend', 'filler']) expect(ChartJS.registry.getPlugin(plugin)).toBeDefined();
    });
});
