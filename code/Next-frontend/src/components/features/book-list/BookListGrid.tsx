"use client";

import { MaterialIcon } from "@/components/base/material-icon";
import { UI_TEXT } from "@/constants/ui-text";
import { BookCard, type BookCardData, BookCardSkeleton } from "./BookCard";

// 5 sách mỗi hàng trên màn hình lớn (15 sách/trang = 3 hàng); ít cột hơn trên màn hình nhỏ
const GRID_CLASS = "grid grid-cols-2 gap-x-4 gap-y-6 sm:grid-cols-3 md:grid-cols-4 xl:grid-cols-5";

interface BookListGridProps {
    books: BookCardData[];
    loading: boolean;
    error: string | null;
    skeletonCount?: number;
    onClearFilters: () => void;
}

export default function BookListGrid({ books, loading, error, skeletonCount = 15, onClearFilters }: BookListGridProps) {
    /* Loading State */
    if (loading) {
        return (
            <div className={GRID_CLASS}>
                {Array.from({ length: skeletonCount }).map((_, i) => (
                    <BookCardSkeleton key={i} />
                ))}
            </div>
        );
    }

    /* Error State */
    if (error) {
        return (
            <div className="level-1-shadow rounded-2xl bg-surface-container-lowest p-12 text-center dark:bg-slate-900">
                <MaterialIcon name="error_outline" className="mb-4 text-[64px] text-red-400" />
                <h3 className="mb-2 text-[20px] font-semibold text-on-surface dark:text-white">{UI_TEXT.COMMON.ERROR_LOAD_BOOKS}</h3>
                <button onClick={onClearFilters} className="hover:bg-primary-800 mt-6 rounded-lg bg-primary-700 px-6 py-2 text-white transition-colors">
                    {UI_TEXT.COMMON.RETRY_BTN}
                </button>
            </div>
        );
    }

    /* Empty State */
    if (books.length === 0) {
        return (
            <div className="level-1-shadow rounded-2xl bg-surface-container-lowest p-12 text-center dark:bg-slate-900">
                <MaterialIcon name="search_off" className="mb-4 text-[64px] text-on-surface-variant/50 dark:text-white/30" />
                <h3 className="mb-2 text-[20px] font-semibold text-on-surface dark:text-white">{UI_TEXT.BOOK_LIST.NO_RESULTS_HEADING}</h3>
                <p className="text-on-surface-variant dark:text-white/70">{UI_TEXT.BOOK_LIST.NO_RESULTS_DESC}</p>
                <button onClick={onClearFilters} className="hover:bg-primary-800 mt-6 rounded-lg bg-primary-700 px-6 py-2 text-white transition-colors">
                    {UI_TEXT.BOOK_LIST.CLEAR_FILTER_BTN}
                </button>
            </div>
        );
    }

    /* Books Grid */
    return (
        <ul className={GRID_CLASS}>
            {books.map((book) => (
                <li key={book.id}>
                    <BookCard book={book} />
                </li>
            ))}
        </ul>
    );
}
