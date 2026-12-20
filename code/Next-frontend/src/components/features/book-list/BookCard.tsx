"use client";

import Image from "next/image";
import Link from "next/link";
import { MaterialIcon } from "@/components/base/material-icon";
import { Skeleton } from "@/components/ui/skeleton";
import { UI_TEXT } from "@/constants/ui-text";

/** Dữ liệu tối thiểu để hiển thị một thẻ sách (khớp cả Book và BookListItem). */
export interface BookCardData {
    id: number;
    title: string;
    imageUrl?: string;
    authors?: { name: string }[];
    rating?: number;
    reviewCount?: number;
    availableQuantity?: number;
    hasEbook?: boolean;
}

function AvailabilityBadge({ available }: { available: number }) {
    if (available > 0) {
        return (
            <span className="ml-auto inline-flex items-center gap-1.5 whitespace-nowrap text-[13px] font-medium text-green-700 dark:text-green-400">
                <span className="h-2 w-2 rounded-full bg-green-600" aria-hidden />
                {UI_TEXT.BOOK_LIST.STATUS_AVAILABLE}
            </span>
        );
    }
    return (
        <span className="ml-auto inline-flex items-center gap-1.5 whitespace-nowrap text-[13px] font-medium text-on-surface-variant dark:text-white/60">
            <span className="h-2 w-2 rounded-full bg-outline" aria-hidden />
            {UI_TEXT.BOOK_LIST.STATUS_OUT}
        </span>
    );
}

function RatingLine({ rating, reviewCount }: { rating?: number; reviewCount?: number }) {
    if (!rating || !reviewCount) {
        return <span className="text-[12px] text-on-surface-variant/80 dark:text-white/50">{UI_TEXT.BOOK_LIST.NO_REVIEWS}</span>;
    }
    return (
        <span className="inline-flex items-center gap-1 text-[12px] text-on-surface-variant dark:text-white/70">
            <MaterialIcon name="star" filled className="text-[15px] text-amber-500" />
            <span className="font-semibold text-on-surface dark:text-white">{rating.toFixed(1)}</span>
            <span>({reviewCount})</span>
        </span>
    );
}

export function BookCard({ book }: { book: BookCardData }) {
    const authors = book.authors?.map((a) => a.name).join(", ");
    return (
        <Link
            href={`/sach/${book.id}`}
            className="group flex h-full flex-col rounded-lg focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-primary-500 focus-visible:ring-offset-2"
        >
            {/* Bìa sách: tỷ lệ 2:3 cố định để các thẻ cao bằng nhau */}
            <div className="level-1-shadow relative aspect-[2/3] w-full overflow-hidden rounded-lg bg-surface-container-low transition-shadow duration-300 group-hover:shadow-[0_12px_32px_rgba(0,0,0,0.12)] dark:bg-slate-800">
                {book.imageUrl ? (
                    <Image
                        src={book.imageUrl}
                        alt={`${UI_TEXT.BOOK_LIST.IMAGE_ALT} ${book.title}`}
                        fill
                        sizes="(min-width: 1280px) 18vw, (min-width: 768px) 25vw, 50vw"
                        className="object-cover transition-transform duration-500 group-hover:scale-[1.03]"
                        unoptimized
                    />
                ) : (
                    <div className="flex h-full w-full items-center justify-center bg-primary-container">
                        <MaterialIcon name="menu_book" className="text-[56px] text-on-primary-container" />
                    </div>
                )}
                {book.hasEbook && (
                    <span className="absolute left-2 top-2 rounded bg-black/65 px-1.5 py-0.5 font-mono text-[11px] font-medium uppercase tracking-wide text-white">
                        {UI_TEXT.BOOK_LIST.EBOOK_BADGE}
                    </span>
                )}
            </div>

            {/* Thông tin */}
            <div className="flex flex-grow flex-col pt-3">
                <h3
                    className="line-clamp-2 text-[15px] font-semibold leading-snug text-on-surface transition-colors group-hover:text-primary-700 dark:text-white dark:group-hover:text-primary-300"
                    title={book.title}
                >
                    {book.title}
                </h3>
                {/* Luôn giữ chỗ cho dòng tác giả để các thẻ thẳng hàng */}
                <p className="mt-1 line-clamp-1 text-[13px] text-on-surface-variant dark:text-white/70">{authors || " "}</p>
                <div className="mt-auto flex flex-wrap items-center justify-between gap-x-2 gap-y-1 pt-2">
                    <RatingLine rating={book.rating} reviewCount={book.reviewCount} />
                    <AvailabilityBadge available={book.availableQuantity ?? 0} />
                </div>
            </div>
        </Link>
    );
}

export function BookCardSkeleton() {
    return (
        <div className="flex flex-col">
            <Skeleton className="aspect-[2/3] w-full rounded-lg" />
            <div className="space-y-2 pt-3">
                <Skeleton className="h-4 w-11/12" />
                <Skeleton className="h-3 w-2/3" />
                <Skeleton className="h-3 w-1/2" />
            </div>
        </div>
    );
}
