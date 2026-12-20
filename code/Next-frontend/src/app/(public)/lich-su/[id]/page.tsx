"use client";

import type { ReactNode } from "react";
import { useCallback, useEffect, useState } from "react";
import Link from "next/link";
import { useParams } from "next/navigation";
import { toast } from "sonner";
import { MaterialIcon } from "@/components/base/material-icon";
import { LoanDetailView } from "@/components/features/history/detail/LoanDetailView";
import { Skeleton } from "@/components/ui/skeleton";
import { UI_TEXT } from "@/constants/ui-text";
import { MY_BOOKS_PAGE } from "@/constants/ui-text/public/my-books";
import { API_ERRORS, API_SUCCESS } from "@/constants/ui-text/shared/api";
import { cancelBorrowOrder, getBorrowOrderDetail } from "@/services/borrow";
import type { BorrowOrderDetailResponseDto } from "@/types/borrow";

function PageShell({ children }: { children: ReactNode }) {
    return <div className="mx-auto w-full max-w-6xl flex-grow px-4 py-8 md:px-6">{children}</div>;
}

export default function LoanDetailPage() {
    const params = useParams();
    const id = params?.id as string;
    const [loan, setLoan] = useState<BorrowOrderDetailResponseDto | null>(null);
    const [loading, setLoading] = useState(true);
    const [error, setError] = useState<string | null>(null);
    const [needLogin, setNeedLogin] = useState(false);
    const [cancelling, setCancelling] = useState(false);

    /** silent = tải lại ngầm (sau khi hủy phiếu) mà không hiện lại khung chờ tải. */
    const fetchDetail = useCallback(
        async (silent = false) => {
            try {
                if (!silent) setLoading(true);
                const response = await getBorrowOrderDetail(id);
                if (response.success && response.data) {
                    setLoan(response.data);
                    setError(null);
                } else {
                    setError(response.message || API_ERRORS.FETCH_DETAIL_ERROR);
                }
            } catch (err: any) {
                // Lấy thông báo tiếng Việt từ back-end thay vì "Request failed with status code 404" của axios
                if (err?.response?.status === 401) setNeedLogin(true);
                setError(err?.response?.data?.message || API_ERRORS.FETCH_DETAIL_ERROR);
            } finally {
                if (!silent) setLoading(false);
            }
        },
        [id],
    );

    useEffect(() => {
        if (id) fetchDetail();
    }, [id, fetchDetail]);

    if (loading) {
        return (
            <PageShell>
                <Skeleton className="h-5 w-40" />
                <Skeleton className="mt-6 h-9 w-72" />
                <Skeleton className="mt-3 h-5 w-96 max-w-full" />
                <div className="mt-8 grid gap-6 lg:grid-cols-[minmax(0,1fr)_340px]">
                    <Skeleton className="h-96 rounded-2xl" />
                    <Skeleton className="h-72 rounded-2xl" />
                </div>
            </PageShell>
        );
    }

    if (error || !loan) {
        return (
            <PageShell>
                <div className="flex flex-col items-center justify-center py-24 text-center">
                    <MaterialIcon name="error_outline" className="mb-4 text-6xl text-outline" />
                    <p className="text-[15px] text-on-surface-variant dark:text-slate-400">
                        {needLogin ? MY_BOOKS_PAGE.DETAIL.LOGIN_REQUIRED : error || API_ERRORS.NOT_FOUND_LOAN}
                    </p>
                    {needLogin ? (
                        <Link href="/login" className="hover:bg-primary-800 mt-4 rounded-lg bg-primary-700 px-5 py-2 text-[14px] font-medium text-white">
                            {MY_BOOKS_PAGE.DETAIL.LOGIN}
                        </Link>
                    ) : (
                        <Link href="/lich-su" className="mt-4 text-primary-700 hover:underline dark:text-primary-300">
                            {UI_TEXT.PUBLIC_LAYOUT.MY_HISTORY}
                        </Link>
                    )}
                </div>
            </PageShell>
        );
    }

    const handleCancel = async () => {
        if (!loan || !window.confirm(MY_BOOKS_PAGE.DETAIL.CANCEL_CONFIRM)) return;
        setCancelling(true);
        try {
            const res = await cancelBorrowOrder(loan.id);
            if (res.success) {
                toast.success(API_SUCCESS.HOLD_CANCEL_SUCCESS);
                await fetchDetail(true);
            } else {
                toast.error(res.message || API_ERRORS.HOLD_CANCEL_FAILED);
            }
        } catch (err: any) {
            toast.error(err?.response?.data?.message || API_ERRORS.HOLD_CANCEL_FAILED);
        } finally {
            setCancelling(false);
        }
    };

    return (
        <PageShell>
            <LoanDetailView loan={loan} onCancel={handleCancel} cancelling={cancelling} />
        </PageShell>
    );
}
