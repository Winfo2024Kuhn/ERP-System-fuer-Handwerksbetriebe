import { act, fireEvent, renderHook } from '@testing-library/react';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { useBeiRueckkehr } from './useBeiRueckkehr';

function sichtbarkeit(wert: 'visible' | 'hidden') {
  vi.spyOn(document, 'visibilityState', 'get').mockReturnValue(wert);
  fireEvent(document, new Event('visibilitychange'));
}
const warte = () => act(() => { vi.runAllTimers(); });

describe('useBeiRueckkehr', () => {
  beforeEach(() => { vi.useFakeTimers(); });
  afterEach(() => { vi.useRealTimers(); vi.restoreAllMocks(); });

  it('ruft einmal, auch wenn der Browser Sichtbarkeit und Fokus meldet', () => {
    const ruf = vi.fn();
    renderHook(() => useBeiRueckkehr(ruf));
    fireEvent(window, new Event('blur'));
    sichtbarkeit('hidden');
    warte();
    expect(ruf).not.toHaveBeenCalled();
    sichtbarkeit('visible');
    fireEvent(window, new Event('focus'));
    warte();
    expect(ruf).toHaveBeenCalledTimes(1);
  });
  it('meldet sich nicht, wenn man gar nicht weg war', () => {
    const ruf = vi.fn();
    renderHook(() => useBeiRueckkehr(ruf));
    fireEvent(window, new Event('focus'));
    warte();
    expect(ruf).not.toHaveBeenCalled();
  });
  it('ruft die neueste Fassung und nach dem Abbau gar nichts mehr', () => {
    const [alt, neu] = [vi.fn(), vi.fn()];
    const { rerender, unmount } = renderHook(({ ruf }) => useBeiRueckkehr(ruf), { initialProps: { ruf: alt } });
    fireEvent(window, new Event('blur'));
    fireEvent(window, new Event('focus'));
    rerender({ ruf: neu });
    warte();
    expect([alt.mock.calls.length, neu.mock.calls.length]).toEqual([0, 1]);
    fireEvent(window, new Event('blur'));
    fireEvent(window, new Event('focus'));
    unmount();
    warte();
    expect(neu).toHaveBeenCalledTimes(1);
  });
});
