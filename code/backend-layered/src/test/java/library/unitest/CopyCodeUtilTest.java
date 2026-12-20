package library.unitest;

import library.common.utils.CopyCodeUtil;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.HashSet;
import java.util.Set;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;

@DisplayName("Sinh và chuẩn hóa mã định danh bản sao (QT-02, Bảng 3.34)")
class CopyCodeUtilTest {

    @Test
    @DisplayName("Mã sinh ra có dạng B{mã sách}-{6 ký tự chữ in hoa hoặc chữ số}")
    void generatedCodeFollowsStructure() {
        Set<String> issued = new HashSet<>();
        for (int i = 0; i < 500; i++) {
            assertThat(CopyCodeUtil.generateUnique(12, code -> false, issued)).matches("B12-[0-9A-Z]{6}");
        }
        assertThat(issued).hasSize(500);
    }

    @Test
    @DisplayName("Mã đã tồn tại trong cơ sở dữ liệu thì được sinh lại")
    void regeneratesWhenCodeExists() {
        AtomicInteger checks = new AtomicInteger();
        String code = CopyCodeUtil.generateUnique(5, c -> checks.incrementAndGet() <= 2, new HashSet<>());
        assertThat(code).matches("B5-[0-9A-Z]{6}");
        assertThat(checks.get()).isEqualTo(3);
    }

    @Test
    @DisplayName("Chuẩn hóa bỏ mọi khoảng trắng và đưa về chữ in hoa")
    void normalizeRemovesAllWhitespace() {
        assertThat(CopyCodeUtil.normalize("  b12 - a3f9c1\n")).isEqualTo("B12-A3F9C1");
        assertThat(CopyCodeUtil.normalize(null)).isEmpty();
    }
}
