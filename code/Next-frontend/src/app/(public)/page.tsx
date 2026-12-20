import BannerSlider from "@/components/features/home/BannerSlider";
import HeroSection from "@/components/features/home/HeroSection";
import HomeBookShelves from "@/components/features/home/HomeBookShelves";
import HowItWorks from "@/components/features/home/HowItWorks";

export default function HomePage() {
    return (
        <>
            {/* 1. Tìm kiếm */}
            <HeroSection />

            {/* 2. Sự kiện, thông báo của thư viện (chỉ hiện khi có banner) */}
            <BannerSlider />

            {/* 3. Sách mới về → 4. Được mượn nhiều / Đánh giá cao (không lặp sách) → 5. Quy trình mượn sách bằng QR */}
            <HomeBookShelves>
                <HowItWorks />
            </HomeBookShelves>
        </>
    );
}
