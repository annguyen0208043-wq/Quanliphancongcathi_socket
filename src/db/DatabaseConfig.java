package db;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;

/**
 * DatabaseConfig - Quản lý kết nối MySQL
 * ----------------------------------------
 * Cách dùng:
 *   Connection conn = DatabaseConfig.getConnection();
 *   // ... thao tác DB ...
 *   DatabaseConfig.closeConnection(conn);
 */
public class DatabaseConfig {

    // ── Chỉnh thông tin kết nối ở đây ──────────────────────────
    private static final String HOST     = "localhost";   // IP máy chủ MySQL
    private static final String PORT     = "3306";
    private static final String DATABASE = "phanthi";
    private static final String USERNAME = "root";
    private static final String PASSWORD = "an123456@";            // đổi thành mật khẩu MySQL của bạn
    // ────────────────────────────────────────────────────────────

    private static final String URL =
        "jdbc:mysql://" + HOST + ":" + PORT + "/" + DATABASE
        + "?useSSL=false&serverTimezone=Asia/Ho_Chi_Minh&characterEncoding=UTF-8&allowPublicKeyRetrieval=true";

    private static Connection connection = null;

    /**
     * Lấy kết nối (Singleton – dùng chung 1 connection)
     */
    public static Connection getConnection() {
        try {
            if (connection == null || connection.isClosed()) {
                Class.forName("com.mysql.cj.jdbc.Driver");
                connection = DriverManager.getConnection(URL, USERNAME, PASSWORD);
                System.out.println("[DB] Kết nối MySQL thành công: " + DATABASE);
            }
        } catch (ClassNotFoundException e) {
            System.err.println("[DB] Lỗi: Không tìm thấy MySQL Driver!");
            System.err.println("     → Hãy tải mysql-connector-j-X.X.X.jar vào thư mục lib/");
            e.printStackTrace();
        } catch (SQLException e) {
            System.err.println("[DB] Lỗi kết nối MySQL: " + e.getMessage());
            System.err.println("     → Kiểm tra MySQL đang chạy và thông tin kết nối đúng");
            e.printStackTrace();
        }
        return connection;
    }

    /**
     * Lấy kết nối mới (dùng khi cần multi-thread)
     */
    public static Connection newConnection() {
        try {
            Class.forName("com.mysql.cj.jdbc.Driver");
            Connection conn = DriverManager.getConnection(URL, USERNAME, PASSWORD);
            System.out.println("[DB] Mở kết nối mới thành công");
            return conn;
        } catch (ClassNotFoundException | SQLException e) {
            System.err.println("[DB] Lỗi tạo kết nối mới: " + e.getMessage());
            e.printStackTrace();
            return null;
        }
    }

    /**
     * Đóng kết nối an toàn
     */
    public static void closeConnection(Connection conn) {
        if (conn != null) {
            try {
                conn.close();
                System.out.println("[DB] Đã đóng kết nối MySQL");
            } catch (SQLException e) {
                System.err.println("[DB] Lỗi đóng kết nối: " + e.getMessage());
            }
        }
    }

    /**
     * Kiểm tra kết nối còn sống không
     */
    public static boolean isConnected() {
        try {
            return connection != null && !connection.isClosed() && connection.isValid(2);
        } catch (SQLException e) {
            return false;
        }
    }

    /**
     * Test kết nối (chạy thử)
     */
    public static void main(String[] args) {
        System.out.println("=== Test kết nối MySQL ===");
        Connection conn = getConnection();
        if (conn != null) {
            System.out.println("✅ Kết nối thành công!");
            closeConnection(conn);
        } else {
            System.out.println("❌ Kết nối thất bại!");
        }
    }
}
