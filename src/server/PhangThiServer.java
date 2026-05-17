package server;

import db.DatabaseConfig;
import org.java_websocket.WebSocket;
import org.java_websocket.handshake.ClientHandshake;
import org.java_websocket.server.WebSocketServer;

import java.net.InetSocketAddress;
import java.sql.*;
import java.util.Collection;

/**
 * PhangThiServer - WebSocket Server
 * -----------------------------------
 * Lệnh nhận từ client (dạng text):
 *   "GET_CANBO"         → trả về danh sách cán bộ (JSON)
 *   "GET_PHONG"         → trả về danh sách phòng thi (JSON)
 *   "GET_PHANCONG:1"    → trả về phân công ca 1
 *   "PING"              → trả về "PONG"
 */
public class PhangThiServer extends WebSocketServer {

    private static final int PORT = 8887;

    public PhangThiServer() {
        super(new InetSocketAddress(PORT));
    }

    // ── Sự kiện khi server khởi động ──
    @Override
    public void onStart() {
        System.out.println("╔══════════════════════════════════════╗");
        System.out.println("║   WebSocket Server đang chạy         ║");
        System.out.println("║   Port: " + PORT + "                        ║");
        System.out.println("║   Địa chỉ: ws://<IP_MÁY_NÀY>:" + PORT + " ║");
        System.out.println("╚══════════════════════════════════════╝");
        System.out.println("→ Chạy lệnh sau để tìm IP của máy:");
        System.out.println("  Windows: ipconfig");
        System.out.println("  Mac/Linux: ifconfig hoặc ip a");
    }

    // ── Sự kiện khi client kết nối ──
    @Override
    public void onOpen(WebSocket conn, ClientHandshake handshake) {
        String clientIp = conn.getRemoteSocketAddress().getAddress().getHostAddress();
        System.out.println("[Server] Client kết nối: " + clientIp);
        conn.send("{\"status\":\"connected\",\"message\":\"Chào mừng đến PhangThi Server!\"}");
    }

    // ── Sự kiện khi nhận tin nhắn từ client ──
    @Override
    public void onMessage(WebSocket conn, String message) {
        System.out.println("[Server] Nhận lệnh: " + message);
        String response = xuLyLenh(conn, message);
        conn.send(response);
    }

    // ── Sự kiện khi client ngắt kết nối ──
    @Override
    public void onClose(WebSocket conn, int code, String reason, boolean remote) {
        String clientIp = conn.getRemoteSocketAddress().getAddress().getHostAddress();
        System.out.println("[Server] Client ngắt kết nối: " + clientIp + " | Lý do: " + reason);
    }

    // ── Sự kiện khi có lỗi ──
    @Override
    public void onError(WebSocket conn, Exception ex) {
        System.err.println("[Server] Lỗi: " + ex.getMessage());
        ex.printStackTrace();
    }

    // ────────────────────────────────────────────────────────────
    // XỬ LÝ LỆNH TỪ CLIENT
    // ────────────────────────────────────────────────────────────
    private String xuLyLenh(WebSocket conn, String rawMessage) {
        if (rawMessage == null || rawMessage.trim().isEmpty()) {
            return "{\"error\":\"Lệnh rỗng\"}";
        }

        String lenh = rawMessage.trim().toUpperCase();

        if (lenh.equals("PING")) {
            return "PONG";
        }

        if (lenh.equals("GET_CANBO")) {
            return layDanhSachCanBo();
        }

        if (lenh.equals("GET_PHONG")) {
            return layDanhSachPhong();
        }

        if (lenh.startsWith("GET_PHANCONG:")) {
            try {
                int caThi = Integer.parseInt(lenh.replace("GET_PHANCONG:", ""));
                return layPhanCong(caThi);
            } catch (NumberFormatException e) {
                return "{\"error\":\"Ca thi không hợp lệ\"}";
            }
        }

        if (lenh.startsWith("PHANCONG ") || lenh.startsWith("PHANCONG_FORCE ")) {
            boolean isForce = lenh.startsWith("PHANCONG_FORCE ");
            String[] parts = lenh.split(" ");
            if (parts.length == 3 || parts.length == 4) {
                try {
                    int n = Integer.parseInt(parts[1]);
                    int m = Integer.parseInt(parts[2]);
                    int caThi = parts.length == 4 ? Integer.parseInt(parts[3]) : 1;
                    
                    if (!isForce) {
                        // Check xem ca thi đã có trong database chưa
                        boolean exists = false;
                        try (Connection dbConn = DatabaseConfig.getConnection();
                             PreparedStatement ps = dbConn.prepareStatement("SELECT 1 FROM phan_cong WHERE ca_thi = ? LIMIT 1")) {
                            ps.setInt(1, caThi);
                            try (ResultSet rs = ps.executeQuery()) {
                                if (rs.next()) exists = true;
                            }
                        }
                        
                        if (exists) {
                            String cmd = "PHANCONG_FORCE " + n + " " + m + " " + caThi;
                            return "{\"status\":\"confirm\", \"message\":\"Ca thi " + caThi + " đã có dữ liệu phân công từ trước. Bạn có muốn xóa dữ liệu cũ (những cán bộ này sẽ coi như chưa từng gặp nhau trong ca này) và tiến hành random lại không?\", \"command\":\"" + cmd + "\"}";
                        }
                    }

                    String resultMsg = util.PhanCongManager.phanCongVaXuatFile(n, m, caThi);
                    return "{\"status\":\"success\", \"message\":\"" + resultMsg.replace("\"", "\\\"").replace("\n", "\\n") + "\"}";
                } catch (Exception e) {
                    return "{\"error\":\"Tham số n, m hoặc ca thi không hợp lệ!\"}";
                }
            } else {
                return "{\"error\":\"Cú pháp đúng: PHANCONG <n> <m> [caThi]\"}";
            }
        }

        if (lenh.startsWith("IMPORT_EXCEL:")) {
            // Trường hợp chạy chung máy: Client gửi đường dẫn tuyệt đối
            String path = rawMessage.trim().substring(13).trim();
            util.ExcelReader.docVaLuuExcel(path, msg -> {
                if (conn.isOpen()) conn.send("{\"log\":\"" + msg.replace("\"", "\\\"").replace("\n", " ") + "\"}");
            });
            return "{\"status\":\"success\",\"message\":\"Đã hoàn tất lệnh Import Excel từ đường dẫn!\"}";
        }

        if (lenh.startsWith("IMPORT_EXCEL_B64:")) {
            // Trường hợp chạy khác máy: Client gửi nội dung file đã mã hóa Base64
            String b64Data = rawMessage.trim().substring(17).trim();
            try {
                byte[] fileData = java.util.Base64.getDecoder().decode(b64Data);
                java.io.ByteArrayInputStream bis = new java.io.ByteArrayInputStream(fileData);
                util.ExcelReader.docVaLuuExcel(bis, msg -> {
                    if (conn.isOpen()) conn.send("{\"log\":\"" + msg.replace("\"", "\\\"").replace("\n", " ") + "\"}");
                });
                return "{\"status\":\"success\",\"message\":\"Đã hoàn tất lệnh Import Excel qua mạng!\"}";
            } catch (Exception e) {
                return "{\"error\":\"Lỗi giải mã file Excel: " + e.getMessage() + "\"}";
            }
        }

        return "{\"error\":\"Lệnh không xác định: " + lenh + "\"}";
    }

    // ── Truy vấn danh sách cán bộ ──
    private String layDanhSachCanBo() {
        StringBuilder sb = new StringBuilder("[");
        Connection conn = DatabaseConfig.getConnection();
        if (conn == null) return "{\"error\":\"Không kết nối DB\"}";

        try (Statement st = conn.createStatement();
             ResultSet rs = st.executeQuery("SELECT ma_gv, ho_ten, ngay_sinh, don_vi FROM can_bo ORDER BY ho_ten")) {

            boolean first = true;
            while (rs.next()) {
                if (!first) sb.append(",");
                sb.append(String.format(
                    "{\"maGV\":\"%s\",\"hoTen\":\"%s\",\"ngaySinh\":\"%s\",\"donVi\":\"%s\"}",
                    rs.getString("ma_gv"),
                    rs.getString("ho_ten"),
                    rs.getString("ngay_sinh"),
                    rs.getString("don_vi")
                ));
                first = false;
            }
        } catch (SQLException e) {
            return "{\"error\":\"" + e.getMessage() + "\"}";
        }

        sb.append("]");
        return sb.toString();
    }

    // ── Truy vấn danh sách phòng thi ──
    private String layDanhSachPhong() {
        StringBuilder sb = new StringBuilder("[");
        Connection conn = DatabaseConfig.getConnection();
        if (conn == null) return "{\"error\":\"Không kết nối DB\"}";

        try (Statement st = conn.createStatement();
             ResultSet rs = st.executeQuery("SELECT so_phong, dia_diem FROM phong_thi ORDER BY so_phong")) {

            boolean first = true;
            while (rs.next()) {
                if (!first) sb.append(",");
                sb.append(String.format(
                    "{\"soPhong\":\"%s\",\"diaDiem\":\"%s\"}",
                    rs.getString("so_phong"),
                    rs.getString("dia_diem")
                ));
                first = false;
            }
        } catch (SQLException e) {
            return "{\"error\":\"" + e.getMessage() + "\"}";
        }

        sb.append("]");
        return sb.toString();
    }

    // ── Truy vấn phân công theo ca ──
    private String layPhanCong(int caThi) {
        StringBuilder sb = new StringBuilder("[");
        Connection conn = DatabaseConfig.getConnection();
        if (conn == null) return "{\"error\":\"Không kết nối DB\"}";

        String sql = "SELECT pc.so_phong, pc.giam_thi_1, pc.giam_thi_2, " +
                     "cb1.ho_ten AS ten_gt1, cb2.ho_ten AS ten_gt2, pt.dia_diem " +
                     "FROM phan_cong pc " +
                     "LEFT JOIN can_bo cb1 ON pc.giam_thi_1 = cb1.ma_gv " +
                     "LEFT JOIN can_bo cb2 ON pc.giam_thi_2 = cb2.ma_gv " +
                     "LEFT JOIN phong_thi pt ON pc.so_phong = pt.so_phong " +
                     "WHERE pc.ca_thi = ? ORDER BY pc.so_phong";

        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, caThi);
            ResultSet rs = ps.executeQuery();
            boolean first = true;
            while (rs.next()) {
                if (!first) sb.append(",");
                sb.append(String.format(
                    "{\"soPhong\":\"%s\",\"giamThi1\":\"%s\",\"tenGT1\":\"%s\"," +
                     "\"giamThi2\":\"%s\",\"tenGT2\":\"%s\",\"diaDiem\":\"%s\"}",
                    rs.getString("so_phong"),
                    rs.getString("giam_thi_1"),
                    rs.getString("ten_gt1"),
                    rs.getString("giam_thi_2"),
                    rs.getString("ten_gt2"),
                    rs.getString("dia_diem")
                ));
                first = false;
            }
        } catch (SQLException e) {
            return "{\"error\":\"" + e.getMessage() + "\"}";
        }

        sb.append("]");
        return sb.toString();
    }

    // ── Broadcast đến tất cả client ──
    public void broadcast(String message) {
        Collection<WebSocket> clients = getConnections();
        System.out.println("[Server] Broadcast đến " + clients.size() + " clients");
        for (WebSocket client : clients) {
            if (client.isOpen()) {
                client.send(message);
            }
        }
    }

    // ── MAIN ──
    public static void main(String[] args) throws Exception {
        System.out.println("=== Khởi động PhangThi WebSocket Server ===");

        // Kiểm tra kết nối DB trước
        System.out.println("[Init] Kiểm tra kết nối MySQL...");
        if (DatabaseConfig.getConnection() == null) {
            System.err.println("❌ Không thể kết nối MySQL! Kiểm tra lại DatabaseConfig.java");
            return;
        }

        PhangThiServer server = new PhangThiServer();
        server.start();
    }
}
