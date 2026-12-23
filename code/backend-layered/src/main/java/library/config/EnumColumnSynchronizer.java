package library.config;

import jakarta.persistence.Column;
import jakarta.persistence.EntityManagerFactory;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import jakarta.persistence.metamodel.EntityType;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.CommandLineRunner;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Hibernate tạo cột trạng thái dạng ENUM của MySQL, nhưng ddl-auto=update không bao giờ sửa danh sách giá trị
 * của cột đã có. Khi enum trong code có thêm giá trị (ví dụ bản sao Tạm giữ ON_HOLD theo Bảng 2.9), MySQL từ chối
 * ghi với lỗi "Data truncated for column 'status'". Lớp này chạy khi khởi động, so sánh từng cột ENUM với enum
 * tương ứng trong code và bổ sung các giá trị còn thiếu. Giá trị cũ được giữ lại để không làm hỏng dữ liệu đang có.
 */
@Slf4j
@Component
@RequiredArgsConstructor
@Order(Ordered.HIGHEST_PRECEDENCE)
public class EnumColumnSynchronizer implements CommandLineRunner {

    private static final Pattern ENUM_VALUE = Pattern.compile("'((?:[^']|'')*)'");

    private final JdbcTemplate jdbcTemplate;
    private final EntityManagerFactory entityManagerFactory;

    @Override
    public void run(String... args) {
        if (!isMySql()) {
            return;
        }
        for (EntityType<?> entity : entityManagerFactory.getMetamodel().getEntities()) {
            Class<?> type = entity.getJavaType();
            Table table = type.getAnnotation(Table.class);
            if (table == null || table.name().isBlank()) {
                continue;
            }
            for (Class<?> c = type; c != null && c != Object.class; c = c.getSuperclass()) {
                for (Field field : c.getDeclaredFields()) {
                    Enumerated enumerated = field.getAnnotation(Enumerated.class);
                    if (enumerated != null && enumerated.value() == EnumType.STRING && field.getType().isEnum()) {
                        Column column = field.getAnnotation(Column.class);
                        String columnName = column != null && !column.name().isBlank() ? column.name() : toSnakeCase(field.getName());
                        try {
                            synchronize(table.name(), columnName, field.getType().getEnumConstants());
                        } catch (Exception e) {
                            log.error("Không đồng bộ được giá trị ENUM cho {}.{}", table.name(), columnName, e);
                        }
                    }
                }
            }
        }
    }

    void synchronize(String table, String column, Object[] constants) {
        List<Map<String, Object>> rows = jdbcTemplate.queryForList(
                "SELECT DATA_TYPE, COLUMN_TYPE, IS_NULLABLE, COLUMN_DEFAULT FROM information_schema.COLUMNS "
                        + "WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = ? AND COLUMN_NAME = ?",
                table, column);
        if (rows.isEmpty() || !"enum".equalsIgnoreCase(String.valueOf(rows.get(0).get("DATA_TYPE")))) {
            return;
        }
        Map<String, Object> info = rows.get(0);

        Set<String> values = new LinkedHashSet<>();
        Matcher matcher = ENUM_VALUE.matcher(String.valueOf(info.get("COLUMN_TYPE")));
        while (matcher.find()) {
            values.add(matcher.group(1).replace("''", "'"));
        }
        List<String> missing = new ArrayList<>();
        for (Object constant : constants) {
            String name = ((Enum<?>) constant).name();
            if (values.add(name)) {
                missing.add(name);
            }
        }
        if (missing.isEmpty()) {
            return;
        }

        StringBuilder sql = new StringBuilder("ALTER TABLE `").append(table).append("` MODIFY COLUMN `").append(column).append("` ENUM(");
        sql.append(String.join(",", values.stream().map(v -> "'" + v.replace("'", "''") + "'").toList())).append(')');
        if ("NO".equalsIgnoreCase(String.valueOf(info.get("IS_NULLABLE")))) {
            sql.append(" NOT NULL");
        }
        Object defaultValue = info.get("COLUMN_DEFAULT");
        if (defaultValue != null) {
            sql.append(" DEFAULT '").append(String.valueOf(defaultValue).replace("'", "''")).append('\'');
        }
        jdbcTemplate.execute(sql.toString());
        log.warn("Đã bổ sung giá trị {} cho cột ENUM {}.{}", missing, table, column);
    }

    private boolean isMySql() {
        try {
            String product = jdbcTemplate.execute((java.sql.Connection con) -> con.getMetaData().getDatabaseProductName());
            return product != null && product.toLowerCase().contains("mysql");
        } catch (Exception e) {
            log.warn("Không xác định được loại cơ sở dữ liệu, bỏ qua đồng bộ cột ENUM", e);
            return false;
        }
    }

    private static String toSnakeCase(String name) {
        return name.replaceAll("([a-z0-9])([A-Z])", "$1_$2").toLowerCase();
    }
}
