import axiosInstance from "@/lib/axios";
import type { ApiResponse } from "@/types/api";

export interface LibraryCardResponse {
    libraryCardNo: string;
    fullName: string;
}

// Lấy mã thẻ thư viện của độc giả đang đăng nhập (dùng làm nội dung QR trên thẻ)
export const getMyLibraryCard = async (): Promise<ApiResponse<LibraryCardResponse>> => {
    const response = await axiosInstance.get<ApiResponse<LibraryCardResponse>>("/api/user/library-card");
    return response.data;
};
