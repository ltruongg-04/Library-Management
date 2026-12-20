"use client";

import { MaterialIcon } from "@/components/base/material-icon";
import { UI_TEXT } from "@/constants/ui-text";

export interface ActiveFilterChip {
    key: string;
    label: string;
    value: string;
    onClear: () => void;
}

interface ActiveFiltersProps {
    chips: ActiveFilterChip[];
    onClearAll: () => void;
}

export default function ActiveFilters({ chips, onClearAll }: ActiveFiltersProps) {
    if (chips.length === 0) return null;

    return (
        <div className="mb-5 flex flex-wrap items-center gap-2">
            {chips.map((chip) => (
                <span
                    key={chip.key}
                    className="inline-flex max-w-full items-center gap-1.5 rounded-full bg-primary-700/10 py-1 pl-3 pr-1 text-[13px] text-primary-700 dark:bg-primary-700/30 dark:text-primary-300"
                >
                    <span className="font-medium">{chip.label}</span>
                    <span className="truncate">{chip.value}</span>
                    <button
                        type="button"
                        onClick={chip.onClear}
                        aria-label={`${UI_TEXT.BOOK_LIST.CLEAR_FILTER_BTN}: ${chip.label} ${chip.value}`}
                        className="rounded-full p-0.5 hover:bg-primary-700/15 dark:hover:bg-primary-700/40"
                    >
                        <MaterialIcon name="close" className="text-[16px]" />
                    </button>
                </span>
            ))}
            <button
                type="button"
                onClick={onClearAll}
                className="ml-1 text-[13px] font-medium text-on-surface-variant underline underline-offset-4 hover:text-primary-700 dark:text-white/70"
            >
                {UI_TEXT.BOOK_LIST.CLEAR_ALL}
            </button>
        </div>
    );
}
