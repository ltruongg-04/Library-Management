"use client";

import type { ReactNode } from "react";
import { Toggle } from "@/components/base/Toggle";
import { MaterialIcon } from "@/components/base/material-icon";
import { UI_TEXT } from "@/constants/ui-text";

interface BookListSidebarProps {
    searchInput: string;
    onSearch: (value: string) => void;
    categories: { id: string | number; name: string }[];
    selectedCategory: string | number;
    onCategoryChange: (categoryId: string | number) => void;
    minRating?: number;
    onMinRatingChange: (value: number | undefined) => void;
    isAvailable?: boolean;
    onAvailableChange: (value: boolean | undefined) => void;
}

const RATING_CHOICES: { value: number | undefined; label: string }[] = [
    { value: undefined, label: UI_TEXT.BOOK_LIST.RATING_OPTIONS.ALL },
    { value: 4, label: UI_TEXT.BOOK_LIST.RATING_OPTIONS.UP_TO_4 },
    { value: 3, label: UI_TEXT.BOOK_LIST.RATING_OPTIONS.UP_TO_3 },
    { value: 2, label: UI_TEXT.BOOK_LIST.RATING_OPTIONS.UP_TO_2 },
];

function SectionTitle({ children }: { children: ReactNode }) {
    return <h3 className="mb-3 font-mono text-[12px] font-semibold uppercase tracking-[0.08em] text-on-surface-variant dark:text-white/60">{children}</h3>;
}

function optionClass(active: boolean) {
    return `flex w-full items-center justify-between rounded-lg px-3 py-2 text-left text-[14px] transition-colors ${
        active
            ? "bg-primary-700/10 font-semibold text-primary-700 dark:bg-primary-700/30 dark:text-primary-300"
            : "text-on-surface hover:bg-surface-container-low dark:text-white/80 dark:hover:bg-slate-800"
    }`;
}

export default function BookListSidebar({
    searchInput,
    onSearch,
    categories,
    selectedCategory,
    onCategoryChange,
    minRating,
    onMinRatingChange,
    isAvailable,
    onAvailableChange,
}: BookListSidebarProps) {
    return (
        <div className="level-1-shadow divide-y divide-outline-variant/20 rounded-2xl bg-surface-container-lowest dark:divide-slate-800 dark:bg-slate-900">
            {/* Tìm kiếm */}
            <div className="p-5">
                <div className="relative">
                    <MaterialIcon
                        name="search"
                        className="pointer-events-none absolute left-3 top-1/2 -translate-y-1/2 text-[20px] text-on-surface-variant dark:text-white/60"
                    />
                    <input
                        type="search"
                        aria-label={UI_TEXT.BOOK_LIST.SIDEBAR_SEARCH}
                        placeholder={UI_TEXT.BOOK_LIST.SEARCH_PLACEHOLDER}
                        className="w-full rounded-lg border border-outline-variant/30 bg-surface-container-low py-2.5 pl-10 pr-3 text-[14px] text-on-surface focus:border-primary-700 focus:outline-none dark:border-slate-700 dark:bg-slate-800 dark:text-white"
                        value={searchInput}
                        onChange={(e) => onSearch(e.target.value)}
                    />
                </div>
            </div>

            {/* Danh mục: bấm một lần để chọn */}
            <div className="p-5">
                <SectionTitle>{UI_TEXT.BOOK_LIST.SIDEBAR_CATEGORY}</SectionTitle>
                <ul className="hide-scrollbar -mx-1 max-h-72 space-y-0.5 overflow-y-auto px-1">
                    {categories.map((category) => {
                        const active = String(selectedCategory) === String(category.id);
                        return (
                            <li key={category.id}>
                                <button type="button" aria-pressed={active} className={optionClass(active)} onClick={() => onCategoryChange(category.id)}>
                                    <span className="truncate">{category.name}</span>
                                    {active && <MaterialIcon name="check" className="ml-2 shrink-0 text-[18px]" />}
                                </button>
                            </li>
                        );
                    })}
                </ul>
            </div>

            {/* Đánh giá */}
            <div className="p-5">
                <SectionTitle>{UI_TEXT.BOOK_LIST.SIDEBAR_RATING}</SectionTitle>
                <ul className="space-y-0.5">
                    {RATING_CHOICES.map((choice) => {
                        const active = minRating === choice.value;
                        return (
                            <li key={choice.label}>
                                <button type="button" aria-pressed={active} className={optionClass(active)} onClick={() => onMinRatingChange(choice.value)}>
                                    <span className="flex items-center gap-2">
                                        {choice.value !== undefined && (
                                            <span className="flex text-amber-500" aria-hidden>
                                                {Array.from({ length: 5 }).map((_, i) => (
                                                    <MaterialIcon key={i} name="star" filled={i < choice.value!} className="text-[16px]" />
                                                ))}
                                            </span>
                                        )}
                                        <span>{choice.label}</span>
                                    </span>
                                </button>
                            </li>
                        );
                    })}
                </ul>
            </div>

            {/* Tình trạng */}
            <div className="p-5">
                <SectionTitle>{UI_TEXT.BOOK_LIST.SIDEBAR_AVAILABILITY}</SectionTitle>
                <div className="flex items-center justify-between gap-3">
                    <label htmlFor="availableToggle" className="cursor-pointer text-[14px] text-on-surface dark:text-white/80">
                        {UI_TEXT.BOOK_LIST.AVAILABLE_ONLY}
                    </label>
                    <Toggle id="availableToggle" checked={isAvailable || false} onChange={(checked) => onAvailableChange(checked ? true : undefined)} />
                </div>
            </div>
        </div>
    );
}
