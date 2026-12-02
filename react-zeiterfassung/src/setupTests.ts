import '@testing-library/jest-dom/vitest';

// jsdom berechnet seit Version 31 CSS-Animationen (animation-name), spielt sie
// aber nie ab: `animationend` kommt nicht. Radix Presence (unter vaul) wartet
// darauf, ein geschlossenes Bottom-Sheet bliebe für immer im DOM und die Seite
// darunter aria-hidden. Im Browser laufen die Animationen normal.
const ohneAnimationen = document.createElement('style');
ohneAnimationen.textContent = '*, *::before, *::after { animation: none !important; transition: none !important; }';
document.head.appendChild(ohneAnimationen);

// Mock window.matchMedia
Object.defineProperty(window, 'matchMedia', {
  writable: true,
  value: (query: string) => ({
    matches: false,
    media: query,
    onchange: null,
    addListener: () => {},
    removeListener: () => {},
    addEventListener: () => {},
    removeEventListener: () => {},
    dispatchEvent: () => false,
  }),
});

// Mock IntersectionObserver
class MockIntersectionObserver {
  observe() {}
  unobserve() {}
  disconnect() {}
}
Object.defineProperty(window, 'IntersectionObserver', {
  writable: true,
  value: MockIntersectionObserver,
});

// Mock ResizeObserver
class MockResizeObserver {
  observe() {}
  unobserve() {}
  disconnect() {}
}
Object.defineProperty(window, 'ResizeObserver', {
  writable: true,
  value: MockResizeObserver,
});

// Mock navigator.onLine
Object.defineProperty(navigator, 'onLine', {
  writable: true,
  value: true,
});
