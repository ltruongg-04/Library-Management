"use client";

import { useCallback, useEffect, useMemo, useState } from "react";
import Link from "next/link";
import { toast } from "sonner";
import { MaterialIcon } from "@/components/base/material-icon";
import Breadcrumb from "@/components/features/book-detail/Breadcrumb";
import { ActiveLoanCard } from "@/components/features/history/ActiveLoanCard";
import { FinishedLoanRow } from "@/components/features/history/FinishedLoanRow";
import { DUE_SOON_DAYS, type LoanTab, daysFromToday, getLoanStatus, getLoanTab, isActive, parseDate } from "@/components/features/history/loanStatus";
import { Skeleton } from "@/components/ui/skeleton";
import { UI_TEXT } from "@/constants/ui-text";
import { MY_BOOKS_PAGE } from "@/constants/ui-text/public/my-books";
import { API_ERRORS, API_SUCCESS } from "@/constants/ui-text/shared/api";
import { cancelBorrowOrder, getBorrowHistory } from "@/services/borrow";
import type { BorrowHistoryResponseDto } from "@/types/borrow";

const T = MY_BOOKS_PAGE.HISTORY;
const FINISHED_PAGE_SIZE = 10;

const TABS: { key: LoanTab; label: string }[] = [
    { key: "all", label: T.TABS.ALL },
    { key: "waiting", label: T.TABS.WAITING },
    { key: "borrowing", label: T.TABS.BORROWING },
    { key: "overdue", label: T.TABS.OVERDUE },
    { key: "returned", label: T.TABS.RETURNED },
    { key: "cancelled", label: T.TABS.CANCELLED },
];

const time = (d: Date | null) => d?.getTime() ?? 0;

export default function MyBooksPage() {
    const [loans, setLoans] = useState<BorrowHistoryResponseDto[]>([]);
    const [loading, setLoading] = useState(true);
    const [tab, setTab] = useState<LoanTab>("all");
    const [showDateFilter, setShowDateFilter] = useState(false);
    const [dateFrom, setDateFrom] = useState("");
    const [dateTo, setDateTo] = useState("");
    const [finishedPage, setFinishedPage] = useState(1);

    const fetchLoans = useCallback(async () => {
        try {
            setLoading(true);
            const response = await getBorrowHistory();
            setLoans(response.success && response.data ? response.data : []);
        } catch {
            setLoans([]);
        } finally {
            setLoading(false);
        }
    }, []);

    useEffect(() => {
        fetchLoans();
    }, [fetchLoans]);

    useEffect(() => setFinishedPage(1), [tab, dateFrom, dateTo]);

    const handleCancel = async (orderCode: string) => {
        if (!window.confirm(UI_TEXT.RECENT.TEXT_1)) return;
        try {
            const res = await cancelBorrowOrder(orderCode);
            if (res.success) {
                setLoans((prev) => prev.map((l) => (l.id === orderCode ? { ...l, status: "cancelled" } : l)));
                toast.success(API_SUCCESS.HOLD_CANCEL_SUCCESS);
            } else {
                toast.error(res.message || API_ERRORS.HOLD_CANCEL_FAILED);
            }
        } catch (error: any) {
            toast.error(error.response?.data?.message || API_ERRORS.HOLD_CANCEL_FAILED);
        }
    };

    // Lọc theo khoảng ngày mượn (áp dụng cho mọi tab)
    const dateFiltered = useMemo(() => {
        if (!dateFrom && !dateTo) return loans;
        const from = dateFrom ? new Date(dateFrom) : null;
        const to = dateTo ? new Date(dateTo) : null;
        if (to) to.setHours(23, 59, 59, 999);
        return loans.filter((l) => {
            const d = parseDate(l.borrowDate || l.orderDate);
            if (!d) return true;
            return (!from || d >= from) && (!to || d <= to);
        });
    }, [loans, dateFrom, dateTo]);

    const counts = useMemo(() => {
        const c: Record<LoanTab, number> = { all: dateFiltered.length, waiting: 0, borrowing: 0, overdue: 0, returned: 0, cancelled: 0 };
        dateFiltered.forEach((l) => c[getLoanTab(getLoanStatus(l))]++);
        return c;
    }, [dateFiltered]);

    const visible = tab === "all" ? dateFiltered : dateFiltered.filter((l) => getLoanTab(getLoanStatus(l)) === tab);

    // Đang hiệu lực: quá hạn lên đầu, sau đó theo hạn trả / ngày hẹn nhận gần nhất
    const active = visible
        .filter((l) => isActive(getLoanStatus(l)))
        .sort((a, b) => {
            const ao = getLoanStatus(a) === "overdue" ? 0 : 1;
            const bo = getLoanStatus(b) === "overdue" ? 0 : 1;
            if (ao !== bo) return ao - bo;
            return time(parseDate(a.dueDate || a.pickupDate)) - time(parseDate(b.dueDate || b.pickupDate));
        });

    // Đã kết thúc: mới nhất lên đầu
    const finished = visible
        .filter((l) => !isActive(getLoanStatus(l)))
        .sort(
            (a, b) => time(parseDate(b.actualReturnDate || b.orderDate || b.borrowDate)) - time(parseDate(a.actualReturnDate || a.orderDate || a.borrowDate)),
        );
    const finishedPages = Math.max(1, Math.ceil(finished.length / FINISHED_PAGE_SIZE));
    const finishedShown = finished.slice((finishedPage - 1) * FINISHED_PAGE_SIZE, finishedPage * FINISHED_PAGE_SIZE);

    // Cảnh báo dựa trên toàn bộ lịch sử, không phụ thuộc bộ lọc
    const overdueCount = loans.filter((l) => getLoanStatus(l) === "overdue").length;
    const dueSoonCount = loans.filter((l) => {
        if (getLoanStatus(l) !== "borrowed") return false;
        const due = parseDate(l.dueDate);
        return !!due && daysFromToday(due) <= DUE_SOON_DAYS;
    }).length;

    const breadcrumbItems = [{ label: MY_BOOKS_PAGE.BREADCRUMB_ACCOUNT, href: "/profile" }, { label: MY_BOOKS_PAGE.TITLE }];

    return (
        <div className="mx-auto w-full max-w-5xl px-4 pb-16 pt-6 md:px-6">
            <Breadcrumb items={breadcrumbItems} />
            <h1 className="text-2xl font-bold text-on-surface dark:text-white md:text-3xl">{MY_BOOKS_PAGE.TITLE}</h1>

            {loading ? (
                <div className="mt-6 space-y-4">
                    <Skeleton className="h-10 w-full rounded-xl" />
                    {Array.from({ length: 3 }).map((_, i) => (
                        <Skeleton key={i} className="h-40 w-full rounded-2xl" />
                    ))}
                </div>
            ) : loans.length === 0 ? (
                /* Chưa từng mượn */
                <div className="mx-auto flex max-w-md flex-col items-center py-20 text-center">
                    <div className="mb-6 flex h-28 w-28 items-center justify-center rounded-full bg-surface-container dark:bg-slate-800">
                        <MaterialIcon name="auto_stories" className="text-[56px] text-outline" />
                    </div>
                    <h2 className="text-lg font-semibold text-on-surface dark:text-white">{MY_BOOKS_PAGE.EMPTY_STATE.HEADING}</h2>
                    <p className="mt-2 text-sm text-on-surface-variant dark:text-slate-400">{MY_BOOKS_PAGE.EMPTY_STATE.DESC}</p>
                    <Link href="/sach" className="hover:bg-primary-800 mt-6 rounded-lg bg-primary-700 px-5 py-2.5 text-sm font-medium text-white">
                        {MY_BOOKS_PAGE.EMPTY_STATE.BROWSE_BUTTON}
                    </Link>
                </div>
            ) : (
                <>
                    {/* Cảnh báo */}
                    {(overdueCount > 0 || dueSoonCount > 0) && (
                        <div className="mt-5 space-y-2">
                            {overdueCount > 0 && (
                                <p className="flex items-start gap-2 rounded-xl bg-error/10 px-4 py-3 text-[14px] text-error">
                                    <MaterialIcon name="error" className="text-[20px]" />
                                    {T.ALERT_OVERDUE(overdueCount)}
                                </p>
                            )}
                            {dueSoonCount > 0 && (
                                <p className="flex items-start gap-2 rounded-xl bg-amber-100 px-4 py-3 text-[14px] text-amber-800 dark:bg-amber-900/30 dark:text-amber-300">
                                    <MaterialIcon name="schedule" className="text-[20px]" />
                                    {T.ALERT_DUE_SOON(dueSoonCount)}
                                </p>
                            )}
                        </div>
                    )}

                    {/* Tab trạng thái + lọc ngày */}
                    <div className="mt-6 flex flex-col gap-3 border-b border-outline-variant/30 dark:border-slate-800 md:flex-row md:items-end md:justify-between">
                        <div className="hide-scrollbar -mb-px flex gap-1 overflow-x-auto" role="tablist">
                            {TABS.map((t) => {
                                const selected = tab === t.key;
                                return (
                                    <button
                                        key={t.key}
                                        type="button"
                                        role="tab"
                                        aria-selected={selected}
                                        onClick={() => setTab(t.key)}
                                        className={`flex shrink-0 items-center gap-1.5 border-b-2 px-3 pb-2.5 pt-1 text-[14px] transition-colors ${
                                            selected
                                                ? "border-primary-700 font-semibold text-primary-700 dark:border-primary-300 dark:text-primary-300"
                                                : "border-transparent text-on-surface-variant hover:text-on-surface dark:text-slate-400 dark:hover:text-white"
                                        }`}
                                    >
                                        {t.label}
                                        <span
                                            className={`rounded-full px-1.5 text-[12px] ${
                                                selected
                                                    ? "bg-primary-700 text-white dark:bg-primary-300 dark:text-slate-900"
                                                    : t.key === "overdue" && counts.overdue > 0
                                                      ? "bg-error text-white"
                                                      : "bg-surface-container-high text-on-surface-variant dark:bg-slate-800 dark:text-slate-400"
                                            }`}
                                        >
                                            {counts[t.key]}
                                        </span>
                                    </button>
                                );
                            })}
                        </div>
                        <button
                            type="button"
                            onClick={() => setShowDateFilter((v) => !v)}
                            className={`mb-2 inline-flex shrink-0 items-center gap-1.5 self-start rounded-lg px-3 py-1.5 text-[13px] font-medium md:self-auto ${
                                dateFrom || dateTo
                                    ? "bg-primary-700/10 text-primary-700 dark:text-primary-300"
                                    : "text-on-surface-variant hover:bg-surface-container-low dark:text-slate-400"
                            }`}
                        >
                            <MaterialIcon name="date_range" className="text-[18px]" />
                            {T.DATE_FILTER}
                        </button>
                    </div>

                    {showDateFilter && (
                        <div className="mt-3 flex flex-wrap items-center gap-2 text-[13px] text-on-surface-variant dark:text-slate-400">
                            {T.DATE_FROM}
                            <input
                                type="date"
                                value={dateFrom}
                                onChange={(e) => setDateFrom(e.target.value)}
                                className="rounded-lg border border-outline-variant/40 bg-surface-container-lowest px-2 py-1.5 text-on-surface dark:border-slate-700 dark:bg-slate-900 dark:text-white"
                            />
                            {T.DATE_TO}
                            <input
                                type="date"
                                value={dateTo}
                                onChange={(e) => setDateTo(e.target.value)}
                                className="rounded-lg border border-outline-variant/40 bg-surface-container-lowest px-2 py-1.5 text-on-surface dark:border-slate-700 dark:bg-slate-900 dark:text-white"
                            />
                            {(dateFrom || dateTo) && (
                                <button
                                    type="button"
                                    onClick={() => {
                                        setDateFrom("");
                                        setDateTo("");
                                    }}
                                    className="ml-1 underline underline-offset-4 hover:text-primary-700"
                                >
                                    {T.DATE_CLEAR}
                                </button>
                            )}
                        </div>
                    )}

                    {visible.length === 0 ? (
                        <div className="py-16 text-center">
                            <MaterialIcon name="filter_alt_off" className="text-[48px] text-outline" />
                            <h2 className="mt-3 font-semibold text-on-surface dark:text-white">{MY_BOOKS_PAGE.FILTER_EMPTY_STATE.HEADING}</h2>
                            <p className="mt-1 text-sm text-on-surface-variant dark:text-slate-400">{MY_BOOKS_PAGE.FILTER_EMPTY_STATE.DESC}</p>
                        </div>
                    ) : (
                        <>
                            {active.length > 0 && (
                                <section className="mt-6">
                                    <h2 className="mb-3 text-[13px] font-semibold uppercase tracking-wider text-on-surface-variant dark:text-slate-400">
                                        {T.SECTION_ACTIVE} ({active.length})
                                    </h2>
                                    <div className="space-y-4">
                                        {active.map((loan) => (
                                            <ActiveLoanCard key={loan.id} loan={loan} onCancel={handleCancel} />
                                        ))}
                                    </div>
                                </section>
                            )}

                            {finished.length > 0 && (
                                <section className="mt-8">
                                    <h2 className="mb-3 text-[13px] font-semibold uppercase tracking-wider text-on-surface-variant dark:text-slate-400">
                                        {T.SECTION_FINISHED} ({finished.length})
                                    </h2>
                                    <ul className="divide-y divide-outline-variant/20 overflow-hidden rounded-2xl border border-outline-variant/30 bg-surface-container-lowest dark:divide-slate-800 dark:border-slate-800 dark:bg-slate-900">
                                        {finishedShown.map((loan) => (
                                            <FinishedLoanRow key={loan.id} loan={loan} />
                                        ))}
                                    </ul>
                                    {finishedPages > 1 && (
                                        <div className="mt-4 flex items-center justify-center gap-3">
                                            <button
                                                type="button"
                                                onClick={() => setFinishedPage((p) => Math.max(1, p - 1))}
                                                disabled={finishedPage === 1}
                                                className="flex h-9 w-9 items-center justify-center rounded-full border border-outline-variant text-on-surface disabled:opacity-40 dark:border-slate-700 dark:text-white"
                                            >
                                                <MaterialIcon name="chevron_left" />
                                            </button>
                                            <span className="text-sm text-on-surface-variant dark:text-slate-400">
                                                {MY_BOOKS_PAGE.PAGINATION_PAGE} {finishedPage} / {finishedPages}
                                            </span>
                                            <button
                                                type="button"
                                                onClick={() => setFinishedPage((p) => Math.min(finishedPages, p + 1))}
                                                disabled={finishedPage === finishedPages}
                                                className="flex h-9 w-9 items-center justify-center rounded-full border border-outline-variant text-on-surface disabled:opacity-40 dark:border-slate-700 dark:text-white"
                                            >
                                                <MaterialIcon name="chevron_right" />
                                            </button>
                                        </div>
                                    )}
                                </section>
                            )}
                        </>
                    )}
                </>
            )}
        </div>
    );
}
