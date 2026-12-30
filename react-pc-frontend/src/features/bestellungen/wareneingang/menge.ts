/** Der Server rechnet mit drei Nachkommastellen. Ohne Runden wäre 0,1 + 0,2 nicht 0,3. */
export const rundeMenge = (menge: number) => Math.round(menge * 1000) / 1000;
