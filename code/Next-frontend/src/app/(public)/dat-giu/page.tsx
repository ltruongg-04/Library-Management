"use client";

import { useCallback, useEffect, useState } from "react";
import Image from "next/image";
import Link from "next/link";
import { useRouter } from "next/navigation";
import { toast } from "sonner";
import { MaterialIcon } from "@/components/base/material-icon";
import Breadcrumb from "@/components/features/book-detail/Breadcrumb";
import { Skeleton } from "@/components/ui/skeleton";
import { MY_RESERVATIONS_PAGE as T } from "@/constants/ui-text/public/reservations";
import { useAuth } from "@/providers/auth";
import { type ReservationResponse, reservationService } from "@/services/reservation";

const ACTIVE_STATUSES = ["PENDING", "NOTIFIED"];

const STATUS_STYLE: Record<string, string> = {
    PENDING: "bg-amber-100 text-amber-800 dark:bg-amber-900/30 dark:text-amber-300",
    NOTIFIED: "bg-emerald-100 text-emerald-800 dark:bg-emerald-900/30 dark:text-emerald-300",
    COMPLETED: "bg-surface-container-high text-on-surface-variant dark:bg-slate-800 dark:text-slate-300",
    CANCELLED: "bg-surface-container-high text-on-surface-variant dark:bg-slate-800 dark:text-slate-300",
    EXPIRED: "bg-error/10 text-error",
};

const formatDate = (value?: string | null) => (value ? new Date(value).toLocaleDateString("vi-VN") : "");

/** CN-DG05, Use case 2.6.10: độc giả theo dõi lượt đặt giữ, vị trí trong hàng đợi và hạn giữ sách. */
export default function MyReservationsPage() {
    const router = useRouter();
    const { isAuthenticated } = useAuth();
    const [reservations, setReservations] = useState<ReservationResponse[]>([]);
    const [loading, setLoading] = useState(true);
    const [cancellingId, setCancellingId] = useState<number | null>(null);

    const fetchReservations = useCallback(async () => {
        try {
            setLoading(true);
            const res = await reservationService.getMyReservations(0, 100);
            setReservations(res.content);
        } catch {
            toast.error(T.LOAD_FAILED);
            setReservations([]);
        } finally {
            setLoading(false);
        }
    }, []);

    useEffect(() => {
        if (isAuthenticated === false) {
            router.push("/login");
        } else if (isAuthenticated) {
            fetchReservations();
        }
    }, [isAuthenticated, router, fetchReservations]);

    const handleCancel = async (reservation: ReservationResponse) => {
        const message = reservation.status === "NOTIFIED" ? T.CONFIRM_CANCEL_NOTIFIED : T.CONFIRM_CANCEL;
        if (!window.confirm(message)) return;
        setCancellingId(reservation.id);
        try {
            await reservationService.cancelReservation(reservation.id);
            toast.success(T.CANCEL_SUCCESS);
            await fetchReservations();
        } catch (error: any) {
            toast.error(error.response?.data?.message || T.CANCEL_FAILED);
        } finally {
            setCancellingId(null);
        }
    };

    const active = reservations.filter((r) => ACTIVE_STATUSES.includes(r.status));
    const finished = reservations.filter((r) => !ACTIVE_STATUSES.includes(r.status));

    const renderItem = (r: ReservationResponse) => {
        const isActive = ACTIVE_STATUSES.includes(r.status);
        return (
            <li
                key={r.id}
                className="flex gap-4 rounded-2xl border border-outline-variant/30 bg-surface-container-lowest p-4 dark:border-slate-800 dark:bg-slate-900"
            >
                <Link href={`/sach/${r.bookId}`} className="relative h-24 w-16 shrink-0 overflow-hidden rounded-md bg-surface-container dark:bg-slate-800">
                    {r.coverImage ? (
                        <Image src={r.coverImage} alt="" fill sizes="64px" className="object-cover" unoptimized />
                    ) : (
                        <MaterialIcon name="menu_book" className="absolute inset-0 m-auto h-fit w-fit text-[28px] text-outline" />
                    )}
                </Link>
                <div className="flex min-w-0 flex-1 flex-col gap-1.5">
                    <div className="flex flex-wrap items-start justify-between gap-2">
                        <Link href={`/sach/${r.bookId}`} className="font-semibold text-on-surface hover:text-primary-700 dark:text-white">
                            {r.bookTitle}
                        </Link>
                        <span className={`rounded-full px-2.5 py-0.5 text-[12px] font-medium ${STATUS_STYLE[r.status] ?? STATUS_STYLE.CANCELLED}`}>
                            {T.STATUS[r.status] ?? r.status}
                        </span>
                    </div>
                    <p className="text-[13px] text-on-surface-variant dark:text-slate-400">
                        {T.RESERVED_AT}
                        {formatDate(r.reservationDate)}
                    </p>
                    {r.status === "PENDING" && r.queuePosition > 0 && (
                        <p className="text-[14px] text-on-surface dark:text-slate-200">{T.QUEUE_POSITION(r.queuePosition)}</p>
                    )}
                    {r.status === "NOTIFIED" && r.holdUntil && (
                        <p className="text-[14px] font-medium text-emerald-700 dark:text-emerald-300">
                            {T.HOLD_UNTIL}
                            {formatDate(r.holdUntil)}
                        </p>
                    )}
                    {isActive && (
                        <div className="mt-1 flex flex-wrap gap-2">
                            {r.status === "NOTIFIED" && (
                                <Link
                                    href={`/sach/${r.bookId}/muon`}
                                    className="hover:bg-primary-800 inline-flex items-center gap-1.5 rounded-lg bg-primary-700 px-3 py-1.5 text-[13px] font-medium text-white"
                                >
                                    <MaterialIcon name="book" className="text-[18px]" />
                                    {T.BTN_BORROW}
                                </Link>
                            )}
                            <button
                                type="button"
                                onClick={() => handleCancel(r)}
                                disabled={cancellingId === r.id}
                                className="inline-flex items-center gap-1.5 rounded-lg border border-error/60 px-3 py-1.5 text-[13px] font-medium text-error hover:bg-error/10 disabled:cursor-not-allowed disabled:opacity-50"
                            >
                                <MaterialIcon name="cancel" className="text-[18px]" />
                                {T.BTN_CANCEL}
                            </button>
                        </div>
                    )}
                </div>
            </li>
        );
    };

    return (
        <div className="mx-auto w-full max-w-5xl px-4 pb-16 pt-6 md:px-6">
            <Breadcrumb items={[{ label: T.BREADCRUMB_ACCOUNT, href: "/profile" }, { label: T.TITLE }]} />
            <h1 className="text-2xl font-bold text-on-surface dark:text-white md:text-3xl">{T.TITLE}</h1>
            <p className="mt-1 text-sm text-on-surface-variant dark:text-slate-400">{T.DESC}</p>

            {loading ? (
                <div className="mt-6 space-y-4">
                    {Array.from({ length: 3 }).map((_, i) => (
                        <Skeleton key={i} className="h-32 w-full rounded-2xl" />
                    ))}
                </div>
            ) : reservations.length === 0 ? (
                <div className="mx-auto flex max-w-md flex-col items-center py-20 text-center">
                    <div className="mb-6 flex h-28 w-28 items-center justify-center rounded-full bg-surface-container dark:bg-slate-800">
                        <MaterialIcon name="event_available" className="text-[56px] text-outline" />
                    </div>
                    <h2 className="text-lg font-semibold text-on-surface dark:text-white">{T.EMPTY_HEADING}</h2>
                    <p className="mt-2 text-sm text-on-surface-variant dark:text-slate-400">{T.EMPTY_DESC}</p>
                    <Link href="/sach" className="hover:bg-primary-800 mt-6 rounded-lg bg-primary-700 px-5 py-2.5 text-sm font-medium text-white">
                        {T.BROWSE}
                    </Link>
                </div>
            ) : (
                <>
                    {active.length > 0 && (
                        <section className="mt-6">
                            <h2 className="mb-3 text-[13px] font-semibold uppercase tracking-wider text-on-surface-variant dark:text-slate-400">
                                {T.SECTION_ACTIVE} ({active.length})
                            </h2>
                            <ul className="space-y-3">{active.map(renderItem)}</ul>
                        </section>
                    )}
                    {finished.length > 0 && (
                        <section className="mt-8">
                            <h2 className="mb-3 text-[13px] font-semibold uppercase tracking-wider text-on-surface-variant dark:text-slate-400">
                                {T.SECTION_FINISHED} ({finished.length})
                            </h2>
                            <ul className="space-y-3">{finished.map(renderItem)}</ul>
                        </section>
                    )}
                </>
            )}
        </div>
    );
}
