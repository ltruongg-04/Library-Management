"use client";

import type { ReactNode } from "react";
import { useState } from "react";
import Link from "next/link";
import { useRouter } from "next/navigation";
import { MaterialIcon } from "@/components/base/material-icon";
import { UI_TEXT } from "@/constants/ui-text";
import { MY_BOOKS_PAGE } from "@/constants/ui-text/public/my-books";
import type { BorrowOrderDetailResponseDto } from "@/types/borrow";
import { LoanStatusBadge } from "../LoanStatusBadge";
import { DUE_SOON_DAYS, daysFromToday, getLoanStatus, parseDate } from "../loanStatus";
import { LoanBookItem } from "./LoanBookItem";
import { LoanPaymentCard } from "./LoanPaymentCard";
import { LoanTimeline } from "./LoanTimeline";

const T = MY_BOOKS_PAGE.DETAIL;
const H = MY_BOOKS_PAGE.HISTORY;
/** Dùng khi back-end chưa trả về maxExtensions (bản cũ). */
const DEFAULT_MAX_RENEWALS = 2;

const card = "rounded-2xl border border-outline-variant/30 bg-surface-container-lowest p-5 shadow-sm dark:border-slate-800 dark:bg-slate-900";

interface LoanDetailViewProps {
    loan: BorrowOrderDetailResponseDto;
    onCancel: () => void;
    cancelling?: boolean;
}

export function LoanDetailView({ loan, onCancel, cancelling = false }: LoanDetailViewProps) {
    const router = useRouter();
    const [showLimitModal, setShowLimitModal] = useState(false);

    const status = getLoanStatus({ status: loan.status, dueDate: loan.dueDateIso ?? "" });
    const due = parseDate(loan.dueDateIso);
    const daysLeft = due ? daysFromToday(due) : null;
    const renewals = loan.extensionCount ?? 0;
    // Số lần gia hạn tối đa do admin cấu hình trong chính sách mượn
    const maxRenewals = loan.maxExtensions ?? DEFAULT_MAX_RENEWALS;
    // Back-end chỉ cho gia hạn phiếu BORROWED/OVERDUE, phiếu trả một phần không gia hạn được
    const canRenew = status === "borrowed" || status === "overdue";
    // Back-end cho hủy cả khi phiếu đang chờ duyệt lẫn khi sách đã sẵn sàng chờ lấy
    const canCancel = status === "pending" || status === "ready";

    const handleRenew = () => {
        if (renewals >= maxRenewals) setShowLimitModal(true);
        else router.push(`/lich-su/${loan.id}/gia-han`);
    };

    // Một dòng tóm tắt: phiếu đang ở đâu và người đọc cần làm gì
    let summary: ReactNode;
    if (status === "pending") summary = H.HINT_PENDING;
    else if (status === "ready") summary = H.HINT_READY(loan.pickupDate ?? null);
    else if (status === "pending_renewal") summary = H.HINT_PENDING_RENEWAL;
    else if (status === "returned") summary = T.RETURNED_ON(loan.actualReturnDate || "—");
    else if (status === "cancelled") summary = T.CANCELLED;
    else if (status === "rejected") summary = T.REJECTED;
    else {
        // borrowed, overdue hoặc partially_returned
        const overdue = status === "overdue" || (daysLeft !== null && daysLeft < 0);
        const tone = overdue
            ? "text-error"
            : daysLeft !== null && daysLeft <= DUE_SOON_DAYS
              ? "text-amber-600 dark:text-amber-400"
              : "text-on-surface dark:text-white";
        summary = (
            <>
                <span className={`font-semibold ${tone}`}>{overdue ? H.OVERDUE_DAYS(loan.overdueDays || -(daysLeft ?? 0)) : H.DAYS_LEFT(daysLeft ?? 0)}</span>
                {" · "}
                {T.SUMMARY_DUE} {loan.dueDate}
                {renewals > 0 && <> · {T.RENEWED_OF(renewals, maxRenewals)}</>}
            </>
        );
    }

    return (
        <>
            <Link
                href="/lich-su"
                className="inline-flex items-center gap-1 text-[14px] text-on-surface-variant hover:text-primary-700 dark:text-slate-400 print:hidden"
            >
                <MaterialIcon name="arrow_back" className="text-[18px]" />
                {T.BACK}
            </Link>

            {/* Phần đầu: mã phiếu, trạng thái, tóm tắt và một hành động chính */}
            <header className="mt-4 flex flex-col gap-4 md:flex-row md:items-end md:justify-between">
                <div className="min-w-0">
                    <div className="flex flex-wrap items-center gap-3">
                        <h1 className="text-[28px] font-bold leading-tight text-on-surface dark:text-white">
                            {T.TITLE} {loan.id}
                        </h1>
                        <LoanStatusBadge status={status} />
                    </div>
                    <p className="mt-2 text-[14px] text-on-surface-variant dark:text-slate-400">{summary}</p>
                </div>

                <div className="flex shrink-0 flex-wrap gap-2 print:hidden">
                    {canCancel && (
                        <button
                            type="button"
                            onClick={onCancel}
                            disabled={cancelling}
                            className="rounded-lg border border-error/50 px-5 py-2.5 text-[14px] font-medium text-error hover:bg-error/5 disabled:opacity-50"
                        >
                            {T.CANCEL}
                        </button>
                    )}
                    {canRenew && (
                        <button
                            type="button"
                            onClick={handleRenew}
                            className="hover:bg-primary-800 inline-flex items-center gap-2 rounded-lg bg-primary-700 px-5 py-2.5 text-[14px] font-medium text-white"
                        >
                            <MaterialIcon name="autorenew" className="text-[18px]" />
                            {T.RENEW}
                            <span className="font-normal text-white/80">({T.RENEW_LEFT(Math.max(0, maxRenewals - renewals))})</span>
                        </button>
                    )}
                    {status === "returned" && (
                        <button
                            type="button"
                            onClick={() => window.print()}
                            className="inline-flex items-center gap-2 rounded-lg border border-outline-variant/60 px-5 py-2.5 text-[14px] font-medium text-on-surface hover:border-primary-700 hover:text-primary-700 dark:border-slate-700 dark:text-white"
                        >
                            <MaterialIcon name="print" className="text-[18px]" />
                            {T.PRINT}
                        </button>
                    )}
                </div>
            </header>

            <div className="mt-8 grid items-start gap-6 lg:grid-cols-[minmax(0,1fr)_340px]">
                <div className="flex flex-col gap-6">
                    <section className={card}>
                        <h2 className="mb-5 text-[16px] font-semibold text-on-surface dark:text-white">{T.PROGRESS}</h2>
                        <LoanTimeline loan={loan} status={status} />
                    </section>

                    <section className={card}>
                        <h2 className="mb-4 text-[16px] font-semibold text-on-surface dark:text-white">{T.BOOKS(loan.books.length)}</h2>
                        <ul className="divide-y divide-outline-variant/20 dark:divide-slate-800">
                            {loan.books.map((book, i) => (
                                <LoanBookItem key={`${book.barcode ?? book.title}-${i}`} book={book} />
                            ))}
                        </ul>
                    </section>
                </div>

                <aside className="flex flex-col gap-6 lg:sticky lg:top-24">
                    <LoanPaymentCard loan={loan} status={status} />

                    <section className={card}>
                        <h2 className="mb-3 text-[13px] font-medium uppercase tracking-wide text-on-surface-variant dark:text-slate-400">{T.BORROWER}</h2>
                        <p className="text-[15px] font-semibold text-on-surface dark:text-white">{loan.customerName}</p>
                        {loan.customerPhone && <p className="mt-0.5 font-mono text-[13px] text-on-surface-variant dark:text-slate-400">{loan.customerPhone}</p>}
                    </section>

                    <section className="rounded-2xl bg-surface-container-low p-5 dark:bg-slate-800/60 print:hidden">
                        <p className="text-[14px] font-semibold text-on-surface dark:text-white">{T.HELP_TITLE}</p>
                        <p className="mt-1 text-[13px] text-on-surface-variant dark:text-slate-400">{T.HELP_DESC}</p>
                        <Link
                            href="/lien-he"
                            className="mt-3 inline-flex items-center gap-1 text-[14px] font-medium text-primary-700 hover:underline dark:text-primary-300"
                        >
                            {T.HELP_LINK}
                            <MaterialIcon name="arrow_forward" className="text-[16px]" />
                        </Link>
                    </section>
                </aside>
            </div>

            {showLimitModal && (
                <div className="fixed inset-0 z-50 flex items-center justify-center bg-black/50 p-4 backdrop-blur-sm">
                    <div className="w-full max-w-sm rounded-2xl bg-surface-container-lowest p-6 shadow-xl dark:bg-slate-800">
                        <div className="mb-4 flex items-center gap-3 text-error">
                            <MaterialIcon name="error" className="text-3xl" />
                            <h2 className="text-[18px] font-bold">{UI_TEXT.BORROW.LOAN_DETAIL.LIMIT_MODAL_TITLE}</h2>
                        </div>
                        <p className="mb-6 text-[14px] text-on-surface-variant dark:text-slate-300">{T.LIMIT_DESC(maxRenewals)}</p>
                        <div className="flex justify-end">
                            <button
                                type="button"
                                onClick={() => setShowLimitModal(false)}
                                className="hover:bg-primary-800 rounded-lg bg-primary-700 px-6 py-2 text-[14px] font-medium text-white"
                            >
                                {UI_TEXT.BORROW.LOAN_DETAIL.LIMIT_MODAL_ACKNOWLEDGE}
                            </button>
                        </div>
                    </div>
                </div>
            )}
        </>
    );
}
