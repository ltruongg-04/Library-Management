"use client";

import Link from "next/link";
import { MaterialIcon } from "@/components/base/material-icon";
import { MY_BOOKS_PAGE } from "@/constants/ui-text/public/my-books";
import type { BorrowHistoryResponseDto } from "@/types/borrow";
import { CoverStack } from "./ActiveLoanCard";
import { formatMoney, getLoanStatus } from "./loanStatus";

const T = MY_BOOKS_PAGE.HISTORY;

export function FinishedLoanRow({ loan }: { loan: BorrowHistoryResponseDto }) {
    const status = getLoanStatus(loan);
    const titles = loan.bookTitles?.length ? loan.bookTitles : [loan.title];
    const lateFee = loan.lateFeeAmount ?? 0;

    return (
        <li>
            <Link
                href={`/lich-su/${loan.id}`}
                className="group flex items-center gap-4 px-4 py-3 transition-colors hover:bg-surface-container-low dark:hover:bg-slate-800/60"
            >
                <CoverStack loan={loan} size="sm" />
                <div className="min-w-0 flex-1">
                    <p className="line-clamp-1 text-[14px] font-medium text-on-surface group-hover:text-primary-700 dark:text-white">
                        {titles[0]}
                        {titles.length > 1 && (
                            <span className="font-normal text-on-surface-variant dark:text-slate-400"> {T.MORE_TITLES(titles.length - 1)}</span>
                        )}
                    </p>
                    <p className="mt-0.5 text-[12px] text-on-surface-variant dark:text-slate-400">
                        <span className="font-mono">{loan.id}</span>
                        {" · "}
                        {status === "returned" ? (
                            <>
                                {T.RETURNED_ON} {loan.actualReturnDate || "—"} · {T.DEPOSIT_RETURNED} {loan.depositReturn || loan.deposit}
                                {lateFee > 0 && <span className="text-error"> · {formatMoney(lateFee)}</span>}
                            </>
                        ) : (
                            <>
                                {status === "rejected" ? T.REJECTED_LABEL : T.CANCELLED_LABEL} · {loan.orderDate || loan.borrowDate}
                            </>
                        )}
                    </p>
                </div>
                <MaterialIcon name="chevron_right" className="shrink-0 text-on-surface-variant group-hover:text-primary-700 dark:text-slate-500" />
            </Link>
        </li>
    );
}
