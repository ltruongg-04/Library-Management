"use client";

import type { ReactNode } from "react";
import Image from "next/image";
import Link from "next/link";
import { MaterialIcon } from "@/components/base/material-icon";
import { MY_BOOKS_PAGE } from "@/constants/ui-text/public/my-books";
import type { BorrowHistoryResponseDto } from "@/types/borrow";
import { LoanStatusBadge } from "./LoanStatusBadge";
import { DUE_SOON_DAYS, daysFromToday, formatMoney, getLoanStatus, isPickedUp, parseDate } from "./loanStatus";

const T = MY_BOOKS_PAGE.HISTORY;

export function CoverStack({ loan, size = "md" }: { loan: BorrowHistoryResponseDto; size?: "sm" | "md" }) {
    const covers = loan.coverImages?.length ? loan.coverImages : loan.imgSrc ? [loan.imgSrc] : [];
    const count = loan.bookCount ?? 1;
    const dims = size === "md" ? "h-24 w-16" : "h-12 w-8";
    const offset = size === "md" ? 14 : 8;
    const shown = covers.slice(0, 3);
    const width = (size === "md" ? 64 : 32) + offset * Math.max(0, Math.max(shown.length, 1) - 1);

    return (
        <div className="relative shrink-0" style={{ width }} aria-hidden>
            {(shown.length ? shown : [null]).map((src, i) => (
                <div
                    key={i}
                    className={`${dims} ${i === 0 ? "relative" : "absolute top-0"} overflow-hidden rounded-md border-2 border-surface-container-lowest bg-surface-container-high shadow-sm dark:border-slate-900 dark:bg-slate-800`}
                    style={i === 0 ? { zIndex: 3 } : { left: offset * i, zIndex: 3 - i }}
                >
                    {src ? (
                        <Image src={src} alt="" fill sizes="64px" className="object-cover" unoptimized />
                    ) : (
                        <MaterialIcon name="menu_book" className="absolute inset-0 m-auto h-fit w-fit text-outline" />
                    )}
                </div>
            ))}
            {count > 3 && (
                <span className="absolute -bottom-1 -right-1 z-10 rounded-full bg-on-surface px-1.5 text-[11px] font-semibold text-surface dark:bg-white dark:text-slate-900">
                    +{count - 3}
                </span>
            )}
        </div>
    );
}

export function TitleLine({ loan }: { loan: BorrowHistoryResponseDto }) {
    const titles = loan.bookTitles?.length ? loan.bookTitles : [loan.title];
    const extra = titles.length - 2;
    return (
        <p className="line-clamp-2 text-[14px] text-on-surface dark:text-white">
            {titles.slice(0, 2).join(" · ")}
            {extra > 0 && <span className="text-on-surface-variant dark:text-slate-400"> {T.MORE_TITLES(extra)}</span>}
        </p>
    );
}

function Timeline({ loan, pickedUp }: { loan: BorrowHistoryResponseDto; pickedUp: boolean }) {
    const steps = [
        { label: T.STEP_ORDERED, date: loan.orderDate || loan.borrowDate, done: true },
        pickedUp
            ? { label: T.STEP_PICKED_UP, date: loan.borrowDate, done: true }
            : { label: T.STEP_PICKUP_PLANNED, date: loan.pickupDate || loan.borrowDate, done: false },
        { label: T.STEP_DUE, date: loan.dueDate, done: false },
    ];
    return (
        <ol className="flex items-start">
            {steps.map((step, i) => (
                <li key={step.label} className="flex flex-1 flex-col last:flex-none">
                    <div className="flex items-center">
                        <span
                            className={`h-2.5 w-2.5 shrink-0 rounded-full ${step.done ? "bg-primary-700 dark:bg-primary-300" : "border-2 border-outline-variant bg-surface-container-lowest dark:border-slate-600 dark:bg-slate-900"}`}
                        />
                        {i < steps.length - 1 && (
                            <span
                                className={`h-0.5 flex-1 ${steps[i + 1].done ? "bg-primary-700 dark:bg-primary-300" : "bg-outline-variant/60 dark:bg-slate-700"}`}
                            />
                        )}
                    </div>
                    <span className="mt-1.5 whitespace-nowrap pr-2 text-[12px] text-on-surface-variant dark:text-slate-400">
                        {step.label} <span className="font-medium text-on-surface dark:text-white">{step.date || "—"}</span>
                    </span>
                </li>
            ))}
        </ol>
    );
}

interface ActiveLoanCardProps {
    loan: BorrowHistoryResponseDto;
    onCancel: (orderCode: string) => void;
}

export function ActiveLoanCard({ loan, onCancel }: ActiveLoanCardProps) {
    const status = getLoanStatus(loan);
    const pickedUp = isPickedUp(status);
    const due = parseDate(loan.dueDate);
    const daysLeft = pickedUp && due ? daysFromToday(due) : null;

    const urgency =
        status === "overdue"
            ? "border-error/40 dark:border-error/50"
            : daysLeft !== null && daysLeft <= DUE_SOON_DAYS
              ? "border-amber-400/60 dark:border-amber-500/50"
              : "border-outline-variant/30 dark:border-slate-800";

    let hint: ReactNode = null;
    if (status === "pending") hint = T.HINT_PENDING;
    else if (status === "ready") hint = T.HINT_READY(loan.pickupDate ?? null);
    else if (status === "pending_renewal") hint = T.HINT_PENDING_RENEWAL;
    else if (daysLeft !== null) {
        const tone =
            daysLeft < 0 ? "text-error" : daysLeft <= DUE_SOON_DAYS ? "text-amber-600 dark:text-amber-400" : "text-on-surface-variant dark:text-slate-400";
        hint = (
            <span className={`font-semibold ${tone}`}>
                {daysLeft < 0 ? T.OVERDUE_DAYS(-daysLeft) : T.DAYS_LEFT(daysLeft)}
                {loan.extensionCount > 0 && (
                    <span className="font-normal text-on-surface-variant dark:text-slate-400"> · {T.RENEWED(loan.extensionCount)}</span>
                )}
            </span>
        );
    }

    const canRenew = status === "borrowed" || status === "overdue";
    const lateFee = loan.lateFeeAmount ?? 0;

    return (
        <article className={`rounded-2xl border bg-surface-container-lowest p-5 shadow-sm dark:bg-slate-900 ${urgency}`}>
            <div className="flex gap-4">
                <CoverStack loan={loan} />
                <div className="min-w-0 flex-1">
                    <div className="flex flex-wrap items-start justify-between gap-2">
                        <div className="min-w-0">
                            <p className="text-[12px] font-medium uppercase tracking-wide text-on-surface-variant dark:text-slate-400">
                                {T.ORDER} <span className="font-mono">{loan.id}</span> · {T.BOOKS(loan.bookCount ?? 1)}
                            </p>
                            <div className="mt-1">
                                <TitleLine loan={loan} />
                            </div>
                        </div>
                        <LoanStatusBadge status={status} />
                    </div>

                    <div className="mt-4 max-w-xl">
                        <Timeline loan={loan} pickedUp={pickedUp} />
                    </div>
                </div>
            </div>

            <div className="mt-4 flex flex-col gap-3 border-t border-outline-variant/20 pt-4 dark:border-slate-800 sm:flex-row sm:items-center sm:justify-between">
                <div className="text-[13px] text-on-surface-variant dark:text-slate-400">
                    {hint}
                    {status === "overdue" && lateFee > 0 && (
                        <span className="ml-2">
                            {T.LATE_FEE} <strong className="text-error">{formatMoney(lateFee)}</strong>
                        </span>
                    )}
                </div>
                <div className="flex shrink-0 gap-2">
                    {(status === "pending" || status === "ready") && (
                        <button
                            type="button"
                            onClick={() => onCancel(loan.id)}
                            className="rounded-lg border border-error/50 px-4 py-2 text-[13px] font-medium text-error hover:bg-error/5"
                        >
                            {T.CANCEL}
                        </button>
                    )}
                    {canRenew && (
                        <Link
                            href={`/lich-su/${loan.id}/gia-han`}
                            className="hover:bg-primary-800 rounded-lg bg-primary-700 px-4 py-2 text-[13px] font-medium text-white"
                        >
                            {T.RENEW}
                        </Link>
                    )}
                    <Link
                        href={`/lich-su/${loan.id}`}
                        className="inline-flex items-center gap-1 rounded-lg border border-outline-variant/50 px-4 py-2 text-[13px] font-medium text-on-surface hover:border-primary-700 hover:text-primary-700 dark:border-slate-700 dark:text-white"
                    >
                        {T.DETAIL}
                        <MaterialIcon name="arrow_forward" className="text-[16px]" />
                    </Link>
                </div>
            </div>
        </article>
    );
}
