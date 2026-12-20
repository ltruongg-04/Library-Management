"use client";

import { MaterialIcon } from "@/components/base/material-icon";
import { UI_TEXT } from "@/constants/ui-text";

interface BookListToolbarProps {
    page: number;
    pageSize: number;
    pageItemCount: number;
    totalElements: number;
    loading: boolean;
    sortBy: string;
    onSortChange: (value: string) => void;
    activeFilterCount: number;
    onOpenFilters: () => void;
}

const SORT_OPTIONS: { value: string; label: string }[] = [
    { value: "newest", label: UI_TEXT.BOOK_LIST.SORT_OPTIONS.NEWEST },
    { value: "oldest", label: UI_TEXT.BOOK_LIST.SORT_OPTIONS.OLDEST },
    { value: "title", label: UI_TEXT.BOOK_LIST.SORT_OPTIONS.TITLE },
    { value: "titleDesc", label: UI_TEXT.BOOK_LIST.SORT_OPTIONS.TITLE_DESC },
    { value: "author", label: UI_TEXT.BOOK_LIST.SORT_OPTIONS.AUTHOR },
    { value: "authorDesc", label: UI_TEXT.BOOK_LIST.SORT_OPTIONS.AUTHOR_DESC },
    { value: "mostRead", label: UI_TEXT.BOOK_LIST.SORT_OPTIONS.MOST_READ },
    { value: "leastRead", label: UI_TEXT.BOOK_LIST.SORT_OPTIONS.LEAST_READ },
];

export default function BookListToolbar({
    page,
    pageSize,
    pageItemCount,
    totalElements,
    loading,
    sortBy,
    onSortChange,
    activeFilterCount,
    onOpenFilters,
}: BookListToolbarProps) {
    const start = totalElements === 0 ? 0 : page * pageSize + 1;
    const end = page * pageSize + pageItemCount;

    return (
        <div className="mb-4 flex flex-wrap items-center justify-between gap-3">
            <div className="flex items-center gap-3">
                {/* Nút mở bộ lọc — chỉ hiện trên màn hình nhỏ */}
                <button
                    type="button"
                    onClick={onOpenFilters}
                    className="inline-flex items-center gap-1.5 rounded-lg border border-outline-variant/30 px-3 py-2 text-[14px] font-medium text-on-surface hover:bg-surface-container-low dark:border-slate-700 dark:text-white dark:hover:bg-slate-800 lg:hidden"
                >
                    <MaterialIcon name="tune" className="text-[18px]" />
                    {UI_TEXT.BOOK_LIST.FILTER_BUTTON}
                    {activeFilterCount > 0 && (
                        <span className="ml-0.5 rounded-full bg-primary-700 px-1.5 text-[12px] font-semibold text-white">{activeFilterCount}</span>
                    )}
                </button>

                <p className="text-[14px] text-on-surface-variant dark:text-white/70" aria-live="polite">
                    {loading ? (
                        " "
                    ) : (
                        <>
                            {UI_TEXT.BOOK_LIST.RESULTS_SHOWING}{" "}
                            <strong className="text-on-surface dark:text-white">
                                {start}–{end}
                            </strong>{" "}
                            {UI_TEXT.BOOK_LIST.RESULTS_OF} <strong className="text-on-surface dark:text-white">{totalElements}</strong>{" "}
                            {UI_TEXT.BOOK_LIST.RESULTS_COUNT_POST}
                        </>
                    )}
                </p>
            </div>

            <label className="flex items-center gap-2 text-[14px] text-on-surface-variant dark:text-white/70">
                {UI_TEXT.BOOK_LIST.SORT_LABEL}:
                <select
                    className="rounded-lg border border-outline-variant/30 bg-surface-container-lowest px-3 py-2 text-[14px] text-on-surface focus:border-primary-700 focus:outline-none dark:border-slate-700 dark:bg-slate-800 dark:text-white"
                    value={sortBy}
                    onChange={(e) => onSortChange(e.target.value)}
                >
                    {SORT_OPTIONS.map((o) => (
                        <option key={o.value} value={o.value}>
                            {o.label}
                        </option>
                    ))}
                </select>
            </label>
        </div>
    );
}
