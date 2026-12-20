/**
 * Công cụ đo thực nghiệm so sánh quét QR với nhập mã thủ công (mục 4.6 của báo cáo).
 *
 * Các màn hình mượn/trả phát sự kiện qua {@link emitExperimentEvent}; bảng đo (ExperimentWidget) lắng nghe,
 * tính thời gian và số thao tác của từng lượt, rồi lưu vào localStorage của trình duyệt. Không gửi gì lên máy chủ.
 */

export type ExperimentMethod = "QR" | "MANUAL";
export type ExperimentScenario = "IDENTIFY_BOOK" | "IDENTIFY_READER" | "BORROW" | "RETURN";
export type ExperimentEventType = "book-recognized" | "book-error" | "reader-recognized" | "reader-error" | "borrow-created" | "return-confirmed";

export interface ExperimentEvent {
    type: ExperimentEventType;
    via?: ExperimentMethod;
}

export interface ExperimentRecord {
    id: string;
    scenario: ExperimentScenario;
    method: ExperimentMethod;
    note: string;
    startedAt: string;
    durationMs: number;
    success: boolean;
    /** Số lần nhận diện đúng (sách hoặc độc giả) trong lượt */
    recognized: number;
    /** Số lần nhận diện bằng QR / bằng nhập tay mà hệ thống ghi nhận được */
    viaQr: number;
    viaManual: number;
    /** Số lần nhận diện thất bại: mã không tồn tại, gõ sai, bản sao không hợp lệ */
    errors: number;
    /** Số thao tác: lượt nhấp chuột và lượt gõ phím trong lượt đo (không tính thao tác trên bảng đo) */
    actions: number;
}

export interface ExperimentSummary {
    scenario: ExperimentScenario;
    method: ExperimentMethod;
    total: number;
    succeeded: number;
    successRate: number;
    meanSeconds: number;
    medianSeconds: number;
    stdSeconds: number;
    errorRate: number;
    meanActions: number;
}

const EVENT_NAME = "lumina:experiment";
const RECORDS_KEY = "lumina.experiment.records.v1";
const ENABLED_KEY = "lumina.experiment.enabled";

/** Sự kiện kết thúc lượt đo của từng kịch bản */
export const SCENARIO_FINISH_EVENT: Record<ExperimentScenario, ExperimentEventType> = {
    IDENTIFY_BOOK: "book-recognized",
    IDENTIFY_READER: "reader-recognized",
    BORROW: "borrow-created",
    RETURN: "return-confirmed",
};

export function emitExperimentEvent(event: ExperimentEvent) {
    if (typeof window === "undefined") return;
    window.dispatchEvent(new CustomEvent<ExperimentEvent>(EVENT_NAME, { detail: event }));
}

export function onExperimentEvent(handler: (event: ExperimentEvent) => void) {
    const listener = (e: Event) => handler((e as CustomEvent<ExperimentEvent>).detail);
    window.addEventListener(EVENT_NAME, listener);
    return () => window.removeEventListener(EVENT_NAME, listener);
}

export function isExperimentEnabled() {
    return typeof window !== "undefined" && window.localStorage.getItem(ENABLED_KEY) === "1";
}

export function setExperimentEnabled(enabled: boolean) {
    window.localStorage.setItem(ENABLED_KEY, enabled ? "1" : "0");
    window.dispatchEvent(new Event("lumina:experiment-toggle"));
}

export function loadRecords(): ExperimentRecord[] {
    if (typeof window === "undefined") return [];
    try {
        return JSON.parse(window.localStorage.getItem(RECORDS_KEY) || "[]") as ExperimentRecord[];
    } catch {
        return [];
    }
}

export function saveRecord(record: ExperimentRecord) {
    const records = loadRecords();
    records.push(record);
    window.localStorage.setItem(RECORDS_KEY, JSON.stringify(records));
    window.dispatchEvent(new Event("lumina:experiment-records"));
}

export function deleteRecord(id: string) {
    window.localStorage.setItem(RECORDS_KEY, JSON.stringify(loadRecords().filter((r) => r.id !== id)));
    window.dispatchEvent(new Event("lumina:experiment-records"));
}

export function clearRecords() {
    window.localStorage.removeItem(RECORDS_KEY);
    window.dispatchEvent(new Event("lumina:experiment-records"));
}

function mean(values: number[]) {
    return values.length ? values.reduce((a, b) => a + b, 0) / values.length : 0;
}

function median(values: number[]) {
    if (!values.length) return 0;
    const sorted = [...values].sort((a, b) => a - b);
    const mid = Math.floor(sorted.length / 2);
    return sorted.length % 2 ? sorted[mid] : (sorted[mid - 1] + sorted[mid]) / 2;
}

/** Độ lệch chuẩn mẫu (chia n - 1) */
function std(values: number[]) {
    if (values.length < 2) return 0;
    const m = mean(values);
    return Math.sqrt(values.reduce((sum, v) => sum + (v - m) ** 2, 0) / (values.length - 1));
}

/**
 * Thống kê theo từng cặp kịch bản × phương thức. Thời gian chỉ tính trên các lượt thành công;
 * tỷ lệ lỗi = số lần nhận diện thất bại / tổng số lần nhận diện (đúng + thất bại).
 */
export function summarize(records: ExperimentRecord[]): ExperimentSummary[] {
    const groups = new Map<string, ExperimentRecord[]>();
    for (const r of records) {
        const key = `${r.scenario}|${r.method}`;
        groups.set(key, [...(groups.get(key) || []), r]);
    }
    return [...groups.entries()].map(([key, group]) => {
        const [scenario, method] = key.split("|") as [ExperimentScenario, ExperimentMethod];
        const ok = group.filter((r) => r.success);
        const seconds = ok.map((r) => r.durationMs / 1000);
        const recognized = group.reduce((s, r) => s + r.recognized, 0);
        const errors = group.reduce((s, r) => s + r.errors, 0);
        return {
            scenario,
            method,
            total: group.length,
            succeeded: ok.length,
            successRate: group.length ? ok.length / group.length : 0,
            meanSeconds: mean(seconds),
            medianSeconds: median(seconds),
            stdSeconds: std(seconds),
            errorRate: recognized + errors ? errors / (recognized + errors) : 0,
            meanActions: mean(ok.map((r) => r.actions)),
        };
    });
}

function csvCell(value: string | number | boolean) {
    const text = String(value);
    return /[",\r\n]/.test(text) ? `"${text.replace(/"/g, '""')}"` : text;
}

/** CSV có BOM để Excel đọc đúng tiếng Việt */
export function recordsToCsv(records: ExperimentRecord[]) {
    const header = [
        "id",
        "kich_ban",
        "phuong_thuc",
        "ghi_chu",
        "bat_dau",
        "thoi_gian_ms",
        "thanh_cong",
        "so_lan_nhan_dien",
        "qua_qr",
        "qua_nhap_tay",
        "so_loi",
        "so_thao_tac",
    ];
    const rows = records.map((r) => [
        r.id,
        r.scenario,
        r.method,
        r.note,
        r.startedAt,
        r.durationMs,
        r.success,
        r.recognized,
        r.viaQr,
        r.viaManual,
        r.errors,
        r.actions,
    ]);
    return "﻿" + [header, ...rows].map((row) => row.map(csvCell).join(",")).join("\r\n");
}
