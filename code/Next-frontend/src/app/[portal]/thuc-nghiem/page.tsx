"use client";

import { useEffect, useMemo, useState } from "react";
import { Download, FlaskConical, Trash2 } from "lucide-react";
import AdminBreadcrumb from "@/components/features/admin/AdminBreadcrumb";
import { EXPERIMENT_TEXT as TEXT } from "@/constants/ui-text/admin/experiment";
import {
    type ExperimentRecord,
    clearRecords,
    deleteRecord,
    isExperimentEnabled,
    loadRecords,
    recordsToCsv,
    setExperimentEnabled,
    summarize,
} from "@/lib/experiment";

const percent = (value: number) => `${(value * 100).toFixed(1)}%`;
const seconds = (value: number) => value.toFixed(2);

export default function ExperimentPage() {
    const [records, setRecords] = useState<ExperimentRecord[]>([]);
    const [enabled, setEnabled] = useState(false);

    useEffect(() => {
        const sync = () => {
            setRecords(loadRecords());
            setEnabled(isExperimentEnabled());
        };
        sync();
        window.addEventListener("lumina:experiment-records", sync);
        window.addEventListener("lumina:experiment-toggle", sync);
        return () => {
            window.removeEventListener("lumina:experiment-records", sync);
            window.removeEventListener("lumina:experiment-toggle", sync);
        };
    }, []);

    const summary = useMemo(() => summarize(records).sort((a, b) => a.scenario.localeCompare(b.scenario) || a.method.localeCompare(b.method)), [records]);

    const exportCsv = () => {
        const blob = new Blob([recordsToCsv(records)], { type: "text/csv;charset=utf-8" });
        const url = URL.createObjectURL(blob);
        const link = document.createElement("a");
        link.href = url;
        link.download = `thuc-nghiem-qr-${new Date().toISOString().slice(0, 10)}.csv`;
        link.click();
        URL.revokeObjectURL(url);
    };

    const clearAll = () => {
        if (window.confirm(TEXT.CONFIRM_CLEAR)) clearRecords();
    };

    return (
        <div className="flex min-h-screen w-full flex-col bg-surface text-on-surface">
            <div className="px-8 pb-2 pt-8">
                <AdminBreadcrumb pageName={TEXT.PAGE_TITLE} />
            </div>
            <div className="flex flex-col justify-between gap-4 border-y border-surface-container-high bg-white px-8 py-6 lg:flex-row lg:items-center">
                <div>
                    <h1 className="flex items-center gap-2 text-[28px] font-semibold text-ink-950">
                        <FlaskConical size={24} className="text-primary-600" />
                        {TEXT.PAGE_TITLE}
                    </h1>
                    <p className="mt-1 max-w-3xl text-[14px] text-on-surface-variant">{TEXT.PAGE_DESC}</p>
                    <p className="mt-1 text-[13px] text-on-surface-variant">{enabled ? TEXT.ENABLED_HINT : TEXT.DISABLED_HINT}</p>
                </div>
                <div className="flex flex-wrap gap-2">
                    <button
                        type="button"
                        onClick={() => setExperimentEnabled(!enabled)}
                        className={`rounded-lg px-4 py-2 text-sm font-medium ${enabled ? "border border-outline-variant hover:bg-surface-container" : "bg-primary text-white hover:bg-primary/90"}`}
                    >
                        {enabled ? TEXT.DISABLE : TEXT.ENABLE}
                    </button>
                    <button
                        type="button"
                        onClick={exportCsv}
                        disabled={!records.length}
                        className="flex items-center gap-2 rounded-lg border border-outline-variant px-4 py-2 text-sm font-medium hover:bg-surface-container disabled:opacity-50"
                    >
                        <Download size={16} />
                        {TEXT.EXPORT_CSV}
                    </button>
                    <button
                        type="button"
                        onClick={clearAll}
                        disabled={!records.length}
                        className="flex items-center gap-2 rounded-lg border border-error-200 px-4 py-2 text-sm font-medium text-error-600 hover:bg-error-50 disabled:opacity-50"
                    >
                        <Trash2 size={16} />
                        {TEXT.CLEAR_ALL}
                    </button>
                </div>
            </div>

            <main className="space-y-6 p-8">
                <section className="rounded-xl border border-outline-variant/25 bg-white p-6">
                    <h2 className="text-title-md font-semibold">{TEXT.SUMMARY_TITLE}</h2>
                    <p className="mb-4 mt-1 text-xs text-on-surface-variant">{TEXT.SUMMARY_NOTE}</p>
                    {summary.length === 0 ? (
                        <p className="py-6 text-center text-sm text-on-surface-variant">{TEXT.EMPTY}</p>
                    ) : (
                        <div className="overflow-x-auto">
                            <table className="w-full text-left text-sm">
                                <thead className="border-b text-xs uppercase text-on-surface-variant">
                                    <tr>
                                        {[
                                            TEXT.COL.SCENARIO,
                                            TEXT.COL.METHOD,
                                            TEXT.COL.RUNS,
                                            TEXT.COL.SUCCESS_RATE,
                                            TEXT.COL.MEAN,
                                            TEXT.COL.MEDIAN,
                                            TEXT.COL.STD,
                                            TEXT.COL.ERROR_RATE,
                                            TEXT.COL.ACTIONS,
                                        ].map((h) => (
                                            <th key={h} className="px-3 py-2 font-medium">
                                                {h}
                                            </th>
                                        ))}
                                    </tr>
                                </thead>
                                <tbody className="divide-y">
                                    {summary.map((row) => (
                                        <tr key={`${row.scenario}-${row.method}`}>
                                            <td className="px-3 py-2">{TEXT.SCENARIO[row.scenario]}</td>
                                            <td className="px-3 py-2">{TEXT.METHOD[row.method]}</td>
                                            <td className="px-3 py-2">
                                                {row.succeeded}/{row.total}
                                            </td>
                                            <td className="px-3 py-2">{percent(row.successRate)}</td>
                                            <td className="px-3 py-2 font-mono">{seconds(row.meanSeconds)}</td>
                                            <td className="px-3 py-2 font-mono">{seconds(row.medianSeconds)}</td>
                                            <td className="px-3 py-2 font-mono">{seconds(row.stdSeconds)}</td>
                                            <td className="px-3 py-2">{percent(row.errorRate)}</td>
                                            <td className="px-3 py-2 font-mono">{row.meanActions.toFixed(1)}</td>
                                        </tr>
                                    ))}
                                </tbody>
                            </table>
                        </div>
                    )}
                </section>

                <section className="rounded-xl border border-outline-variant/25 bg-white p-6">
                    <h2 className="mb-4 text-title-md font-semibold">
                        {TEXT.RECORDS_TITLE} ({records.length})
                    </h2>
                    {records.length === 0 ? (
                        <p className="py-6 text-center text-sm text-on-surface-variant">{TEXT.EMPTY}</p>
                    ) : (
                        <div className="max-h-[480px] overflow-auto">
                            <table className="w-full text-left text-sm">
                                <thead className="sticky top-0 border-b bg-white text-xs uppercase text-on-surface-variant">
                                    <tr>
                                        {[
                                            TEXT.COL.TIME,
                                            TEXT.COL.SCENARIO,
                                            TEXT.COL.METHOD,
                                            TEXT.COL.DURATION,
                                            TEXT.COL.RESULT,
                                            TEXT.COL.RECOGNIZED,
                                            TEXT.COL.ERRORS,
                                            TEXT.COL.ACTIONS,
                                            TEXT.COL.NOTE,
                                            "",
                                        ].map((h, i) => (
                                            <th key={`${h}-${i}`} className="px-3 py-2 font-medium">
                                                {h}
                                            </th>
                                        ))}
                                    </tr>
                                </thead>
                                <tbody className="divide-y">
                                    {[...records].reverse().map((r) => {
                                        const mismatch = (r.method === "QR" && r.viaManual > 0) || (r.method === "MANUAL" && r.viaQr > 0);
                                        return (
                                            <tr
                                                key={r.id}
                                                className={mismatch ? "bg-warning-50" : undefined}
                                                title={mismatch ? TEXT.METHOD_MISMATCH : undefined}
                                            >
                                                <td className="whitespace-nowrap px-3 py-2 text-xs">{new Date(r.startedAt).toLocaleString("vi-VN")}</td>
                                                <td className="px-3 py-2">{TEXT.SCENARIO[r.scenario]}</td>
                                                <td className="px-3 py-2">{TEXT.METHOD[r.method]}</td>
                                                <td className="px-3 py-2 font-mono">{seconds(r.durationMs / 1000)}</td>
                                                <td className={`px-3 py-2 ${r.success ? "text-moss-700" : "text-error-600"}`}>
                                                    {r.success ? TEXT.OK : TEXT.FAILED}
                                                </td>
                                                <td className="px-3 py-2">
                                                    {r.recognized} ({r.viaQr}/{r.viaManual})
                                                </td>
                                                <td className="px-3 py-2">{r.errors}</td>
                                                <td className="px-3 py-2">{r.actions}</td>
                                                <td className="px-3 py-2 text-xs">{r.note}</td>
                                                <td className="px-3 py-2">
                                                    <button
                                                        type="button"
                                                        onClick={() => deleteRecord(r.id)}
                                                        title={TEXT.COL.DELETE}
                                                        className="rounded p-1 text-error-600 hover:bg-error-50"
                                                    >
                                                        <Trash2 size={14} />
                                                    </button>
                                                </td>
                                            </tr>
                                        );
                                    })}
                                </tbody>
                            </table>
                        </div>
                    )}
                </section>
            </main>
        </div>
    );
}
