"use client";

import { useEffect, useState } from "react";
import { ClipboardList, Plus, QrCode } from "lucide-react";
import { toast } from "sonner";
import AdminBreadcrumb from "@/components/features/admin/AdminBreadcrumb";
import BorrowDetailModal from "@/components/features/admin/borrow/BorrowDetailModal";
import BorrowFilters from "@/components/features/admin/borrow/BorrowFilters";
import BorrowModal from "@/components/features/admin/borrow/BorrowModal";
import BorrowTable, { type BorrowRecord } from "@/components/features/admin/borrow/BorrowTable";
import ReturnBookModal from "@/components/features/admin/borrow/ReturnBookModal";
import ReturnInvoiceModal from "@/components/features/admin/borrow/ReturnInvoiceModal";
import BookScannerModal from "@/components/features/admin/inventory/BookScannerModal";
import { UI_TEXT } from "@/constants/ui-text";
import { API_ERRORS } from "@/constants/ui-text/shared/api";
import { emitExperimentEvent } from "@/lib/experiment";
import {
    type ReturnBookResponse,
    getAdminBorrowOrderDetail,
    getAdminBorrowOrders,
    lookupBorrowByCopy,
    processRenewal,
    updateAdminBorrowStatus,
} from "@/services/adminBorrow";
import { copyCodeError, normalizeCopyCode } from "@/utils/barcode";

const T = UI_TEXT.ADMIN_BORROW_MANAGEMENT.HEADER;
const QR = UI_TEXT.ADMIN_BORROW_MANAGEMENT.QR;

export default function LuotMuonPage() {
    const [openModal, setOpenModal] = useState(false);
    const [detailModalOpen, setDetailModalOpen] = useState(false);
    const [returnModalOpen, setReturnModalOpen] = useState(false);
    const [invoiceModalOpen, setInvoiceModalOpen] = useState(false);
    const [invoiceData, setInvoiceData] = useState<ReturnBookResponse | null>(null);
    const [selectedOrderId, setSelectedOrderId] = useState<string | null>(null);
    const [returnScanOpen, setReturnScanOpen] = useState(false);
    const [scannedCopyId, setScannedCopyId] = useState<number | null>(null);
    const [pickupOrderId, setPickupOrderId] = useState<string | null>(null);
    const [records, setRecords] = useState<BorrowRecord[]>([]);
    const [isLoading, setIsLoading] = useState(true);
    const [error, setError] = useState<string | null>(null);
    const [search, setSearch] = useState("");
    const [status, setStatus] = useState("");
    const [dateFrom, setDateFrom] = useState("");
    const [dateTo, setDateTo] = useState("");

    const fetchBorrows = async () => {
        try {
            setIsLoading(true);
            setError(null);
            const response = await getAdminBorrowOrders();
            if (response.success && response.data) {
                const mappedData: BorrowRecord[] = response.data.map((order) => {
                    // Map status to UI format
                    let statusValue = order.status.toLowerCase() as BorrowRecord["status"];
                    if (statusValue === "pending") statusValue = "pending" as any; // Or 'ready' if UI doesn't have pending

                    // Convert dates from YYYY-MM-DD to DD/MM/YYYY for UI
                    const formatDate = (dateStr: string | null) => {
                        if (!dateStr) return null;
                        const [year, month, day] = dateStr.split("-");
                        return `${day}/${month}/${year}`;
                    };

                    return {
                        id: order.id,
                        member: {
                            name: order.customerName,
                            code: order.customerCode,
                            phone: order.customerPhone,
                        },
                        book: {
                            title: order.bookTitle,
                            author: order.bookAuthor,
                        },
                        borrowDate: formatDate(order.borrowDate),
                        dueDate: formatDate(order.dueDate),
                        status: statusValue,
                        overdayCount: order.overdayCount ?? undefined,
                        isGuest: order.isGuest,
                    };
                });
                setRecords(mappedData);
            }
        } catch (error: any) {
            console.error("Error fetching borrow orders:", error);
            setError(error.message || API_ERRORS.FETCH_BORROW_ERROR);
        } finally {
            setIsLoading(false);
        }
    };

    useEffect(() => {
        fetchBorrows();
        // eslint-disable-next-line react-hooks/exhaustive-deps
    }, []);

    const handleStatusUpdate = async (id: string, newStatus: string) => {
        // QT-13: giao sách phải quét QR cuốn sách để đối chiếu đúng bản sao đã giữ cho phiếu
        if (newStatus === "borrowed") {
            setPickupOrderId(id);
            return;
        }
        try {
            await updateAdminBorrowStatus(id, newStatus.toUpperCase());
            // Update local state if successful
            setRecords((prev) => prev.map((r) => (r.id === id ? { ...r, status: newStatus as any } : r)));
        } catch (error) {
            console.error("Lỗi khi cập nhật trạng thái:", error);
            toast.error(API_ERRORS.UPDATE_STATUS_FAILED);
        }
    };

    // Bảng 3.35: mã sai định dạng hoặc quét nhầm thẻ thư viện được báo ngay, không gửi lên máy chủ
    const rejectInvalidCopyCode = (code: string): boolean => {
        const formatError = copyCodeError(code, { invalid: QR.INVALID_CODE, cardInCopyField: QR.CARD_IN_COPY_FIELD });
        if (!formatError) return false;
        toast.error(formatError);
        emitExperimentEvent({ type: "book-error", via: "QR" });
        return true;
    };

    const handlePickupScanned = async (rawCode: string) => {
        const orderId = pickupOrderId;
        setPickupOrderId(null);
        if (!orderId) return;
        const code = normalizeCopyCode(rawCode);
        if (rejectInvalidCopyCode(code)) return;
        try {
            const res = await getAdminBorrowOrderDetail(orderId);
            const items = res.success && res.data ? res.data.items : [];
            if (!items.some((item) => (item.barcode || "").toUpperCase() === code)) {
                toast.error(QR.PICKUP_WRONG_BOOK + code);
                emitExperimentEvent({ type: "book-error", via: "QR" });
                return;
            }
            emitExperimentEvent({ type: "book-recognized", via: "QR" });
            await updateAdminBorrowStatus(orderId, "BORROWED");
            toast.success(QR.PICKUP_DONE + orderId);
            fetchBorrows();
        } catch (err: any) {
            toast.error(err.response?.data?.message || API_ERRORS.UPDATE_STATUS_FAILED);
        }
    };

    const handleRenewal = async (id: string, approved: boolean) => {
        try {
            await processRenewal(id, approved);
            // Refresh records to get updated dates and statuses
            fetchBorrows();
        } catch (error) {
            console.error("Lỗi khi duyệt gia hạn:", error);
            alert(API_ERRORS.RENEW_APPROVE_FAILED);
        }
    };

    const handleViewDetail = (id: string) => {
        setSelectedOrderId(id);
        setDetailModalOpen(true);
    };

    const handleReturnClick = (id: string) => {
        // Trả sách theo cách thủ công: thủ thư tự tìm phiếu trong danh sách rồi mở form trả
        emitExperimentEvent({ type: "book-recognized", via: "MANUAL" });
        setScannedCopyId(null);
        setSelectedOrderId(id);
        setReturnModalOpen(true);
    };

    // Trả sách bằng QR: quét nhãn cuốn sách -> máy chủ tìm phiếu đang mượn chứa cuốn đó -> mở form trả với cuốn đã chọn sẵn
    const handleReturnScanned = async (code: string) => {
        setReturnScanOpen(false);
        if (rejectInvalidCopyCode(code)) return;
        try {
            const res = await lookupBorrowByCopy(code);
            if (res.success && res.data) {
                toast.success(`${QR.FOUND_ORDER}${res.data.orderCode}${res.data.customerName ? ` - ${res.data.customerName}` : ""}`);
                setScannedCopyId(res.data.bookCopyId);
                setSelectedOrderId(res.data.orderCode);
                setReturnModalOpen(true);
                emitExperimentEvent({ type: "book-recognized", via: "QR" });
            } else {
                toast.error(res.message || QR.NOT_FOUND + code);
                emitExperimentEvent({ type: "book-error", via: "QR" });
            }
        } catch (err: any) {
            toast.error(err.response?.data?.message || QR.NOT_FOUND + code);
            emitExperimentEvent({ type: "book-error", via: "QR" });
        }
    };

    const handleApplyDates = (from: string, to: string) => {
        setDateFrom(from);
        setDateTo(to);
    };

    const parseDate = (ddmmyyyy: string | null) => {
        if (!ddmmyyyy) return null;
        const parts = ddmmyyyy.split("/");
        if (parts.length === 3) {
            return new Date(`${parts[2]}-${parts[1]}-${parts[0]}`);
        }
        return null;
    };

    // Filter records
    const filteredRecords = records.filter((r) => {
        const matchSearch =
            search.trim() === "" ||
            r.id.toLowerCase().includes(search.toLowerCase()) ||
            r.member.name.toLowerCase().includes(search.toLowerCase()) ||
            r.member.code.toLowerCase().includes(search.toLowerCase()) ||
            (r.member.phone && r.member.phone.toLowerCase().includes(search.toLowerCase())) ||
            r.book.title.toLowerCase().includes(search.toLowerCase());
        const matchStatus = status === "" || r.status === status;

        let matchDate = true;
        const bDate = parseDate(r.borrowDate);
        if (bDate) {
            if (dateFrom) {
                const fromTime = new Date(dateFrom).getTime();
                if (bDate.getTime() < fromTime) matchDate = false;
            }
            if (dateTo) {
                const toTime = new Date(dateTo).getTime();
                if (bDate.getTime() > toTime) matchDate = false;
            }
        } else if (dateFrom || dateTo) {
            matchDate = false; // If filtering by date but record has no borrow date
        }

        return matchSearch && matchStatus && matchDate;
    });

    return (
        <div className="flex min-h-screen w-full flex-col bg-surface text-on-surface">
            <div className="px-8 pb-2 pt-8">
                <AdminBreadcrumb pageName={UI_TEXT.ADMIN.SIDEBAR.NAV_BORROWS} />
            </div>

            {/* Header */}
            <div className="flex items-center justify-between border-y border-surface-container-high bg-white px-8 py-6">
                <div>
                    <h1 className="flex items-center gap-2 text-[28px] font-semibold leading-tight text-ink-950">
                        <ClipboardList size={24} className="text-primary-600" />
                        {T.TITLE}
                    </h1>
                    <p className="mt-1 text-[14px] text-on-surface-variant">{T.DESCRIPTION}</p>
                </div>
                <div className="flex items-center gap-3">
                    <button
                        onClick={() => setReturnScanOpen(true)}
                        className="flex items-center gap-2 rounded-lg border border-primary px-5 py-2.5 font-medium text-primary transition-colors hover:bg-primary/10"
                    >
                        <QrCode size={20} />
                        {T.RETURN_QR_BTN}
                    </button>
                    <button
                        onClick={() => setOpenModal(true)}
                        className="flex items-center gap-2 rounded-lg bg-primary px-6 py-2.5 font-medium text-on-primary shadow-md transition-colors hover:bg-primary/90"
                    >
                        <Plus size={20} />
                        {T.CREATE_BTN}
                    </button>
                </div>
            </div>

            <main className="flex flex-1 flex-col gap-lg overflow-auto p-8">
                {/* Filters */}
                <BorrowFilters search={search} onSearchChange={setSearch} status={status} onStatusChange={setStatus} onApplyDates={handleApplyDates} />

                {/* Table */}
                <BorrowTable
                    records={filteredRecords}
                    onStatusUpdate={handleStatusUpdate}
                    onViewDetail={handleViewDetail}
                    onRenewalUpdate={handleRenewal}
                    onReturnUpdate={handleReturnClick}
                    loading={isLoading}
                    error={error}
                />

                <BorrowModal open={openModal} onClose={() => setOpenModal(false)} onSubmitSuccess={fetchBorrows} />
                <BorrowDetailModal isOpen={detailModalOpen} onClose={() => setDetailModalOpen(false)} orderCode={selectedOrderId} />
                <BookScannerModal
                    isOpen={returnScanOpen}
                    onClose={() => setReturnScanOpen(false)}
                    onScanSuccess={handleReturnScanned}
                    parseCode={normalizeCopyCode}
                    title={QR.SCAN_RETURN_TITLE}
                    subtitle={QR.SCAN_RETURN_SUBTITLE}
                />
                <BookScannerModal
                    isOpen={pickupOrderId !== null}
                    onClose={() => setPickupOrderId(null)}
                    onScanSuccess={handlePickupScanned}
                    parseCode={normalizeCopyCode}
                    title={QR.PICKUP_TITLE}
                    subtitle={QR.PICKUP_SUBTITLE}
                />
                <ReturnBookModal
                    isOpen={returnModalOpen}
                    onClose={() => {
                        setReturnModalOpen(false);
                        setScannedCopyId(null);
                    }}
                    orderCode={selectedOrderId}
                    scannedCopyId={scannedCopyId}
                    onSubmitSuccess={(data) => {
                        setInvoiceData(data);
                        setInvoiceModalOpen(true);
                        fetchBorrows();
                    }}
                />

                <ReturnInvoiceModal isOpen={invoiceModalOpen} onClose={() => setInvoiceModalOpen(false)} invoiceData={invoiceData} />
            </main>
        </div>
    );
}
