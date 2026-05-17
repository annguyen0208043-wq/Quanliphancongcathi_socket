package util;

import db.DatabaseConfig;
import model.CanBo;
import model.PhongThi;

import org.apache.poi.ss.usermodel.*;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;

import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;

/**
 * ExcelReader - Đọc file .xlsx và lưu vào MySQL
 * ------------------------------------------------
 * File .xlsx cần có 2 sheet:
 *   Sheet 0: Danh sách cán bộ  → cột: TT | Mã GV | Họ Tên | Ngày sinh | Đơn vị
 *   Sheet 1: Danh sách phòng   → cột: STT | Phòng thi | Ghi chú (địa điểm)
 *
 * Thư viện cần: apache-poi (đặt trong lib/)
 *   - poi-5.x.x.jar
 *   - poi-ooxml-5.x.x.jar
 *   - commons-collections4-4.x.jar
 *   - xmlbeans-5.x.x.jar
 */
public class ExcelReader {

    // ── Chỉnh index cột theo file thực tế ──────────────────────
    // Sheet cán bộ: TT=0, MaGV=1, HoTen=2, NgaySinh=3, DonVi=4
    private static final int CB_COL_MAGV      = 1;
    private static final int CB_COL_HOTEN     = 2;
    private static final int CB_COL_NGAYSINH  = 3;
    private static final int CB_COL_DONVI     = 4;

    // Sheet phòng thi: STT=0, SoPhong=1, DiaDiem=2
    private static final int PT_COL_SOPHONG   = 1;
    private static final int PT_COL_DIADIEM   = 2;
    // ────────────────────────────────────────────────────────────

    /**
     * Đọc toàn bộ file Excel và lưu vào MySQL
     * @param filePath đường dẫn file .xlsx (vd: "data/CANBOCOITHI.xlsx")
     */
    public static void docVaLuuExcel(String filePath) {
        docVaLuuExcel(filePath, null);
    }

    private static void log(java.util.function.Consumer<String> logger, String msg) {
        if (logger != null) logger.accept(msg);
        else System.out.println(msg);
    }

    private static void logErr(java.util.function.Consumer<String> logger, String msg) {
        if (logger != null) logger.accept("[LỖI] " + msg);
        else System.err.println(msg);
    }

    /**
     * Đọc toàn bộ file Excel và lưu vào MySQL, hỗ trợ đẩy log ra UI (TỪ ĐƯỜNG DẪN)
     */
    public static void docVaLuuExcel(String filePath, java.util.function.Consumer<String> logger) {
        log(logger, "[Excel] Đọc file: " + filePath);
        try (FileInputStream fis = new FileInputStream(new File(filePath))) {
            docVaLuuExcel(fis, logger);
        } catch (IOException e) {
            logErr(logger, "[Excel] Lỗi mở file: " + e.getMessage());
            e.printStackTrace();
        }
    }

    /**
     * Đọc Excel từ InputStream (Hỗ trợ nạp file qua mạng)
     */
    public static void docVaLuuExcel(java.io.InputStream is, java.util.function.Consumer<String> logger) {
        try (Workbook workbook = new XSSFWorkbook(is)) {

            int soSheet = workbook.getNumberOfSheets();
            log(logger, "[Excel] File có " + soSheet + " sheet");

            // ── Sheet 0: Cán bộ ──
            if (soSheet >= 1) {
                Sheet sheetCanBo = workbook.getSheetAt(0);
                log(logger, "[Excel] Đọc sheet cán bộ: " + sheetCanBo.getSheetName());
                List<CanBo> dsCanBo = docSheetCanBo(sheetCanBo, logger);
                luuCanBoVaoDB(dsCanBo, logger);
            }

            // ── Sheet 1: Phòng thi ──
            if (soSheet >= 2) {
                Sheet sheetPhong = workbook.getSheetAt(1);
                log(logger, "[Excel] Đọc sheet phòng thi: " + sheetPhong.getSheetName());
                List<PhongThi> dsPhong = docSheetPhongThi(sheetPhong, logger);
                luuPhongThiVaoDB(dsPhong, logger);
            }

            log(logger, "[Excel] ✅ Hoàn thành đọc và lưu Excel vào MySQL");

        } catch (IOException e) {
            logErr(logger, "[Excel] Lỗi đọc file: " + e.getMessage());
            logErr(logger, "        → Kiểm tra đường dẫn file và thư viện POI trong lib/");
            e.printStackTrace();
        }
    }

    // ────────────────────────────────────────────────────────────
    // ĐỌC SHEET CÁN BỘ
    // ────────────────────────────────────────────────────────────
    private static List<CanBo> docSheetCanBo(Sheet sheet, java.util.function.Consumer<String> logger) {
        java.util.Map<String, CanBo> mapCanBo = new java.util.LinkedHashMap<>();
        boolean skipHeader = true;
        int tongSoDongThucTe = 0;

        for (Row row : sheet) {
            // Bỏ qua dòng tiêu đề
            if (skipHeader) {
                skipHeader = false;
                continue;
            }
            // Bỏ qua dòng trống
            if (isRowEmpty(row)) continue;

            try {
                String maGV     = getCellString(row, CB_COL_MAGV);
                String hoTen    = getCellString(row, CB_COL_HOTEN);
                String ngaySinh = getCellString(row, CB_COL_NGAYSINH);
                String donVi    = getCellString(row, CB_COL_DONVI);

                if (maGV.isEmpty() || hoTen.isEmpty()) continue;
                tongSoDongThucTe++;

                if (mapCanBo.containsKey(maGV)) {
                    CanBo cbCu = mapCanBo.get(maGV);
                    if (!cbCu.getDonVi().contains(donVi)) {
                        cbCu.setDonVi(cbCu.getDonVi() + " - " + donVi);
                    }
                    cbCu.setHoTen(hoTen);
                    cbCu.setNgaySinh(ngaySinh);
                } else {
                    mapCanBo.put(maGV, new CanBo(maGV, hoTen, ngaySinh, donVi));
                }

            } catch (Exception e) {
                logErr(logger, "[Excel] Bỏ qua dòng lỗi " + row.getRowNum() + ": " + e.getMessage());
            }
        }

        List<CanBo> danhSach = new ArrayList<>(mapCanBo.values());
        log(logger, "[Excel] Quét qua " + tongSoDongThucTe + " dòng dữ liệu hợp lệ trong file.");
        log(logger, "[Excel] Số lượng cán bộ ĐỘC LẬP (sau khi gộp trùng mã): " + danhSach.size() + " cán bộ.");
        return danhSach;
    }

    // ────────────────────────────────────────────────────────────
    // ĐỌC SHEET PHÒNG THI
    // ────────────────────────────────────────────────────────────
    private static List<PhongThi> docSheetPhongThi(Sheet sheet, java.util.function.Consumer<String> logger) {
        List<PhongThi> danhSach = new ArrayList<>();
        boolean skipHeader = true;

        for (Row row : sheet) {
            if (skipHeader) {
                skipHeader = false;
                continue;
            }
            if (isRowEmpty(row)) continue;

            try {
                String soPhong = getCellString(row, PT_COL_SOPHONG);
                String diaDiem = getCellString(row, PT_COL_DIADIEM);

                if (soPhong.isEmpty()) continue;

                danhSach.add(new PhongThi(soPhong, diaDiem));

            } catch (Exception e) {
                logErr(logger, "[Excel] Bỏ qua dòng lỗi " + row.getRowNum() + ": " + e.getMessage());
            }
        }

        log(logger, "[Excel] Đọc được " + danhSach.size() + " phòng thi");
        return danhSach;
    }

    // ────────────────────────────────────────────────────────────
    // LƯU CÁN BỘ VÀO MYSQL
    // ────────────────────────────────────────────────────────────
    private static void luuCanBoVaoDB(List<CanBo> danhSach, java.util.function.Consumer<String> logger) {
        String sql = "INSERT INTO can_bo (ma_gv, ho_ten, ngay_sinh, don_vi) VALUES (?, ?, ?, ?)"
                   + " ON DUPLICATE KEY UPDATE ho_ten=VALUES(ho_ten), ngay_sinh=VALUES(ngay_sinh), "
                   + " don_vi = CASE WHEN LOCATE(VALUES(don_vi), don_vi) > 0 THEN don_vi ELSE CONCAT(don_vi, ' - ', VALUES(don_vi)) END";

        Connection conn = DatabaseConfig.getConnection();
        if (conn == null) return;

        int dem = 0;
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            for (CanBo cb : danhSach) {
                ps.setString(1, cb.getMaGV());
                ps.setString(2, cb.getHoTen());
                ps.setString(3, cb.getNgaySinh());
                ps.setString(4, cb.getDonVi());
                ps.addBatch();
                dem++;

                // Chạy batch mỗi 50 bản ghi
                if (dem % 50 == 0) ps.executeBatch();
            }
            ps.executeBatch();  // chạy phần còn lại
            log(logger, "[DB] Đã lưu " + dem + " cán bộ vào MySQL ✅");

        } catch (SQLException e) {
            logErr(logger, "[DB] Lỗi lưu cán bộ: " + e.getMessage());
            e.printStackTrace();
        }
    }

    // ────────────────────────────────────────────────────────────
    // LƯU PHÒNG THI VÀO MYSQL
    // ────────────────────────────────────────────────────────────
    private static void luuPhongThiVaoDB(List<PhongThi> danhSach, java.util.function.Consumer<String> logger) {
        String sql = "INSERT INTO phong_thi (so_phong, dia_diem) VALUES (?, ?)"
                   + " ON DUPLICATE KEY UPDATE dia_diem=VALUES(dia_diem)";

        Connection conn = DatabaseConfig.getConnection();
        if (conn == null) return;

        int dem = 0;
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            for (PhongThi pt : danhSach) {
                ps.setString(1, pt.getSoPhong());
                ps.setString(2, pt.getDiaDiem());
                ps.addBatch();
                dem++;
            }
            ps.executeBatch();
            log(logger, "[DB] Đã lưu " + dem + " phòng thi vào MySQL ✅");

        } catch (SQLException e) {
            logErr(logger, "[DB] Lỗi lưu phòng thi: " + e.getMessage());
            e.printStackTrace();
        }
    }

    // ────────────────────────────────────────────────────────────
    // HELPER: đọc ô cell thành String (xử lý cả số, text, ngày)
    // ────────────────────────────────────────────────────────────
    private static String getCellString(Row row, int colIndex) {
        Cell cell = row.getCell(colIndex);
        if (cell == null) return "";

        switch (cell.getCellType()) {
            case STRING:
                return cell.getStringCellValue().trim();

            case NUMERIC:
                // Kiểm tra xem có phải định dạng ngày không
                if (DateUtil.isCellDateFormatted(cell)) {
                    java.util.Date date = cell.getDateCellValue();
                    java.text.SimpleDateFormat sdf = new java.text.SimpleDateFormat("yyyy-MM-dd"); // Đã đổi sang chuẩn MySQL
                    return sdf.format(date);
                }
                // Là số nguyên (mã GV, số phòng)
                double d = cell.getNumericCellValue();
                if (d == Math.floor(d)) {
                    return String.valueOf((long) d);
                }
                return String.valueOf(d);

            case BOOLEAN:
                return String.valueOf(cell.getBooleanCellValue());

            case FORMULA:
                try {
                    return cell.getStringCellValue().trim();
                } catch (Exception e) {
                    return String.valueOf(cell.getNumericCellValue());
                }

            default:
                return "";
        }
    }

    private static boolean isRowEmpty(Row row) {
        if (row == null) return true;
        for (Cell cell : row) {
            if (cell != null && cell.getCellType() != CellType.BLANK) {
                String val = getCellString(row, cell.getColumnIndex());
                if (!val.isEmpty()) return false;
            }
        }
        return true;
    }

    // Test chạy thử đứng độc lập
    public static void main(String[] args) {
        String filePath = args.length > 0 ? args[0] : "data/CANBOCOITHI.xlsx";
        docVaLuuExcel(filePath);
    }
}
