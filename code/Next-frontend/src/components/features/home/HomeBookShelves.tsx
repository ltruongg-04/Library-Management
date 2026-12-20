"use client";

import { type ReactNode, useEffect, useState } from "react";
import Link from "next/link";
import { MaterialIcon } from "@/components/base/material-icon";
import { BookCard, type BookCardData, BookCardSkeleton } from "@/components/features/book-list/BookCard";
import { UI_TEXT } from "@/constants/ui-text";
import { bookService } from "@/services/book";

const SHELF_SIZE = 6;
const MIN_OPTIONAL_SHELF = 3; // Hàng phụ chỉ hiện khi có đủ số sách này
const SHELF_GRID = "grid grid-cols-2 gap-x-4 gap-y-6 sm:grid-cols-3 md:grid-cols-4 xl:grid-cols-6";

interface ShelfProps {
    title: string;
    subtitle: string;
    viewAllHref: string;
    books: BookCardData[];
    loading: boolean;
}

function Shelf({ title, subtitle, viewAllHref, books, loading }: ShelfProps) {
    return (
        <section className="mx-auto my-12 max-w-[1440px] px-4 lg:px-8">
            <div className="mb-6 flex items-end justify-between gap-4">
                <div>
                    <h2 className="text-2xl font-bold tracking-tight text-on-surface dark:text-white">{title}</h2>
                    <p className="mt-1 text-sm text-on-surface-variant dark:text-slate-400">{subtitle}</p>
                </div>
                <Link
                    href={viewAllHref}
                    className="inline-flex shrink-0 items-center gap-1 text-sm font-semibold text-primary-700 hover:underline dark:text-primary-300"
                >
                    {UI_TEXT.HOME.VIEW_ALL}
                    <MaterialIcon name="arrow_forward" className="text-[18px]" />
                </Link>
            </div>
            <ul className={SHELF_GRID}>
                {loading
                    ? Array.from({ length: SHELF_SIZE }).map((_, i) => (
                          <li key={i}>
                              <BookCardSkeleton />
                          </li>
                      ))
                    : books.map((book) => (
                          <li key={book.id}>
                              <BookCard book={book} />
                          </li>
                      ))}
            </ul>
        </section>
    );
}

interface HomeBookShelvesProps {
    /** Nội dung hiển thị sau tất cả các hàng sách */
    children?: ReactNode;
}

/**
 * Các hàng sách trên trang chủ. Mỗi cuốn chỉ xuất hiện một lần trên trang:
 * "Được mượn nhiều" và "Đánh giá cao nhất" bỏ qua những cuốn đã có ở hàng phía trên.
 */
export default function HomeBookShelves({ children }: HomeBookShelvesProps) {
    const [loading, setLoading] = useState(true);
    const [newest, setNewest] = useState<BookCardData[]>([]);
    const [popular, setPopular] = useState<BookCardData[]>([]);
    const [topRated, setTopRated] = useState<BookCardData[]>([]);

    useEffect(() => {
        let cancelled = false;
        (async () => {
            const [newestRes, popularRes, topRatedRes] = await Promise.allSettled([
                bookService.getBooks({ size: SHELF_SIZE, sortBy: "newest" }),
                bookService.getBooks({ size: SHELF_SIZE * 3, sortBy: "mostRead" }),
                bookService.getTopRatedBooks(),
            ]);
            if (cancelled) return;

            const newestBooks = newestRes.status === "fulfilled" ? newestRes.value.content : [];
            const shown = new Set(newestBooks.map((b) => b.id));

            const popularBooks = (popularRes.status === "fulfilled" ? popularRes.value.content : []).filter((b) => !shown.has(b.id)).slice(0, SHELF_SIZE);
            popularBooks.forEach((b) => shown.add(b.id));

            const ratedBooks = (topRatedRes.status === "fulfilled" ? topRatedRes.value : [])
                .filter((b) => (b.rating ?? 0) > 0 && !shown.has(b.id))
                .slice(0, SHELF_SIZE);

            setNewest(newestBooks);
            setPopular(popularBooks);
            setTopRated(ratedBooks);
            setLoading(false);
        })();
        return () => {
            cancelled = true;
        };
    }, []);

    return (
        <>
            <Shelf title={UI_TEXT.HOME.NEWEST_HEADING} subtitle={UI_TEXT.HOME.NEWEST_SUBHEADING} viewAllHref="/sach" books={newest} loading={loading} />

            {(loading || popular.length >= MIN_OPTIONAL_SHELF) && (
                <Shelf
                    title={UI_TEXT.HOME.POPULAR_HEADING}
                    subtitle={UI_TEXT.HOME.POPULAR_SUBHEADING}
                    viewAllHref="/sach?sortBy=mostRead"
                    books={popular}
                    loading={loading}
                />
            )}

            {!loading && topRated.length >= MIN_OPTIONAL_SHELF && (
                <Shelf
                    title={UI_TEXT.HOME.TOP_RATED_HEADING}
                    subtitle={UI_TEXT.HOME.SHELVES_TOP_RATED_SUBHEADING}
                    viewAllHref="/sach?minRating=4"
                    books={topRated}
                    loading={false}
                />
            )}

            {children}
        </>
    );
}
