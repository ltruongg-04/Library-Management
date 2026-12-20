import { MY_BOOKS_PAGE } from "@/constants/ui-text/public/my-books";
import type { LoanStatus } from "./loanStatus";

const STYLES: Record<LoanStatus, { label: string; cls: string; dot: string }> = {
    pending: { label: MY_BOOKS_PAGE.CARD.STATUS_PENDING, cls: "bg-surface-container-high text-on-surface-variant", dot: "bg-outline" },
    ready: {
        label: MY_BOOKS_PAGE.CARD.STATUS_READY,
        cls: "bg-primary-700/10 text-primary-700 dark:text-primary-300",
        dot: "bg-primary-700 dark:bg-primary-300",
    },
    borrowed: { label: MY_BOOKS_PAGE.CARD.STATUS_BORROWING, cls: "bg-green-600/10 text-green-700 dark:text-green-400", dot: "bg-green-600" },
    pending_renewal: {
        label: MY_BOOKS_PAGE.CARD.STATUS_PENDING_RENEWAL,
        cls: "bg-amber-100 text-amber-700 dark:bg-amber-900/30 dark:text-amber-400",
        dot: "bg-amber-500",
    },
    overdue: { label: MY_BOOKS_PAGE.CARD.STATUS_OVERDUE, cls: "bg-error/10 text-error dark:text-error-300", dot: "bg-error" },
    returned: { label: MY_BOOKS_PAGE.CARD.STATUS_RETURNED, cls: "bg-surface-container-high text-on-surface-variant", dot: "bg-outline" },
    cancelled: { label: MY_BOOKS_PAGE.CARD.STATUS_CANCELLED, cls: "bg-surface-container-high text-on-surface-variant", dot: "bg-outline" },
    partially_returned: {
        label: MY_BOOKS_PAGE.CARD.STATUS_PARTIALLY_RETURNED,
        cls: "bg-green-600/10 text-green-700 dark:text-green-400",
        dot: "bg-green-600",
    },
    rejected: { label: MY_BOOKS_PAGE.CARD.STATUS_REJECTED, cls: "bg-error/10 text-error dark:text-error-300", dot: "bg-error" },
};

export function LoanStatusBadge({ status }: { status: LoanStatus }) {
    const s = STYLES[status] ?? STYLES.pending;
    return (
        <span
            className={`inline-flex shrink-0 items-center gap-1.5 whitespace-nowrap rounded-full px-2.5 py-1 text-[12px] font-semibold dark:bg-slate-800 ${s.cls}`}
        >
            <span className={`h-1.5 w-1.5 rounded-full ${s.dot}`} aria-hidden />
            {s.label}
        </span>
    );
}
