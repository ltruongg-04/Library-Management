import Image from "next/image";
import Link from "next/link";
import { MaterialIcon } from "@/components/base/material-icon";
import { MY_BOOKS_PAGE } from "@/constants/ui-text/public/my-books";
import type { BookItemDto } from "@/types/borrow";

const T = MY_BOOKS_PAGE.DETAIL;

const BOOK_STATUS_STYLE: Record<string, string> = {
    inUse: "bg-green-600/10 text-green-700 dark:text-green-400",
    returned: "bg-surface-container-high text-on-surface-variant dark:bg-slate-800 dark:text-slate-300",
    overdue: "bg-error/10 text-error",
    lost: "bg-error/10 text-error",
    damaged: "bg-amber-100 text-amber-700 dark:bg-amber-900/30 dark:text-amber-400",
    cancelled: "bg-surface-container-high text-on-surface-variant dark:bg-slate-800 dark:text-slate-400",
};

export function LoanBookItem({ book }: { book: BookItemDto }) {
    const label = T.BOOK_STATUS[book.status];
    const href = book.bookId ? `/sach/${book.bookId}` : null;

    const cover = (
        <div className="relative h-24 w-16 shrink-0 overflow-hidden rounded-md bg-surface-container-high shadow-sm dark:bg-slate-800">
            {book.imgSrc ? (
                <Image src={book.imgSrc} alt="" fill sizes="64px" className="object-cover" unoptimized />
            ) : (
                <MaterialIcon name="menu_book" className="absolute inset-0 m-auto h-fit w-fit text-outline" />
            )}
        </div>
    );

    return (
        <li className="flex gap-4 py-4 first:pt-0 last:pb-0">
            {href ? (
                <Link href={href} tabIndex={-1} aria-hidden>
                    {cover}
                </Link>
            ) : (
                cover
            )}
            <div className="flex min-w-0 flex-1 flex-col">
                <div className="flex items-start justify-between gap-3">
                    <div className="min-w-0">
                        {href ? (
                            <Link
                                href={href}
                                className="line-clamp-2 text-[15px] font-semibold text-on-surface hover:text-primary-700 dark:text-white dark:hover:text-primary-300"
                            >
                                {book.title}
                            </Link>
                        ) : (
                            <p className="line-clamp-2 text-[15px] font-semibold text-on-surface dark:text-white">{book.title}</p>
                        )}
                        <p className="mt-0.5 line-clamp-1 text-[13px] text-on-surface-variant dark:text-slate-400">{book.author || " "}</p>
                    </div>
                    {label && (
                        <span
                            className={`inline-flex shrink-0 items-center whitespace-nowrap rounded-full px-2.5 py-0.5 text-[12px] font-semibold ${BOOK_STATUS_STYLE[book.status] ?? BOOK_STATUS_STYLE.returned}`}
                        >
                            {label}
                        </span>
                    )}
                </div>
                {book.barcode && (
                    <p className="mt-auto flex items-center gap-1.5 pt-2 text-[12px] text-on-surface-variant dark:text-slate-400">
                        <MaterialIcon name="qr_code_2" className="text-[16px]" />
                        {T.COPY_CODE}
                        <span className="rounded bg-surface-container-high px-1.5 py-0.5 font-mono text-[12px] text-on-surface dark:bg-slate-800 dark:text-slate-200">
                            {book.barcode}
                        </span>
                    </p>
                )}
            </div>
        </li>
    );
}
