import { useEffect, useMemo, useRef, useState, type MouseEvent } from 'react';
import ReactDOM from 'react-dom';
import { Calendar, ChevronDown, ChevronLeft, ChevronRight } from 'lucide-react';

interface JahrRasterAuswahlProps {
    value: number;
    onChange: (year: number) => void;
    minYear?: number;
    maxYear?: number;
}

/**
 * Auswahl eines Jahres als Zahl: Knopf mit Kalendersymbol, darunter ein Raster aus zwölf Jahren zum Blättern.
 * Für „Alle Jahre“ und Listen mit Textwerten stattdessen `<Select>` nehmen.
 */
export function JahrRasterAuswahl({ value, onChange, minYear = 2015, maxYear = new Date().getFullYear() + 1 }: JahrRasterAuswahlProps) {
    const [isOpen, setIsOpen] = useState(false);
    const [decadeStart, setDecadeStart] = useState(Math.floor(value / 10) * 10);
    const [dropdownPosition, setDropdownPosition] = useState({ top: 0, left: 0 });
    const buttonRef = useRef<HTMLButtonElement>(null);
    const dropdownRef = useRef<HTMLDivElement>(null);

    const years = useMemo(() => {
        const result: number[] = [];
        for (let y = decadeStart; y < decadeStart + 12; y++) {
            if (y >= minYear && y <= maxYear) {
                result.push(y);
            }
        }
        return result;
    }, [decadeStart, minYear, maxYear]);

    // Position dropdown when opening
    useEffect(() => {
        if (isOpen && buttonRef.current) {
            const rect = buttonRef.current.getBoundingClientRect();
            setDropdownPosition({
                top: rect.bottom + window.scrollY + 8,
                left: rect.left + window.scrollX
            });
        }
    }, [isOpen]);

    // Close dropdown when clicking outside
    useEffect(() => {
        const handleClickOutside = (event: globalThis.MouseEvent) => {
            const target = event.target as Node;
            const isOutsideButton = buttonRef.current && !buttonRef.current.contains(target);
            const isOutsideDropdown = dropdownRef.current && !dropdownRef.current.contains(target);

            if (isOutsideButton && isOutsideDropdown) {
                setIsOpen(false);
            }
        };

        if (isOpen) {
            // Use setTimeout to avoid immediately closing when clicking the button
            setTimeout(() => {
                document.addEventListener('mousedown', handleClickOutside);
            }, 0);
        }
        return () => {
            document.removeEventListener('mousedown', handleClickOutside);
        };
    }, [isOpen]);

    const handlePrevDecade = (e: MouseEvent) => {
        e.preventDefault();
        e.stopPropagation();
        setDecadeStart(prev => Math.max(minYear, prev - 10));
    };

    const handleNextDecade = (e: MouseEvent) => {
        e.preventDefault();
        e.stopPropagation();
        setDecadeStart(prev => Math.min(maxYear - 10, prev + 10));
    };

    const handleYearSelect = (e: MouseEvent, year: number) => {
        e.preventDefault();
        e.stopPropagation();
        onChange(year);
        setIsOpen(false);
    };

    const handleCurrentYear = (e: MouseEvent) => {
        e.preventDefault();
        e.stopPropagation();
        onChange(new Date().getFullYear());
        setIsOpen(false);
    };

    const handleClose = (e: MouseEvent) => {
        e.preventDefault();
        e.stopPropagation();
        setIsOpen(false);
    };

    const handleToggle = () => {
        setIsOpen(!isOpen);
    };

    const dropdownContent = (
        <div
            ref={dropdownRef}
            className="w-64 bg-white border border-slate-200 rounded-xl shadow-2xl p-4"
            style={{
                position: 'fixed',
                top: dropdownPosition.top,
                left: dropdownPosition.left,
                zIndex: 99999,
            }}
        >
            {/* Decade Navigation */}
            <div className="flex items-center justify-between mb-4">
                <button
                    type="button"
                    onClick={handlePrevDecade}
                    className="p-1 hover:bg-slate-100 rounded-lg transition-colors cursor-pointer"
                    disabled={decadeStart <= minYear}
                >
                    <ChevronLeft className="w-5 h-5 text-slate-600" />
                </button>
                <span className="font-semibold text-slate-900">
                    {decadeStart} - {decadeStart + 11}
                </span>
                <button
                    type="button"
                    onClick={handleNextDecade}
                    className="p-1 hover:bg-slate-100 rounded-lg transition-colors cursor-pointer"
                    disabled={decadeStart + 10 > maxYear}
                >
                    <ChevronRight className="w-5 h-5 text-slate-600" />
                </button>
            </div>

            {/* Years Grid */}
            <div className="grid grid-cols-4 gap-2">
                {years.map(year => (
                    <button
                        type="button"
                        key={year}
                        onClick={(e) => handleYearSelect(e, year)}
                        className={`py-2 px-3 rounded-lg text-sm font-medium transition-all cursor-pointer ${year === value
                            ? 'bg-rose-600 text-white shadow-md'
                            : year === new Date().getFullYear()
                                ? 'bg-rose-100 text-rose-700 hover:bg-rose-200'
                                : 'hover:bg-slate-100 text-slate-700'
                            }`}
                    >
                        {year}
                    </button>
                ))}
            </div>

            {/* Quick Actions */}
            <div className="mt-4 pt-4 border-t border-slate-200 flex gap-2">
                <button
                    type="button"
                    onClick={handleCurrentYear}
                    className="flex-1 py-2 text-sm font-medium text-rose-600 hover:bg-rose-50 rounded-lg transition-colors cursor-pointer"
                >
                    Aktuelles Jahr
                </button>
                <button
                    type="button"
                    onClick={handleClose}
                    className="flex-1 py-2 text-sm font-medium text-slate-600 hover:bg-slate-100 rounded-lg transition-colors cursor-pointer"
                >
                    Schließen
                </button>
            </div>
        </div>
    );

    return (
        <div className="relative">
            <button
                ref={buttonRef}
                type="button"
                onClick={handleToggle}
                className="w-full px-3 py-2 border border-slate-200 rounded-lg focus:outline-none focus:ring-2 focus:ring-rose-500 bg-white flex items-center justify-between hover:border-rose-300 transition-colors"
            >
                <span className="flex items-center gap-2">
                    <Calendar className="w-4 h-4 text-rose-500" />
                    <span className="font-medium">{value}</span>
                </span>
                <ChevronDown className={`w-4 h-4 text-slate-400 transition-transform ${isOpen ? 'rotate-180' : ''}`} />
            </button>

            {isOpen && ReactDOM.createPortal(dropdownContent, document.body)}
        </div>
    );
}
