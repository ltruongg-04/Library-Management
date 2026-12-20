import { MY_BOOKS_PAGE } from "@/constants/ui-text/public/my-books";
import type { BorrowOrderDetailResponseDto } from "@/types/borrow";
import type { LoanStatus } from "../loanStatus";
import { daysFromToday, parseDate } from "../loanStatus";

const T = MY_BOOKS_PAGE.DETAIL;

type StepState = "done" | "current" | "upcoming" | "danger" | "muted";

interface Step {
    label: string;
    date?: string | null;
    note?: string | null;
    state: StepState;
}

/** Dựng các mốc của phiếu mượn từ dữ liệu có sẵn, theo đúng thứ tự thời gian. */
function buildSteps(loan: BorrowOrderDetailResponseDto, status: LoanStatus): Step[] {
    const steps: Step[] = [{ label: T.STEP_ORDERED, date: loan.orderDate, state: "done" }];

    if (status === "cancelled" || status === "rejected") {
        steps.push({ label: status === "rejected" ? T.STEP_REJECTED : T.STEP_CANCELLED, state: "muted" });
        return steps;
    }

    if (status === "pending") {
        steps.push({ label: T.STEP_WAIT_APPROVE, state: "current" });
        steps.push({ label: T.STEP_PICKUP_PLANNED, date: loan.pickupDate, state: "upcoming" });
        return steps;
    }

    steps.push({ label: T.STEP_APPROVED, state: "done" });

    if (status === "ready") {
        steps.push({ label: T.STEP_PICKUP_PLANNED, date: loan.pickupDate, note: T.STEP_READY_NOTE, state: "current" });
        return steps;
    }

    steps.push({ label: T.STEP_PICKED_UP, date: loan.pickedUpDate || loan.borrowDate, state: "done" });

    (loan.extensions ?? []).forEach((ext, i) =>
        steps.push({
            label: T.STEP_RENEWED(i + 1),
            date: ext.approvedDate,
            note: ext.newDueDate ? T.STEP_NEW_DUE(ext.newDueDate) : null,
            state: "done",
        }),
    );

    if (status === "pending_renewal") steps.push({ label: T.STEP_WAIT_RENEW, state: "current" });

    if (status === "returned") {
        // Trả muộn: hạn trả đứng trước ngày trả. Trả đúng hạn: chỉ ghi chú hạn để mốc không bị ngược thứ tự.
        if (loan.overdueDays > 0) {
            steps.push({ label: T.STEP_DUE, date: loan.dueDate, state: "done" });
            steps.push({ label: T.STEP_RETURNED, date: loan.actualReturnDate, note: T.STEP_RETURNED_LATE(loan.overdueDays), state: "danger" });
        } else {
            steps.push({ label: T.STEP_RETURNED, date: loan.actualReturnDate, note: T.STEP_RETURNED_ON_TIME(loan.dueDate), state: "done" });
        }
        return steps;
    }

    // Không có email nhắc trước hạn; hệ thống chỉ gửi email nhắc mỗi sáng khi phiếu đã quá hạn
    const due = parseDate(loan.dueDateIso);
    const daysLeft = due ? daysFromToday(due) : null;
    const isLate = status === "overdue" || (daysLeft !== null && daysLeft < 0);
    steps.push(
        isLate
            ? { label: T.STEP_DUE, date: loan.dueDate, note: T.STEP_OVERDUE(loan.overdueDays || Math.max(0, -(daysLeft ?? 0))), state: "danger" }
            : { label: T.STEP_DUE, date: loan.dueDate, state: "upcoming" },
    );
    return steps;
}

const DOT: Record<StepState, string> = {
    done: "bg-primary-700 dark:bg-primary-300",
    current: "bg-surface-container-lowest ring-4 ring-primary-700/20 border-2 border-primary-700 dark:bg-slate-900 dark:border-primary-300",
    upcoming: "border-2 border-outline-variant bg-surface-container-lowest dark:border-slate-600 dark:bg-slate-900",
    danger: "bg-error ring-4 ring-error/20",
    muted: "bg-outline",
};

export function LoanTimeline({ loan, status }: { loan: BorrowOrderDetailResponseDto; status: LoanStatus }) {
    const steps = buildSteps(loan, status);

    return (
        <ol>
            {steps.map((step, i) => {
                const last = i === steps.length - 1;
                const nextDone = !last && steps[i + 1].state === "done";
                return (
                    <li key={`${step.label}-${i}`} className="relative flex gap-4 pb-6 last:pb-0">
                        {!last && (
                            <span
                                className={`absolute left-[5px] top-4 h-[calc(100%-12px)] w-0.5 ${nextDone ? "bg-primary-700 dark:bg-primary-300" : "bg-outline-variant/60 dark:bg-slate-700"}`}
                                aria-hidden
                            />
                        )}
                        <span className={`relative z-10 mt-1 h-3 w-3 shrink-0 rounded-full ${DOT[step.state]}`} aria-hidden />
                        <div className="flex min-w-0 flex-1 flex-wrap items-baseline justify-between gap-x-4">
                            <div className="min-w-0">
                                <p
                                    className={`text-[14px] ${
                                        step.state === "danger"
                                            ? "font-semibold text-error"
                                            : step.state === "current"
                                              ? "font-semibold text-primary-700 dark:text-primary-300"
                                              : step.state === "upcoming" || step.state === "muted"
                                                ? "text-on-surface-variant dark:text-slate-400"
                                                : "font-medium text-on-surface dark:text-white"
                                    }`}
                                >
                                    {step.label}
                                </p>
                                {step.note && (
                                    <p
                                        className={`mt-0.5 text-[12px] ${step.state === "danger" ? "text-error" : "text-on-surface-variant dark:text-slate-400"}`}
                                    >
                                        {step.note}
                                    </p>
                                )}
                            </div>
                            {step.date && (
                                <span className="whitespace-nowrap text-[13px] tabular-nums text-on-surface-variant dark:text-slate-400">{step.date}</span>
                            )}
                        </div>
                    </li>
                );
            })}
        </ol>
    );
}
