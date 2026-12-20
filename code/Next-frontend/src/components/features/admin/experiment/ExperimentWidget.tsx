"use client";

import { useEffect, useRef, useState } from "react";
import { ChevronDown, FlaskConical, Play, Square, X } from "lucide-react";
import Link from "next/link";
import { useParams } from "next/navigation";
import { toast } from "sonner";
import { EXPERIMENT_TEXT as TEXT } from "@/constants/ui-text/admin/experiment";
import {
    type ExperimentMethod,
    type ExperimentRecord,
    type ExperimentScenario,
    SCENARIO_FINISH_EVENT,
    isExperimentEnabled,
    onExperimentEvent,
    saveRecord,
} from "@/lib/experiment";

interface RunningSession {
    scenario: ExperimentScenario;
    method: ExperimentMethod;
    note: string;
    /** Mốc performance.now() để đo thời lượng chính xác */
    startedAt: number;
    /** Thời điểm bắt đầu theo đồng hồ hệ thống, để ghi vào kết quả */
    startedWallClock: number;
    recognized: number;
    viaQr: number;
    viaManual: number;
    errors: number;
    actions: number;
}

/** Sự kiện nhận diện nào được tính cho từng kịch bản */
function countsFor(scenario: ExperimentScenario) {
    return {
        book: scenario !== "IDENTIFY_READER",
        reader: scenario === "IDENTIFY_READER" || scenario === "BORROW",
    };
}

export default function ExperimentWidget() {
    const params = useParams();
    const portal = typeof params?.portal === "string" ? params.portal : "admin";
    const [enabled, setEnabled] = useState(false);
    const [collapsed, setCollapsed] = useState(false);
    const [method, setMethod] = useState<ExperimentMethod>("QR");
    const [scenario, setScenario] = useState<ExperimentScenario>("IDENTIFY_BOOK");
    const [note, setNote] = useState("");
    const [session, setSession] = useState<RunningSession | null>(null);
    const [elapsed, setElapsed] = useState(0);
    const [lastRecord, setLastRecord] = useState<ExperimentRecord | null>(null);
    const sessionRef = useRef<RunningSession | null>(null);
    const widgetRef = useRef<HTMLDivElement>(null);

    useEffect(() => {
        const sync = () => setEnabled(isExperimentEnabled());
        sync();
        window.addEventListener("lumina:experiment-toggle", sync);
        return () => window.removeEventListener("lumina:experiment-toggle", sync);
    }, []);

    const update = (next: RunningSession | null) => {
        sessionRef.current = next;
        setSession(next ? { ...next } : null);
    };

    const finish = (success: boolean) => {
        const s = sessionRef.current;
        if (!s) return;
        const record: ExperimentRecord = {
            id: `${Date.now()}-${Math.random().toString(36).slice(2, 7)}`,
            scenario: s.scenario,
            method: s.method,
            note: s.note,
            startedAt: new Date(s.startedWallClock).toISOString(),
            durationMs: Math.round(performance.now() - s.startedAt),
            success,
            recognized: s.recognized,
            viaQr: s.viaQr,
            viaManual: s.viaManual,
            errors: s.errors,
            actions: s.actions,
        };
        saveRecord(record);
        setLastRecord(record);
        update(null);
        toast.success(`${TEXT.SAVED}: ${(record.durationMs / 1000).toFixed(2)} s`);
    };

    // Lắng nghe sự kiện từ các màn hình mượn/trả
    useEffect(() => {
        return onExperimentEvent((event) => {
            const s = sessionRef.current;
            if (!s) return;
            const counts = countsFor(s.scenario);
            const isBook = event.type.startsWith("book-");
            const isReader = event.type.startsWith("reader-");
            if ((isBook && counts.book) || (isReader && counts.reader)) {
                if (event.type.endsWith("-error")) {
                    s.errors += 1;
                } else {
                    s.recognized += 1;
                    if (event.via === "QR") s.viaQr += 1;
                    if (event.via === "MANUAL") s.viaManual += 1;
                }
            }
            update(s);
            if (event.type === SCENARIO_FINISH_EVENT[s.scenario]) {
                finish(true);
            }
        });
        // eslint-disable-next-line react-hooks/exhaustive-deps
    }, []);

    // Đếm thao tác: nhấp chuột và gõ phím ngoài bảng đo
    useEffect(() => {
        const count = (e: Event) => {
            const s = sessionRef.current;
            if (!s) return;
            if (widgetRef.current && e.target instanceof Node && widgetRef.current.contains(e.target)) return;
            s.actions += 1;
            update(s);
        };
        window.addEventListener("pointerdown", count, true);
        window.addEventListener("keydown", count, true);
        return () => {
            window.removeEventListener("pointerdown", count, true);
            window.removeEventListener("keydown", count, true);
        };
    }, []);

    // Đồng hồ hiển thị
    useEffect(() => {
        if (!session) return;
        const id = window.setInterval(() => {
            if (sessionRef.current) setElapsed(performance.now() - sessionRef.current.startedAt);
        }, 100);
        return () => window.clearInterval(id);
    }, [session]);

    if (!enabled) return null;

    const start = () => {
        setElapsed(0);
        update({
            scenario,
            method,
            note: note.trim(),
            startedAt: performance.now(),
            startedWallClock: Date.now(),
            recognized: 0,
            viaQr: 0,
            viaManual: 0,
            errors: 0,
            actions: 0,
        });
    };

    if (collapsed) {
        return (
            <button
                type="button"
                onClick={() => setCollapsed(false)}
                className="fixed bottom-4 right-4 z-[200] flex items-center gap-2 rounded-full bg-primary px-4 py-2 text-sm font-medium text-white shadow-lg"
            >
                <FlaskConical size={16} />
                {session ? `${TEXT.RUNNING} ${(elapsed / 1000).toFixed(1)} s` : TEXT.EXPAND}
            </button>
        );
    }

    return (
        <div
            ref={widgetRef}
            className="fixed bottom-4 right-4 z-[200] w-80 rounded-xl border border-outline-variant/40 bg-white p-4 text-sm shadow-2xl dark:border-slate-700 dark:bg-slate-900"
        >
            <div className="mb-3 flex items-center justify-between">
                <span className="flex items-center gap-2 font-semibold text-on-surface dark:text-white">
                    <FlaskConical size={16} className="text-primary" />
                    {TEXT.WIDGET_TITLE}
                </span>
                <button type="button" onClick={() => setCollapsed(true)} title={TEXT.COLLAPSE} className="rounded p-1 hover:bg-surface-container">
                    <ChevronDown size={16} />
                </button>
            </div>

            {session ? (
                <div className="space-y-3">
                    <div className="rounded-lg bg-primary-50 p-3 text-center dark:bg-primary-900/30">
                        <p className="text-xs text-on-surface-variant">
                            {TEXT.SCENARIO[session.scenario]} · {TEXT.METHOD[session.method]}
                        </p>
                        <p className="font-mono text-3xl font-semibold text-primary-900 dark:text-white">{(elapsed / 1000).toFixed(1)} s</p>
                    </div>
                    <div className="grid grid-cols-3 gap-2 text-center text-xs">
                        <div className="rounded bg-surface-container-low p-2">
                            <p className="text-on-surface-variant">{TEXT.RECOGNIZED}</p>
                            <p className="text-base font-semibold">{session.recognized}</p>
                        </div>
                        <div className="rounded bg-surface-container-low p-2">
                            <p className="text-on-surface-variant">{TEXT.ERRORS}</p>
                            <p className="text-base font-semibold text-error-600">{session.errors}</p>
                        </div>
                        <div className="rounded bg-surface-container-low p-2">
                            <p className="text-on-surface-variant">{TEXT.ACTIONS}</p>
                            <p className="text-base font-semibold">{session.actions}</p>
                        </div>
                    </div>
                    <div className="flex gap-2">
                        <button
                            type="button"
                            onClick={() => finish(false)}
                            className="flex flex-1 items-center justify-center gap-1 rounded-lg border border-error-200 px-2 py-2 text-xs font-medium text-error-600 hover:bg-error-50"
                        >
                            <Square size={14} />
                            {TEXT.CANCEL}
                        </button>
                        <button
                            type="button"
                            onClick={() => update(null)}
                            className="flex items-center justify-center gap-1 rounded-lg border border-outline-variant px-2 py-2 text-xs hover:bg-surface-container"
                            title={TEXT.DISCARD}
                        >
                            <X size={14} />
                        </button>
                    </div>
                </div>
            ) : (
                <div className="space-y-3">
                    <label className="block">
                        <span className="mb-1 block text-xs text-on-surface-variant">{TEXT.SCENARIO_LABEL}</span>
                        <select
                            value={scenario}
                            onChange={(e) => setScenario(e.target.value as ExperimentScenario)}
                            className="w-full rounded-lg border border-outline-variant/60 bg-white px-2 py-2 dark:bg-slate-800"
                        >
                            {(Object.keys(TEXT.SCENARIO) as ExperimentScenario[]).map((key) => (
                                <option key={key} value={key}>
                                    {TEXT.SCENARIO[key]}
                                </option>
                            ))}
                        </select>
                    </label>
                    <p className="text-xs leading-snug text-on-surface-variant">{TEXT.SCENARIO_HINT[scenario]}</p>
                    <div>
                        <span className="mb-1 block text-xs text-on-surface-variant">{TEXT.METHOD_LABEL}</span>
                        <div className="grid grid-cols-2 gap-2">
                            {(["QR", "MANUAL"] as ExperimentMethod[]).map((m) => (
                                <button
                                    key={m}
                                    type="button"
                                    onClick={() => setMethod(m)}
                                    className={`rounded-lg border px-2 py-2 text-xs font-medium ${method === m ? "border-primary bg-primary text-white" : "border-outline-variant hover:bg-surface-container"}`}
                                >
                                    {TEXT.METHOD[m]}
                                </button>
                            ))}
                        </div>
                    </div>
                    <label className="block">
                        <span className="mb-1 block text-xs text-on-surface-variant">{TEXT.NOTE_LABEL}</span>
                        <input
                            value={note}
                            onChange={(e) => setNote(e.target.value)}
                            placeholder={TEXT.NOTE_PLACEHOLDER}
                            className="w-full rounded-lg border border-outline-variant/60 px-2 py-2 dark:bg-slate-800"
                        />
                    </label>
                    <button
                        type="button"
                        onClick={start}
                        className="flex w-full items-center justify-center gap-2 rounded-lg bg-primary py-2.5 font-medium text-white hover:bg-primary/90"
                    >
                        <Play size={16} />
                        {TEXT.START}
                    </button>
                    {lastRecord ? (
                        <p className="text-xs text-on-surface-variant">
                            {TEXT.LAST_RESULT}: {(lastRecord.durationMs / 1000).toFixed(2)} s · {lastRecord.success ? TEXT.OK : TEXT.FAILED} · {TEXT.ERRORS}{" "}
                            {lastRecord.errors}
                        </p>
                    ) : null}
                    <Link href={`/${portal}/thuc-nghiem`} className="block text-center text-xs font-medium text-primary hover:underline">
                        {TEXT.VIEW_RESULTS}
                    </Link>
                </div>
            )}
        </div>
    );
}
