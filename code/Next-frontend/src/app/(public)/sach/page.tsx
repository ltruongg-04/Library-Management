"use client";

import React from "react";
import { MaterialIcon } from "@/components/base/material-icon";
import Breadcrumb from "@/components/features/book-detail/Breadcrumb";
import ActiveFilters, { type ActiveFilterChip } from "@/components/features/book-list/ActiveFilters";
import BookListGrid from "@/components/features/book-list/BookListGrid";
import BookListPagination from "@/components/features/book-list/BookListPagination";
import BookListSidebar from "@/components/features/book-list/BookListSidebar";
import BookListToolbar from "@/components/features/book-list/BookListToolbar";
import { UI_TEXT } from "@/constants/ui-text";
import { useBooks } from "@/hooks/useBooks";

const PAGE_SIZE = 15;

export default function BookListPage() {
    const {
        books,
        loading,
        error,
        page,
        totalPages,
        totalElements,
        setPage,
        setKeyword,
        setCategory,
        setAuthorId,
        setPublisher,
        setMinRating,
        setIsAvailable,
        clearFilters,
        setSortBy,
        currentParams,
    } = useBooks({ size: PAGE_SIZE });

    const [selectedCategory, setSelectedCategory] = React.useState<string | number>("all");
    const [searchInput, setSearchInput] = React.useState("");
    const [categories, setCategories] = React.useState<{ id: string | number; name: string }[]>([{ id: "all", name: UI_TEXT.BOOK_LIST.CATEGORIES.ALL }]);
    const [filtersOpen, setFiltersOpen] = React.useState(false);
    const resultsTopRef = React.useRef<HTMLDivElement>(null);

    // UI state for showing active text-based filters
    const [activeAuthorName, setActiveAuthorName] = React.useState<string | null>(null);
    const [activePublisher, setActivePublisher] = React.useState<string | null>(null);

    React.useEffect(() => {
        // Init filters from URL
        if (typeof window !== "undefined") {
            const params = new URLSearchParams(window.location.search);

            const keywordQuery = params.get("keyword");
            if (keywordQuery) {
                setSearchInput(keywordQuery);
                setKeyword(keywordQuery);
            }

            const categoryQuery = params.get("category");
            if (categoryQuery) {
                const catId = parseInt(categoryQuery, 10) || categoryQuery;
                setSelectedCategory(catId);
                setCategory(categoryQuery);
            }

            const authorIdQuery = params.get("authorId");
            const authorNameQuery = params.get("authorName");
            if (authorIdQuery) {
                setAuthorId(parseInt(authorIdQuery, 10));
                if (authorNameQuery) setActiveAuthorName(authorNameQuery);
            }

            const publisherQuery = params.get("publisher");
            if (publisherQuery) {
                setPublisher(publisherQuery);
                setActivePublisher(publisherQuery);
            }

            const sortQuery = params.get("sortBy");
            if (sortQuery) setSortBy(sortQuery as any);

            const minRatingQuery = Number(params.get("minRating"));
            if (minRatingQuery > 0) setMinRating(minRatingQuery);
        }
        // eslint-disable-next-line react-hooks/exhaustive-deps
    }, []);

    React.useEffect(() => {
        import("@/services/category").then(({ categoryService }) => {
            categoryService
                .getAllCategories()
                .then((data) => {
                    const dynamicCategories = data.map((c) => ({ id: c.id, name: c.name })).sort((a, b) => a.name.localeCompare(b.name));
                    setCategories([{ id: "all", name: UI_TEXT.BOOK_LIST.CATEGORIES.ALL }, ...dynamicCategories]);
                })
                .catch((err) => console.error("Failed to fetch categories:", err));
        });
    }, []);

    // Ngăn cuộn nền và cho phép đóng bằng phím Esc khi bảng lọc trên điện thoại đang mở
    React.useEffect(() => {
        if (!filtersOpen) return;
        const onKey = (e: KeyboardEvent) => e.key === "Escape" && setFiltersOpen(false);
        const prevOverflow = document.body.style.overflow;
        document.body.style.overflow = "hidden";
        window.addEventListener("keydown", onKey);
        return () => {
            document.body.style.overflow = prevOverflow;
            window.removeEventListener("keydown", onKey);
        };
    }, [filtersOpen]);

    const handleCategoryChange = (categoryId: string | number) => {
        setSelectedCategory(categoryId);
        setCategory(categoryId === "all" ? "" : categoryId.toString());
    };

    const handleSearch = (value: string) => {
        setSearchInput(value);
        setKeyword(value);
    };

    const handleClearFilters = () => {
        setSelectedCategory("all");
        setSearchInput("");
        setActiveAuthorName(null);
        setActivePublisher(null);
        clearFilters();
    };

    const handlePageChange = (next: number) => {
        setPage(next);
        resultsTopRef.current?.scrollIntoView({ behavior: "smooth", block: "start" });
    };

    const selectedCategoryName = selectedCategory === "all" ? null : (categories.find((c) => String(c.id) === String(selectedCategory))?.name ?? null);

    const chips: ActiveFilterChip[] = [];
    if (searchInput.trim()) {
        chips.push({ key: "keyword", label: UI_TEXT.BOOK_LIST.KEYWORD_LABEL, value: `"${searchInput.trim()}"`, onClear: () => handleSearch("") });
    }
    if (selectedCategoryName) {
        chips.push({ key: "category", label: UI_TEXT.BOOK_LIST.CATEGORY_LABEL, value: selectedCategoryName, onClear: () => handleCategoryChange("all") });
    }
    if (currentParams.minRating) {
        chips.push({ key: "rating", label: UI_TEXT.BOOK_LIST.RATING_LABEL, value: `≥ ${currentParams.minRating}★`, onClear: () => setMinRating(undefined) });
    }
    if (currentParams.isAvailable) {
        chips.push({ key: "available", label: "", value: UI_TEXT.BOOK_LIST.AVAILABLE_CHIP, onClear: () => setIsAvailable(undefined) });
    }
    if (activeAuthorName) {
        chips.push({
            key: "author",
            label: UI_TEXT.BOOK_LIST.AUTHOR_LABEL,
            value: activeAuthorName,
            onClear: () => {
                setActiveAuthorName(null);
                setAuthorId(undefined);
            },
        });
    }
    if (activePublisher) {
        chips.push({
            key: "publisher",
            label: UI_TEXT.BOOK_LIST.PUBLISHER_LABEL,
            value: activePublisher,
            onClear: () => {
                setActivePublisher(null);
                setPublisher(undefined);
            },
        });
    }

    const sidebar = (
        <BookListSidebar
            searchInput={searchInput}
            onSearch={handleSearch}
            categories={categories}
            selectedCategory={selectedCategory}
            onCategoryChange={handleCategoryChange}
            minRating={currentParams.minRating}
            onMinRatingChange={setMinRating}
            isAvailable={currentParams.isAvailable}
            onAvailableChange={setIsAvailable}
        />
    );

    const breadcrumbItems = [{ label: UI_TEXT.BOOK_LIST.BREADCRUMB_HOME, href: "/" }, { label: UI_TEXT.BOOK_LIST.BREADCRUMB_LIST }];

    return (
        <div className="mx-auto w-full max-w-[1440px] px-4 pb-12 md:px-6">
            <div className="py-4">
                <Breadcrumb items={breadcrumbItems} />
            </div>

            <div className="grid grid-cols-1 gap-8 lg:grid-cols-[260px_minmax(0,1fr)]">
                {/* Cột lọc: dính cố định khi cuộn trên máy tính */}
                <aside className="hidden lg:block">
                    <div className="hide-scrollbar sticky top-24 max-h-[calc(100vh-7rem)] overflow-y-auto pb-2">{sidebar}</div>
                </aside>

                {/* Kết quả */}
                <section ref={resultsTopRef} className="scroll-mt-24">
                    <BookListToolbar
                        page={page}
                        pageSize={PAGE_SIZE}
                        pageItemCount={books.length}
                        totalElements={totalElements}
                        loading={loading}
                        sortBy={currentParams.sortBy || "newest"}
                        onSortChange={(v) => setSortBy(v as any)}
                        activeFilterCount={chips.length}
                        onOpenFilters={() => setFiltersOpen(true)}
                    />

                    <ActiveFilters chips={chips} onClearAll={handleClearFilters} />

                    <BookListGrid books={books} loading={loading} error={error} skeletonCount={PAGE_SIZE} onClearFilters={handleClearFilters} />

                    {!loading && !error && <BookListPagination page={page} totalPages={totalPages} onPageChange={handlePageChange} />}
                </section>
            </div>

            {/* Bảng lọc trượt ra trên điện thoại / máy tính bảng */}
            {filtersOpen && (
                <div className="fixed inset-0 z-50 lg:hidden" role="dialog" aria-modal="true" aria-label={UI_TEXT.BOOK_LIST.FILTER_BUTTON}>
                    <div className="absolute inset-0 bg-black/40" onClick={() => setFiltersOpen(false)} />
                    <div className="absolute inset-y-0 left-0 flex w-[88%] max-w-sm flex-col bg-surface shadow-xl dark:bg-slate-950">
                        <div className="flex items-center justify-between border-b border-outline-variant/20 px-4 py-3 dark:border-slate-800">
                            <h2 className="text-[18px] font-semibold text-on-surface dark:text-white">{UI_TEXT.BOOK_LIST.FILTER_BUTTON}</h2>
                            <button
                                type="button"
                                onClick={() => setFiltersOpen(false)}
                                aria-label={UI_TEXT.BOOK_LIST.CLOSE_FILTERS}
                                className="rounded-full p-1.5 text-on-surface-variant hover:bg-surface-container-low dark:text-white/70 dark:hover:bg-slate-800"
                            >
                                <MaterialIcon name="close" />
                            </button>
                        </div>
                        <div className="flex-1 overflow-y-auto p-4">{sidebar}</div>
                        <div className="border-t border-outline-variant/20 p-4 dark:border-slate-800">
                            <button
                                type="button"
                                onClick={() => setFiltersOpen(false)}
                                className="hover:bg-primary-800 w-full rounded-lg bg-primary-700 py-2.5 font-medium text-white transition-colors"
                            >
                                {UI_TEXT.BOOK_LIST.SHOW_RESULTS} ({totalElements})
                            </button>
                        </div>
                    </div>
                </div>
            )}
        </div>
    );
}
