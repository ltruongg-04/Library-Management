import type { ReactNode } from "react";
import type { Metadata } from "next";
import localFont from "next/font/local";
import { Toaster } from "sonner";
import { UI_TEXT } from "@/constants/ui-text";
import { Providers } from "@/providers/Providers";
import "../index.css";

// Font chạy cục bộ (subset latin) để build Docker không phụ thuộc mạng tới Google Fonts
const fraunces = localFont({
    src: [
        { path: "./fonts/Fraunces-latin.woff2", weight: "400 700", style: "normal" },
        { path: "./fonts/Fraunces-Italic-latin.woff2", weight: "400 700", style: "italic" },
    ],
    variable: "--font-fraunces",
    display: "swap",
});

const inter = localFont({
    src: "./fonts/Inter-latin.woff2",
    weight: "400 700",
    variable: "--font-inter",
    display: "swap",
});

const jetbrainsMono = localFont({
    src: "./fonts/JetBrainsMono-latin.woff2",
    weight: "400 600",
    variable: "--font-jetbrains",
    display: "swap",
});

export const metadata: Metadata = {
    title: "Athenaeum — Library",
    description: UI_TEXT.PUBLIC_LAYOUT.DESC,
};

export default function RootLayout({ children }: { children: ReactNode }) {
    return (
        <html lang="vi" suppressHydrationWarning>
            <body
                className={`${fraunces.variable} ${inter.variable} ${jetbrainsMono.variable} bg-background font-sans text-ink-950 antialiased transition-colors duration-200 dark:bg-slate-950 dark:text-white`}
            >
                <Providers>
                    {children}
                    <Toaster position="bottom-right" richColors duration={2000} />
                </Providers>
            </body>
        </html>
    );
}
