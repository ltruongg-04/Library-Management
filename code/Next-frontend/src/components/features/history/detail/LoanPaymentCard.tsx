import { MaterialIcon } from "@/components/base/material-icon";
import { MY_BOOKS_PAGE } from "@/constants/ui-text/public/my-books";
import type { BorrowOrderDetailResponseDto } from "@/types/borrow";
import type { LoanStatus } from "../loanStatus";

const T = MY_BOOKS_PAGE.DETAIL;

/** Số tiền back-end trả về đã định dạng sẵn ("120.000 ₫"), chỉ cần biết có bằng 0 hay không. */
const isZero = (v?: string | null) => !v || Number(v.replace(/\D/g, "")) === 0;

function Row({ label, value, tone, hint }: { label: string; value: string; tone?: "error" | "primary"; hint?: string }) {
    const color = tone === "error" ? "text-error" : tone === "primary" ? "text-primary-700 dark:text-primary-300" : "text-on-surface dark:text-white";
    return (
        <div className="flex items-center justify-between gap-4 py-2 text-[14px]">
            <span className="text-on-surface-variant dark:text-slate-400">
                {label}
                {hint && <span className="block text-[11px]">{hint}</span>}
            </span>
            <span className={`shrink-0 whitespace-nowrap font-medium tabular-nums ${color}`}>{value}</span>
        </div>
    );
}

export function LoanPaymentCard({ loan, status }: { loan: BorrowOrderDetailResponseDto; status: LoanStatus }) {
    const cancelled = status === "cancelled" || status === "rejected";
    const lateFeeZero = isZero(loan.lateFee);
    // Phiếu hủy nhưng đã đặt cọc online: back-end tính ra khoản hoàn lại, cần hiện cho độc giả thấy
    const cancelledRefund = cancelled && loan.settlementType === "REFUND" && !isZero(loan.settlementAmount);
    const stillBorrowing = status !== "returned" && !cancelled;

    let totalLabel: string = T.SETTLED;
    let totalTone = "text-green-700 dark:text-green-400";
    if (cancelledRefund) {
        totalLabel = T.CANCELLED_REFUND;
        totalTone = "text-primary-700 dark:text-primary-300";
    } else if (cancelled) {
        totalLabel = T.CANCELLED_PAYMENT;
        totalTone = "text-on-surface-variant";
    } else if (loan.settlementType === "COLLECT") {
        totalLabel = T.COLLECT;
        totalTone = "text-error";
    } else if (loan.settlementType === "REFUND") {
        totalLabel = T.REFUND;
        totalTone = "text-primary-700 dark:text-primary-300";
    }
    const showAmount = cancelledRefund || (!cancelled && loan.settlementType !== "SETTLED");

    return (
        <section className="rounded-2xl border border-outline-variant/30 bg-surface-container-lowest p-5 shadow-sm dark:border-slate-800 dark:bg-slate-900">
            <h2 className="mb-2 flex items-center gap-2 text-[16px] font-semibold text-on-surface dark:text-white">
                <MaterialIcon name="account_balance_wallet" className="text-[20px] text-primary-700 dark:text-primary-300" />
                {T.PAYMENT}
            </h2>
            <div className="divide-y divide-outline-variant/20 dark:divide-slate-800">
                <Row label={T.DEPOSIT} value={loan.deposit} />
                <Row label={T.RENTAL_FEE} value={loan.rentalFee} />
                {/* Đã có dòng "Phạt khi trả sách" thì không cần dòng phạt quá hạn bằng 0 */}
                {!(lateFeeZero && !isZero(loan.returnFine)) && (
                    <Row
                        label={stillBorrowing && !lateFeeZero ? T.LATE_FEE_PENDING : T.LATE_FEE}
                        value={loan.lateFee}
                        tone={lateFeeZero ? undefined : "error"}
                    />
                )}
                {!isZero(loan.returnFine) && <Row label={T.RETURN_FINE} hint={T.RETURN_FINE_HINT} value={loan.returnFine!} tone="error" />}
                {!isZero(loan.paidOnline) && <Row label={T.PAID_ONLINE} value={loan.paidOnline} tone="primary" />}
            </div>
            <div className="mt-2 flex items-end justify-between gap-4 border-t-2 border-outline-variant/30 pt-3 dark:border-slate-700">
                <span className="text-[14px] font-medium text-on-surface dark:text-white">{totalLabel}</span>
                {showAmount ? (
                    <span className={`text-[20px] font-bold tabular-nums ${totalTone}`}>{loan.settlementAmount || loan.total}</span>
                ) : (
                    !cancelled && <MaterialIcon name="check_circle" className={`text-[22px] ${totalTone}`} />
                )}
            </div>
            {stillBorrowing && loan.settlementType === "REFUND" && (
                <p className="mt-3 text-[12px] leading-relaxed text-on-surface-variant dark:text-slate-400">{T.PAYMENT_NOTE}</p>
            )}
        </section>
    );
}
