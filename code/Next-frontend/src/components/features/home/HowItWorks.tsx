"use client";

import { QrCode, RotateCcw, Search } from "lucide-react";
import { UI_TEXT } from "@/constants/ui-text";

const T = UI_TEXT.HOME.HOW_IT_WORKS;

const STEPS = [
    { title: T.STEP_1_TITLE, desc: T.STEP_1_DESC, Icon: Search },
    { title: T.STEP_2_TITLE, desc: T.STEP_2_DESC, Icon: QrCode },
    { title: T.STEP_3_TITLE, desc: T.STEP_3_DESC, Icon: RotateCcw },
];

export default function HowItWorks() {
    return (
        <section className="mx-auto my-14 max-w-[1440px] px-4 lg:px-8">
            <div className="overflow-hidden rounded-3xl bg-primary-700 text-white dark:bg-slate-900">
                <div className="grid gap-10 p-8 md:p-12 lg:grid-cols-[minmax(0,5fr)_minmax(0,7fr)] lg:items-center">
                    {/* Giới thiệu */}
                    <div>
                        <span className="inline-flex items-center gap-2 rounded-full bg-white/15 px-3 py-1 text-xs font-semibold uppercase tracking-wider">
                            <QrCode size={14} />
                            {T.EYEBROW}
                        </span>
                        <h2 className="mt-4 text-2xl font-bold leading-tight md:text-3xl">{T.TITLE}</h2>
                        <p className="mt-3 max-w-md text-sm leading-relaxed text-white/80 md:text-base">{T.SUBTITLE}</p>{" "}
                    </div>

                    {/* 3 bước */}
                    <ol className="grid gap-4 sm:grid-cols-3">
                        {STEPS.map(({ title, desc, Icon }, i) => (
                            <li key={title} className="flex flex-col rounded-2xl bg-white/10 p-5 backdrop-blur-sm">
                                <div className="flex items-center justify-between">
                                    <span className="flex h-10 w-10 items-center justify-center rounded-xl bg-white text-primary-700">
                                        <Icon size={20} />
                                    </span>
                                    <span className="font-mono text-2xl font-bold text-white/30">0{i + 1}</span>
                                </div>
                                <h3 className="mt-4 font-semibold">{title}</h3>
                                <p className="mt-1.5 text-[13px] leading-relaxed text-white/75">{desc}</p>
                            </li>
                        ))}
                    </ol>
                </div>
            </div>
        </section>
    );
}
